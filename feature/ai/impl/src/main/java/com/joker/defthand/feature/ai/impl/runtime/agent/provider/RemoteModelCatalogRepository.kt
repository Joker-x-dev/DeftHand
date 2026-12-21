package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.core.network.annotation.ExternalApi
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ModelModalities
import com.joker.defthand.feature.ai.api.model.agent.ModelSources
import com.joker.defthand.feature.ai.api.model.agent.OfficialModelCatalog
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderConnectionProfile
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceRegistry
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 远端模型目录拉取仓库。
 *
 * 按连接生效协议请求对应官方目录端点：OpenAI 兼容与订阅通道读取 data/models 列表，Anthropic
 * 读取 /v1/models 并在内置兼容路径返回 404 时回退到同主机 OpenAI 目录，Gemini AI Studio 读取
 * 分页 models 目录，Vertex AI 不支持枚举并由官方预设提供。目录项按官方元数据补全能力。
 *
 * @param authorizer 订阅凭据请求入口
 * @param externalOkHttpClient 外部端点共享客户端
 */
@Singleton
class RemoteModelCatalogRepository @Inject constructor(
    private val authorizer: SubscriptionRequestAuthorizer,
    @ExternalApi externalOkHttpClient: OkHttpClient,
) {
    /** 目录 JSON 解析器。 */
    private val json = Json { ignoreUnknownKeys = true }

    /** 普通 API Key 目录请求客户端。 */
    private val client: OkHttpClient = externalOkHttpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** 连接探针与目录拉取共用的网络客户端。 */
    private val probeClient: OkHttpClient = client

    /**
     * 拉取连接可用的模型目录。
     *
     * @param config 供应商连接配置
     * @param preferredModel 连接当前模型，用于 Vertex AI 探测模型选择
     * @return 模型条目列表
     */
    suspend fun fetchModels(config: AiProviderConfig, preferredModel: String? = null): Result<List<ProviderModel>> = runCancellable {
        val protocol = config.effectiveProtocol
        when (protocol) {
            ApiProtocol.OPENAI_RESPONSES, ApiProtocol.OPENAI_CHAT_COMPLETIONS -> fetchOpenAi(config)
            ApiProtocol.ANTHROPIC_MESSAGES -> fetchAnthropic(config)
            ApiProtocol.GEMINI_INTERACTIONS -> fetchGemini(config)
            ApiProtocol.GEMINI_GENERATE_CONTENT -> error("Gemini GenerateContent 端点不提供模型目录，请导入官方预设或手动添加模型。")
            ApiProtocol.GEMINI_VERTEX_AI -> error("Vertex AI API Key 不支持拉取远端模型列表，请使用内置预设或手动添加模型。")
        }
    }

    /**
     * 校验当前连接可用性，返回面向用户的成功说明或失败原因。
     *
     * Vertex AI 通过 token 计数探测已验证项目与地域；Gemini Interactions/GenerateContent 使用最小
     * 生成请求验证模型；其余协议通过模型目录端点验证凭据与连通性。
     *
     * @param config 供应商连接配置
     * @param preferredModel 连接当前模型标识
     * @return 成功说明或失败异常
     */
    suspend fun testConnection(config: AiProviderConfig, preferredModel: String? = null): Result<String> = runCancellable {
        when (config.effectiveProtocol) {
            ApiProtocol.GEMINI_VERTEX_AI -> "Connected · " + probeVertex(config, preferredModel)
            ApiProtocol.GEMINI_INTERACTIONS, ApiProtocol.GEMINI_GENERATE_CONTENT -> "Connected · " + probeGemini(config, preferredModel)
            else -> {
                val models = fetchModels(config, preferredModel).getOrThrow()
                "Connected · " + models.size + " models"
            }
        }
    }

    /**
     * 执行可取消的目录或探测操作。
     *
     * 普通失败收进 [Result] 供页面展示；协程取消继续抛出，保证页面取消后不会误报网络失败或回写状态。
     *
     * @param block 阻塞请求块
     * @return 成功结果或失败异常
     */
    private inline fun <T> runCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Result.failure(error)
    }

    /**
     * 选择 Vertex AI 探测模型。
     *
     * 优先使用当前选中且启用的模型；连接未配置模型时回退官方预设的首个 Gemini 4 模型；
     * 用户已有模型但全部非对话模型或非 Gemini 4 时返回空。
     *
     * @param config 连接配置
     * @param preferredModel 当前模型标识
     * @return 模型标识，无可测模型时为 null
     */
    internal fun vertexProbeModel(config: AiProviderConfig, preferredModel: String? = null): String? {
        val selectedKey = preferredModel?.takeIf { it.isNotBlank() } ?: config.selectedModelKey
        val fromModels = config.models.firstOrNull { it.enabled && (it.modelKey == selectedKey || it.modelId == preferredModel) && config.effectiveProtocolFor(it) == ApiProtocol.GEMINI_VERTEX_AI && GeminiReasoningCapabilities.isGemini4(it.modelId) }?.modelId
            ?: config.models.firstOrNull { it.enabled && config.effectiveProtocolFor(it) == ApiProtocol.GEMINI_VERTEX_AI && GeminiReasoningCapabilities.isGemini4(it.modelId) }?.modelId
        if (fromModels != null) return fromModels
        if (config.models.isNotEmpty()) return null
        val legacy = config.model.trim().takeIf { it.isNotBlank() && GeminiReasoningCapabilities.isGemini4(it) }
        if (legacy != null) return legacy
        if (config.model.isNotBlank()) return null
        return OfficialModelCatalog.entries(ProviderSourceTypes.GEMINI).firstOrNull { GeminiReasoningCapabilities.isGemini4(it.modelId) }?.modelId
    }

    /**
     * 执行 Vertex AI token 计数探测。
     *
     * @param config 连接配置
     * @param preferredModel 当前模型标识
     * @return 探测成功的模型标识
     */
    private suspend fun probeVertex(config: AiProviderConfig, preferredModel: String?): String {
        require(config.apiKey.isNotBlank()) { "请先填写 API Key" }
        ProviderUrls.validateVertexChatEndpoint(config.baseUrl, config.vertexProject, config.vertexLocation)
        val modelId = vertexProbeModel(config, preferredModel) ?: error("请先为当前地域添加或启用一个 Gemini 4 模型后再测试连接。")
        val url = ProviderUrls.vertexCountTokensUrl(config.baseUrl, modelId, config.vertexProject, config.vertexLocation)
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("x-goog-api-key", config.apiKey.trim())
            .post("{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"ping\"}]}]}".toRequestBody(JSON_PROBE_MEDIA_TYPE))
            .build()
        val body = execute(request, config, config.baseUrl, config.customHeaders + config.models.firstOrNull { it.modelId == modelId }?.customHeaders.orEmpty(), config.apiKey, config.anthropicVersion, config.credentialSessionKey())
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val totalTokens = root?.get("totalTokens") as? JsonPrimitive
        if (totalTokens == null || totalTokens.isString || totalTokens.doubleOrNull == null) {
            throw AgentModelFailure("VERTEX_INVALID_TOKEN_COUNT", false, "Vertex AI 返回了无效的 token 计数响应。")
        }
        return GeminiReasoningCapabilities.normalize(modelId)
    }

    /**
     * 执行 Gemini AI Studio 的最小生成探测。
     *
     * @param config 连接配置
     * @param preferredModel 当前模型标识
     * @return 探测成功的模型标识
     */
    private suspend fun probeGemini(config: AiProviderConfig, preferredModel: String?): String {
        require(config.apiKey.isNotBlank()) { "请先填写 API Key" }
        val selectedKey = preferredModel?.takeIf { it.isNotBlank() } ?: config.selectedModelKey
        val modelId = config.models.firstOrNull { it.enabled && (it.modelKey == selectedKey || it.modelId == preferredModel) }?.modelId
            ?: config.models.firstOrNull { it.enabled }?.modelId
            ?: config.model.trim().takeIf { it.isNotBlank() }
            ?: OfficialModelCatalog.entries(ProviderSourceTypes.GEMINI).firstOrNull()?.modelId
            ?: error("请先添加一个可用模型后再测试连接。")
        val url = if (config.effectiveProtocol == ApiProtocol.GEMINI_GENERATE_CONTENT) {
            ProviderUrls.geminiGenerateContentUrl(config.baseUrl, modelId)
        } else {
            ProviderUrls.geminiInteractionsUrl(config.baseUrl)
        }
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("x-goog-api-key", config.apiKey.trim())
            .post(buildProbeBody(config.effectiveProtocol, modelId))
            .build()
        execute(request, config, config.baseUrl, config.customHeaders, config.apiKey, config.anthropicVersion, config.credentialSessionKey())
        return GeminiReasoningCapabilities.normalize(modelId)
    }

    /** 构造最小探测请求体。 */
    private fun buildProbeBody(protocol: ApiProtocol, modelId: String): okhttp3.RequestBody {
        val payload = if (protocol == ApiProtocol.GEMINI_INTERACTIONS) {
            buildJsonObject {
                put("model", modelId)
                put("input", "ping")
                put("stream", false)
            }.toString()
        } else {
            buildJsonObject {
                putJsonArray("contents") {
                    addJsonObject {
                        put("role", "user")
                        putJsonArray("parts") { addJsonObject { put("text", "ping") } }
                    }
                }
            }.toString()
        }
        return payload.toRequestBody(JSON_PROBE_MEDIA_TYPE)
    }

    /**
     * 拉取 OpenAI 兼容或订阅目录。
     *
     * @param config 供应商连接配置
     * @return 模型条目
     */
    private suspend fun fetchOpenAi(config: AiProviderConfig): List<ProviderModel> {
        val profile = ProviderConnectionProfile.forAuthMode(config.authMode)
        val baseUrl = (profile?.baseUrl ?: config.baseUrl).trim().trimEnd('/')
        val url = if (profile != null) profile.modelsUrl else ProviderUrls.openAiModelsUrl(baseUrl)
        val builder = Request.Builder().url(url).header("Accept", "application/json").get()
        if (profile == null && config.apiKey.isNotBlank()) builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        val request = builder.build()
        val body = execute(request, config, baseUrl, config.customHeaders, config.apiKey, config.anthropicVersion, config.credentialSessionKey())
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            ?: error("服务商模型目录格式无效")
        require(root["error"] == null || root["error"] is JsonNull) { "服务商返回了模型目录错误" }
        val entries = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray)
            ?: error("服务商模型目录缺少列表")
        val source = ProviderSourceRegistry.resolve(config)
        return entries.mapNotNull { element ->
            val row = element as? JsonObject ?: error("服务商模型目录包含无效模型项")
            parseModelRow(row, source, config)
        }.filter(::isChatCapable).distinctBy { it.modelId.lowercase() }.let { models -> enrich(source, config, models) }
    }

    /**
     * 解析远端模型条目。
     *
     * @param row 条目对象
     * @param source 服务商来源
     * @param config 连接配置
     * @return 模型条目
     */
    private fun parseModelRow(row: JsonObject, source: String, config: AiProviderConfig): ProviderModel {
        val id = row.string("id")?.trim()?.ifBlank { null } ?: row.string("model")?.trim()
            ?: error("服务商模型目录缺少模型标识")
        val display = row.string("display_name") ?: row.string("name") ?: id
        val modalities = row.obj("architecture")?.arr("input_modalities")
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.map { it.lowercase() }?.distinct().orEmpty()
        val context = row.positiveInt("context_length") ?: row.obj("top_provider")?.positiveInt("context_length")
            ?: row.positiveInt("inputTokenLimit")
        val maxOutput = row.obj("top_provider")?.positiveInt("max_output_length") ?: row.positiveInt("outputTokenLimit")
        val capabilities = row.arr("capabilities")?.let { list ->
            val values = list.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if (values.isEmpty()) null else values
        }
        val supportedParameters = row.arr("supported_parameters")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val toolCall = row.bool("tool_call") ?: capabilities?.any { it == "tool_use" || it == "tool_call" }
            ?: supportedParameters?.let { "tools" in it || "tool_choice" in it }
            ?: if (row.containsKey("object")) true else null
        val reasoning = row.bool("reasoning") ?: capabilities?.contains("reasoning")
            ?: supportedParameters?.contains("reasoning")
        val attachment = row.bool("attachment") ?: row.obj("architecture")?.let { arch ->
            arch.arr("modality")?.firstOrNull()?.let { it as? JsonPrimitive }?.contentOrNull?.contains("image", ignoreCase = true)
        }
        val rowId = row.string("id")?.trim().orEmpty()
        return ProviderModel(
            modelKey = UUID.randomUUID().toString(),
            modelId = id,
            displayName = display?.takeIf { it.isNotBlank() } ?: id,
            ownedBy = row.string("owned_by") ?: source.takeIf { it != ProviderSourceTypes.CUSTOM },
            enabled = true,
            isBuiltIn = false,
            contextWindow = context,
            maxOutputTokens = maxOutput,
            inputModalities = modalities.ifEmpty { if (attachment == true) listOf(ModelModalities.TEXT, ModelModalities.IMAGE) else listOf(ModelModalities.TEXT) },
            outputModalities = listOf(ModelModalities.TEXT),
            attachment = attachment,
            toolCall = toolCall,
            reasoning = reasoning,
            reasoningCapabilities = null,
            structuredOutput = row.bool("structured_output"),
            supportsTemperature = row.bool("temperature"),
            source = ModelSources.REMOTE,
            createdAt = System.currentTimeMillis(),
        ).boundTo(config)
    }

    /**
     * 判断模型是否可用于对话。
     *
     * @param model 模型条目
     * @return 可对话时为 true
     */
    private fun isChatCapable(model: ProviderModel): Boolean {
        val id = model.modelId.lowercase()
        if (id.startsWith("text-embedding") || id.contains("embedding") || id.contains("rerank") ||
            id.startsWith("whisper") || id.startsWith("tts") || id.contains("-tts") || id.contains("speech") ||
            id.startsWith("dall-e") || id.startsWith("gpt-image") || id.startsWith("imagen") ||
            id.startsWith("sora") || id.startsWith("moderation") || id.contains("audio-preview")
        ) return false
        return true
    }

    /**
     * 用官方目录补全远端模型元数据。
     *
     * @param source 来源
     * @param config 连接
     * @param models 远端模型
     * @return 补全后的模型
     */
    private fun enrich(source: String, config: AiProviderConfig, models: List<ProviderModel>): List<ProviderModel> {
        val official = OfficialModelCatalog.modelsForCatalog(source).associateBy { it.modelId.lowercase() }
        if (official.isEmpty()) return models
        return models.map { model ->
            val preset = official[model.modelId.lowercase()] ?: return@map model
            model.copy(
                displayName = model.displayName.takeUnless { it.isBlank() || it == model.modelId } ?: preset.displayName,
                ownedBy = model.ownedBy ?: preset.ownedBy,
                contextWindow = model.contextWindow ?: preset.contextWindow,
                maxOutputTokens = model.maxOutputTokens ?: preset.maxOutputTokens,
                inputModalities = if (model.source == ModelSources.REMOTE) preset.inputModalities else model.inputModalities,
                toolCall = model.toolCall ?: preset.toolCall,
                reasoning = model.reasoning ?: preset.reasoning,
                reasoningCapabilities = model.reasoningCapabilities ?: preset.reasoningCapabilities,
                structuredOutput = model.structuredOutput ?: preset.structuredOutput,
            )
        }
    }

    /**
     * 拉取 Anthropic 目录。
     *
     * @param config 连接配置
     * @return 模型条目
     */
    private suspend fun fetchAnthropic(config: AiProviderConfig): List<ProviderModel> {
        val base = config.baseUrl.trim().trimEnd('/')
        val url = ProviderUrls.anthropicModelsUrl(base)
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        val body = try {
            execute(request, config, base, config.customHeaders, config.apiKey, config.anthropicVersion, config.credentialSessionKey())
        } catch (failure: AgentModelFailure) {
            val fallback = BuiltinProviders.openAiModelsFallbackBaseUrl(config)
            if (failure.code != "HTTP_404" || fallback == null) throw failure
            val fallbackRequest = Request.Builder().url(ProviderUrls.openAiModelsUrl(fallback))
                .header("Accept", "application/json").get().apply {
                    if (config.apiKey.isNotBlank()) header("Authorization", "Bearer ${config.apiKey.trim()}")
                }.build()
            val fallbackBody = execute(fallbackRequest, config, fallback, config.customHeaders, "", config.anthropicVersion, config.credentialSessionKey())
            val root = runCatching { json.parseToJsonElement(fallbackBody) as? JsonObject }.getOrNull()
                ?: error("服务商模型目录格式无效")
            val rows = root["data"] as? JsonArray ?: error("服务商模型目录缺少列表")
            val source = ProviderSourceRegistry.resolve(config)
            return rows.mapNotNull { (it as? JsonObject)?.let { row -> parseModelRow(row, source, config) } }
                .distinctBy { it.modelId.lowercase() }.let { enrich(source, config, it) }
        }
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
            ?: error("Anthropic 模型目录格式无效")
        val data = root["data"] as? JsonArray ?: error("Anthropic 模型目录缺少 data 列表")
        val source = ProviderSourceRegistry.resolve(config)
        return data.mapNotNull { element ->
            val row = element as? JsonObject ?: error("服务商模型目录包含无效模型项")
            val id = row.string("id")?.trim()?.ifBlank { null } ?: return@mapNotNull null
            ProviderModel(
                modelKey = UUID.randomUUID().toString(),
                modelId = id,
                displayName = row.string("display_name") ?: id,
                ownedBy = "anthropic",
                enabled = true,
                contextWindow = row.positiveInt("context_window"),
                maxOutputTokens = row.positiveInt("max_output_tokens"),
                inputModalities = listOf(ModelModalities.TEXT, ModelModalities.IMAGE),
                outputModalities = listOf(ModelModalities.TEXT),
                toolCall = true,
                reasoning = true,
                source = ModelSources.REMOTE,
                createdAt = System.currentTimeMillis(),
            ).boundTo(config)
        }.distinctBy { it.modelId.lowercase() }.let { enrich(source, config, it) }
    }

    /**
     * 拉取 Gemini AI Studio 模型目录并在必要时分页。
     *
     * @param config 连接配置
     * @return 模型条目
     */
    private suspend fun fetchGemini(config: AiProviderConfig): List<ProviderModel> {
        val models = linkedMapOf<String, ProviderModel>()
        val seen = mutableSetOf<String>()
        var pageToken: String? = null
        do {
            val url = ProviderUrls.geminiModelsUrl(config.baseUrl) + "/?pageSize=1000" +
                (pageToken?.let { "&pageToken=${java.net.URLEncoder.encode(it, "UTF-8")}" } ?: "")
            val request = Request.Builder().url(url.replace("/?pageSize", "?pageSize")).header("Accept", "application/json").get().build()
            val body = execute(request, config, config.baseUrl, config.customHeaders, config.apiKey, config.anthropicVersion, config.credentialSessionKey())
            val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                ?: error("Gemini 模型目录格式无效")
            require(root["error"] == null || root["error"] is JsonNull) { "Gemini 返回了模型目录错误" }
            val entries = root["models"] as? JsonArray ?: error("Gemini 模型目录缺少 models 列表")
            entries.forEach { entry ->
                val row = entry as? JsonObject ?: error("Gemini 模型目录包含无效模型项")
                val id = row.string("name")?.trim()?.removePrefix("models/")?.takeIf { it.isNotBlank() }
                    ?: error("Gemini 模型目录缺少模型名称")
                val methods = (row["supportedGenerationMethods"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
                if (methods.isNotEmpty() && "generateContent" !in methods && "interactions" !in methods) return@forEach
                val capabilities = GeminiReasoningCapabilities.capabilitiesFor(id)
                val thinking = (row["thinking"] as? JsonPrimitive)?.booleanOrNull
                models.putIfAbsent(id.lowercase(), ProviderModel(
                    modelKey = UUID.randomUUID().toString(),
                    modelId = id,
                    displayName = row.string("displayName")?.takeIf { it.isNotBlank() } ?: id,
                    ownedBy = "google",
                    enabled = true,
                    contextWindow = row.positiveInt("inputTokenLimit"),
                    maxOutputTokens = row.positiveInt("outputTokenLimit"),
                    inputModalities = if (capabilities != null) listOf(ModelModalities.TEXT, ModelModalities.IMAGE) else listOf(ModelModalities.TEXT),
                    outputModalities = listOf(ModelModalities.TEXT),
                    toolCall = true.takeIf { capabilities != null },
                    reasoning = thinking ?: true.takeIf { capabilities != null },
                    reasoningCapabilities = capabilities.takeUnless { thinking == false },
                    source = ModelSources.REMOTE,
                    createdAt = System.currentTimeMillis(),
                ).boundTo(config))
            }
            val next = rowString(root, "nextPageToken")
            require(next == null || seen.add(next)) { "Gemini 模型目录返回重复分页令牌" }
            pageToken = next
        } while (pageToken != null)
        return enrich(ProviderSourceTypes.GEMINI, config, models.values.toList())
    }

    /**
     * 执行目录请求并返回 JSON 文本。
     *
     * @param request 请求
     * @param config 连接配置
     * @param baseUrl 实际基础地址
     * @param headers 自定义请求头
     * @param apiKey API Key
     * @param anthropicVersion Anthropic 版本
     * @param providerId 连接标识
     * @return 响应文本
     */
    private suspend fun execute(
        request: Request,
        config: AiProviderConfig,
        baseUrl: String,
        headers: List<ProviderCustomHeader>,
        apiKey: String,
        anthropicVersion: String,
        providerId: String,
    ): String {
        val merged = Headers.Builder().apply {
            if (apiKey.isNotBlank() && !ProviderAuthModes.isOAuth(config.authMode)) {
                when (config.effectiveProviderTypeFor(null)) {
                    ProviderTypes.ANTHROPIC -> add("x-api-key", apiKey.trim())
                    ProviderTypes.GEMINI -> add("x-goog-api-key", apiKey.trim())
                    else -> add("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
            if (config.effectiveProtocol == ApiProtocol.ANTHROPIC_MESSAGES) add("anthropic-version", anthropicVersion)
            ProviderRequestHeaders.mergeInto(this, baseUrl, headers, "catalog-" + providerId, authMode = config.authMode)
        }.build()
        val authorized = request.newBuilder().headers(merged).build()
        return suspendCancellableCoroutine { continuation ->
            val control = CoordinatedRunControl()
            continuation.invokeOnCancellation { control.cancel() }
            continuation.resumeWith(runCatching {
                authorizer.execute(providerId, config.authMode, authorized, control, probeClient) { response ->
                    if (!response.isSuccessful) {
                        throw AgentModelFailure.http(response.code, response.peekBody(16_384).string(), includeParameterDetails = true)
                    }
                    val bytes = response.peekBody(MAX_CATALOG_BYTES + 1).bytes()
                    require(bytes.size <= MAX_CATALOG_BYTES) { "服务商模型目录超过大小限制" }
                    bytes.toString(Charsets.UTF_8)
                }
            })
        }
    }

    /** 订阅凭据会话键：与编辑页登录写入保持一致，按连接配置隔离账号。 */
    private fun AiProviderConfig.credentialSessionKey(): String = configId.ifBlank { providerId }

    /**
     * 读取域 JSON 对象字段。
     *
     * @param key 字段名
     * @return 对象，缺失或类型不符时为 null
     */
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    /**
     * 读取域 JSON 数组字段。
     *
     * @param key 字段名
     * @return 数组，缺失或类型不符时为 null
     */
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    /**
     * 读取 JSON 字符串字段。
     *
     * @param key 字段名
     * @return 文本，缺失或非字符串时为 null
     */
    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    /**
     * 读取 JSON 布尔字段。
     *
     * @param key 字段名
     * @return 布尔值，缺失或非布尔时为 null
     */
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    /**
     * 读取 JSON 正整数字段。
     *
     * @param key 字段名
     * @return 正整数，缺失或非正数时为 null
     */
    private fun JsonObject.positiveInt(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }

    /**
     * 从异步响应对象读取分页令牌。
     *
     * @param root 响应
     * @param key 键
     * @return 令牌
     */
    private fun rowString(root: JsonObject, key: String): String? =
        (root[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private companion object {
        /** 目录最大读取字节数。 */
        const val MAX_CATALOG_BYTES = 4 * 1024 * 1024L

        /** 探测请求 JSON 内容类型。 */
        val JSON_PROBE_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
