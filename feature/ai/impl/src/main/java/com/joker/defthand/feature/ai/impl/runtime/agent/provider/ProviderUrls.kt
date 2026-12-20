package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Provider 端点地址拼接与校验。
 *
 * 基础地址统一去空白与尾部斜杠，各协议追加固定路径；Anthropic 与 Gemini 地址兼容带或不带版本段，
 * Vertex AI 地址按项目与地域规范化官方主机，并提供真实推理 POST 地址预览。
 */
internal object ProviderUrls {

    /** 官方 Vertex AI 主机。 */
    private const val OFFICIAL_VERTEX_HOST = "aiplatform.googleapis.com"

    /** Vertex AI 项目资源标识允许的字符。 */
    private val VERTEX_RESOURCE_ID = Regex("[A-Za-z0-9_-]+")

    /** Vertex AI 地域标识允许的字符。 */
    private val VERTEX_LOCATION_ID = Regex("[a-z0-9-]+")

    /** 已包含项目与地域的 Vertex AI 路径。 */
    private val VERTEX_PROJECT_PATH = Regex("/v1(?:beta1)?/projects/([A-Za-z0-9_-]+)/locations/([a-z0-9-]+)(?:/.*)?")

    /**
     * 规范化基础地址。
     *
     * @param baseUrl 用户填写的基础地址
     * @return 去空白与尾部斜杠后的基础地址
     */
    fun normalizeBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    /**
     * 判断基础地址是否为合法 HTTP(S) 地址。
     *
     * @param baseUrl 基础地址
     * @return 合法时为 true
     */
    fun isValidHttpBaseUrl(baseUrl: String): Boolean {
        val url = normalizeBaseUrl(baseUrl).toHttpUrlOrNull() ?: return false
        return url.host.isNotBlank()
    }

    /**
     * OpenAI 兼容协议的 Chat Completions 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun openAiChatCompletionsUrl(baseUrl: String): String = appendPath(baseUrl, "chat/completions")

    /**
     * OpenAI 兼容协议的 Responses 地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun openAiResponsesUrl(baseUrl: String): String = appendPath(baseUrl, "responses")

    /**
     * OpenAI 兼容协议的模型列表地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun openAiModelsUrl(baseUrl: String): String = appendPath(baseUrl, "models")

    /**
     * Anthropic 协议的 Messages 地址。
     *
     * 兼容官方根地址与常见的以 /v1 结尾的第三方地址，避免重复拼出 /v1/v1。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun anthropicMessagesUrl(baseUrl: String): String = appendAnthropicV1Path(baseUrl, "messages")

    /**
     * Anthropic 协议的模型列表地址。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun anthropicModelsUrl(baseUrl: String): String = appendAnthropicV1Path(baseUrl, "models")

    /**
     * Gemini 协议的 Interactions 地址。
     *
     * Gemini 官方根地址自动补 v1beta；第三方地址保留已填版本段。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun geminiInteractionsUrl(baseUrl: String): String =
        appendPath(geminiVersionBase(normalizeBaseUrl(baseUrl)), "interactions")

    /**
     * Gemini 协议的模型列表地址。
     *
     * 官方根地址自动补 v1beta；其他地址保留原样。
     *
     * @param baseUrl 接口基础地址
     * @return 完整请求地址
     */
    fun geminiModelsUrl(baseUrl: String): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val parsed = normalized.toHttpUrlOrNull()
        val versioned = if (parsed != null &&
            parsed.host.equals("generativelanguage.googleapis.com", ignoreCase = true) &&
            parsed.encodedPath.trimEnd('/').isEmpty()
        ) {
            appendPath(normalized, "v1beta")
        } else {
            geminiVersionBase(normalized)
        }
        return appendPath(versioned, "models")
    }

    /**
     * Gemini GenerateContent 的流式地址。
     *
     * @param baseUrl 接口基础地址
     * @param model 模型标识
     * @return 完整请求地址
     */
    fun geminiStreamGenerateContentUrl(baseUrl: String, model: String): String {
        val normalizedBase = geminiVersionBase(normalizeBaseUrl(baseUrl))
        val normalizedModel = model.trim().lowercase()
            .removePrefix("publishers/google/models/").removePrefix("models/").trim('/')
        return "${appendPath(normalizedBase, "models/$normalizedModel")}:streamGenerateContent?alt=sse"
    }

    /**
     * Vertex AI GenerateContent 的流式地址。
     *
     * @param baseUrl 接口基础地址
     * @param model 模型标识
     * @param project Vertex AI 项目标识
     * @param location Vertex AI 地域
     * @return 完整请求地址
     */
    fun vertexStreamGenerateContentUrl(
        baseUrl: String,
        model: String,
        project: String = "",
        location: String = "global",
    ): String = "${vertexChatModelBaseUrl(baseUrl, model, project, location)}:streamGenerateContent?alt=sse"

    /**
     * Vertex AI GenerateContent 的单次请求地址。
     *
     * @param baseUrl 接口基础地址
     * @param model 模型标识
     * @param project Vertex AI 项目标识
     * @param location Vertex AI 地域
     * @return 完整请求地址
     */
    fun vertexGenerateContentUrl(
        baseUrl: String,
        model: String,
        project: String = "",
        location: String = "global",
    ): String = "${vertexModelBaseUrl(baseUrl, model, project, location)}:generateContent"

    /**
     * Gemini GenerateContent 的单次非流式请求地址。
     *
     * @param baseUrl 接口基础地址
     * @param model 模型标识
     * @return 完整请求地址
     */
    fun geminiGenerateContentUrl(baseUrl: String, model: String): String {
        val normalizedBase = geminiVersionBase(normalizeBaseUrl(baseUrl))
        val normalizedModel = normalizeGeminiModel(model)
        return "${appendPath(normalizedBase, "models/$normalizedModel")}:generateContent"
    }

    /**
     * Vertex AI token 计数探测地址。
     *
     * @param baseUrl 接口基础地址
     * @param model 模型标识
     * @param project Vertex AI 项目标识
     * @param location Vertex AI 地域
     * @return 完整请求地址
     */
    fun vertexCountTokensUrl(
        baseUrl: String,
        model: String,
        project: String = "",
        location: String = "global",
    ): String = "${vertexChatModelBaseUrl(baseUrl, model, project, location)}:countTokens"

    /**
     * 预览推理请求地址。
     *
     * @param protocol 线协议
     * @param baseUrl 基础地址
     * @param vertexProject Vertex AI 项目标识
     * @param vertexLocation Vertex AI 地域
     * @param model 模型标识占位，默认 {model}
     * @return 完整 POST 地址，地址无效时为 null
     */
    fun previewInferenceUrl(
        protocol: ApiProtocol,
        baseUrl: String,
        vertexProject: String = "",
        vertexLocation: String = "global",
        model: String = "{model}",
    ): String? {
        val normalized = normalizeBaseUrl(baseUrl)
        if (!isValidHttpBaseUrl(normalized)) return null
        return when (protocol) {
            ApiProtocol.OPENAI_RESPONSES -> openAiResponsesUrl(normalized)
            ApiProtocol.ANTHROPIC_MESSAGES -> anthropicMessagesUrl(normalized)
            ApiProtocol.OPENAI_CHAT_COMPLETIONS -> openAiChatCompletionsUrl(normalized)
            ApiProtocol.GEMINI_INTERACTIONS -> geminiInteractionsUrl(normalized)
            ApiProtocol.GEMINI_GENERATE_CONTENT -> geminiStreamGenerateContentUrl(normalized, model)
            ApiProtocol.GEMINI_VERTEX_AI -> {
                val apiBase = if (isOfficialVertexBaseUrl(normalized) &&
                    normalized.toHttpUrlOrNull()?.encodedPath == "/"
                ) {
                    appendPath(normalized, BuiltinProviders.VERTEX_DEFAULT_BASE_URL.substringAfterLast('/'))
                } else normalized
                "${vertexModelBaseUrl(apiBase, model, vertexProject, vertexLocation)}:streamGenerateContent?alt=sse"
            }
        }
    }

    /**
     * 校验 Vertex AI 对话端点参数。
     *
     * @param baseUrl 接口基础地址
     * @param project 项目标识
     * @param location 地域
     * @throws IllegalArgumentException 地址、项目或地域不合法时
     */
    fun validateVertexChatEndpoint(baseUrl: String, project: String, location: String) {
        val url = requireNotNull(normalizeBaseUrl(baseUrl).toHttpUrlOrNull()) { "Vertex AI 接口地址无效。" }
        require(url.isHttps || url.host in setOf("localhost", "127.0.0.1", "::1")) {
            "Vertex AI 接口必须使用 HTTPS，本机调试地址除外。"
        }
        require(url.query == null && url.fragment == null && url.username.isEmpty() && url.password.isEmpty()) {
            "Vertex AI 接口地址不能包含查询参数、片段或凭据。"
        }
        val projectId = project.trim()
        require(projectId.isEmpty() || VERTEX_RESOURCE_ID.matches(projectId)) { "Vertex AI Project ID 或项目编号无效。" }
        val region = location.trim().lowercase().ifEmpty { "global" }
        require(VERTEX_LOCATION_ID.matches(region)) { "Vertex AI Location 无效。" }
        if (isOfficialVertexHost(url.host)) {
            val scoped = VERTEX_PROJECT_PATH.matchEntire(url.encodedPath)
            require(scoped != null || url.encodedPath in setOf("/", "/v1", "/v1beta1")) {
                "Vertex AI 官方地址应填写 API 根地址或项目与地域路径。"
            }
            require(projectId.isNotEmpty() || scoped != null) {
                "Gemini 4 需要标准 Vertex AI 项目，请填写 Project ID 或项目编号。"
            }
            require(scoped == null || projectId.isEmpty() ||
                (projectId == scoped.groupValues[1] && region == scoped.groupValues[2])) {
                "Vertex AI 接口地址中的项目和地域必须与配置一致。"
            }
        }
    }

    /**
     * 判断基础地址是否属于官方 Vertex AI 主机。
     *
     * @param baseUrl 基础地址
     * @return 官方主机时为 true
     */
    fun isOfficialVertexBaseUrl(baseUrl: String): Boolean {
        val host = normalizeBaseUrl(baseUrl).toHttpUrlOrNull()?.host ?: return false
        return isOfficialVertexHost(host)
    }

    /**
     * 官方 Vertex 根地址缺少项目路径时，需要单独填写项目标识。
     * @param baseUrl 当前输入的基础地址
     * @return 是否需要项目字段
     */
    fun requiresVertexProject(baseUrl: String): Boolean {
        val url = baseUrl.trim().trimEnd('/').toHttpUrlOrNull() ?: return false
        return isOfficialVertexHost(url.host) && !VERTEX_PROJECT_PATH.matches(url.encodedPath)
    }

    /**
     * 解析配置实际生效的 Vertex 地域。
     *
     * @param baseUrl 基础地址
     * @param location 配置地域
     * @return 地址中携带的地域，否则为配置值或 global
     */
    fun vertexConfiguredLocation(baseUrl: String, location: String): String =
        normalizeBaseUrl(baseUrl).toHttpUrlOrNull()?.encodedPath?.let(VERTEX_PROJECT_PATH::matchEntire)
            ?.groupValues?.get(2) ?: location.trim().lowercase().ifBlank { "global" }

    /**
     * 判断模型是否属于 Vertex AI 对话支持的 Gemini 4 系列。
     *
     * @param modelId 模型标识
     * @return 属于时返回 true
     */
    fun isVertexGemini4(modelId: String): Boolean {
        val normalized = normalizeGeminiModel(modelId)
        return normalized.startsWith("gemini-4-") && normalized.length > "gemini-4-".length
    }

    /**
     * 规范化 Gemini 模型标识。
     *
     * @param modelId 模型标识
     * @return 去前缀与小写后的模型标识
     */
    fun normalizeGeminiModel(modelId: String): String = modelId.trim().lowercase()
        .removePrefix("publishers/google/models/").removePrefix("models/")

    /**
     * 解析官方 Vertex AI 主机下的完整模型请求根地址。
     *
     * @param baseUrl 基础地址
     * @param model 模型标识
     * @param project 项目标识
     * @param location 地域
     * @return 模型请求根地址
     */
    private fun vertexChatModelBaseUrl(baseUrl: String, model: String, project: String, location: String): String {
        validateVertexChatEndpoint(baseUrl, project, location)
        require(isVertexGemini4(model)) { "Vertex AI 对话仅支持 Gemini 4 系列模型。" }
        val apiBase = if (isOfficialVertexBaseUrl(baseUrl) &&
            normalizeBaseUrl(baseUrl).toHttpUrlOrNull()?.encodedPath == "/"
        ) {
            appendPath(baseUrl, BuiltinProviders.VERTEX_DEFAULT_BASE_URL.substringAfterLast('/'))
        } else baseUrl
        return vertexModelBaseUrl(apiBase, model, project, location)
    }

    /**
     * 构造 Vertex AI 模型根地址，按官方主机规则切换地域主机。
     *
     * @param baseUrl 基础地址
     * @param model 模型标识
     * @param project 项目标识
     * @param location 地域
     * @return 模型根地址
     */
    private fun vertexModelBaseUrl(baseUrl: String, model: String, trimmedProject: String, location: String): String {
        val normalizedBase = normalizeBaseUrl(baseUrl)
        val normalizedModel = model.trim()
            .removePrefix("models/")
            .removePrefix("publishers/google/models/")
            .trim('/')
        val project = trimmedProject.trim()
        val normalizedLocation = location.trim().lowercase().ifBlank { "global" }
        val scoped = normalizedBase.toHttpUrlOrNull()?.encodedPath?.let(VERTEX_PROJECT_PATH::matchEntire)
        val resolvedBase = resolveVertexHost(
            normalizedBase, scoped?.groupValues?.get(1) ?: project,
            scoped?.groupValues?.get(2) ?: normalizedLocation,
        )
        val hasProjectPath = resolvedBase.contains("/projects/", ignoreCase = true)
        val path = if (project.isNotEmpty() && !hasProjectPath) {
            "projects/$project/locations/$normalizedLocation/publishers/google/models/$normalizedModel"
        } else {
            "publishers/google/models/$normalizedModel"
        }
        return appendPath(resolvedBase, path)
    }

    /**
     * 按官方主机规则切换地域主机。
     *
     * @param baseUrl 基础地址
     * @param project 项目标识
     * @param location 地域
     * @return 目标主机下的基础地址
     */
    private fun resolveVertexHost(baseUrl: String, project: String, location: String): String {
        if (project.isEmpty()) return baseUrl
        val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
        if (!isOfficialVertexHost(parsed.host)) return baseUrl
        val targetHost = when (location) {
            "global" -> OFFICIAL_VERTEX_HOST
            "us", "eu" -> "aiplatform.$location.rep.googleapis.com"
            else -> "$location-$OFFICIAL_VERTEX_HOST"
        }
        return if (parsed.host == targetHost) {
            baseUrl
        } else {
            val rebuilt = parsed.newBuilder().host(targetHost).build().toString().trimEnd('/')
            rebuilt
        }
    }

    /**
     * 判断主机是否属于 Vertex AI 官方主机族。
     *
     * @param host 主机名
     * @return 官方主机时为 true
     */
    private fun isOfficialVertexHost(host: String): Boolean = host == OFFICIAL_VERTEX_HOST ||
        host.endsWith("-$OFFICIAL_VERTEX_HOST") || host in setOf("aiplatform.us.rep.googleapis.com", "aiplatform.eu.rep.googleapis.com")

    /**
     * 为 Anthropic 地址追加版本段后的端点。
     *
     * @param baseUrl 基础地址
     * @param endpoint 端点名
     * @return 完整地址
     */
    private fun appendAnthropicV1Path(baseUrl: String, endpoint: String): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val encodedPath = normalized.toHttpUrlOrNull()?.encodedPath?.trimEnd('/').orEmpty()
        return if (encodedPath.equals("/v1", ignoreCase = true) || encodedPath.endsWith("/v1", ignoreCase = true)) {
            appendPath(normalized, endpoint)
        } else {
            appendPath(normalized, "v1/$endpoint")
        }
    }

    /**
     * 为 Gemini 官方地址补齐版本段。
     *
     * @param normalizedBase 规范化后的基础地址
     * @return 带版本段的基础地址
     */
    private fun geminiVersionBase(normalizedBase: String): String {
        val encodedPath = normalizedBase.toHttpUrlOrNull()?.encodedPath?.trimEnd('/').orEmpty()
        return if (encodedPath.isEmpty()) appendPath(normalizedBase, "v1beta") else normalizedBase
    }

    /**
     * 在基础地址后追加路径。
     *
     * @param baseUrl 接口基础地址
     * @param path 协议固定路径
     * @return 完整请求地址
     */
    private fun appendPath(baseUrl: String, path: String): String =
        "${normalizeBaseUrl(baseUrl)}/${path.trimStart('/')}"

    /**
     * 按模型生效协议解析真实 POST 地址。
     *
     * @param config 持久化连接配置
     * @param model 模型标识
     * @return 完整推理 POST 地址
     */
    fun resolveInferenceUrl(config: AiProviderConfig, model: String): String {
        val typed = config.copy(model = model, openAiEndpointMode = config.effectiveOpenAiEndpointModeFor(null),
            geminiEndpointMode = config.effectiveGeminiEndpointModeFor(null), providerType = config.effectiveProtocolFor(null).runtimeProviderType)
        return when (config.effectiveProtocol) {
            ApiProtocol.ANTHROPIC_MESSAGES -> anthropicMessagesUrl(typed.baseUrl)
            ApiProtocol.OPENAI_RESPONSES -> openAiResponsesUrl(typed.baseUrl)
            ApiProtocol.OPENAI_CHAT_COMPLETIONS -> openAiChatCompletionsUrl(typed.baseUrl)
            ApiProtocol.GEMINI_INTERACTIONS -> geminiInteractionsUrl(typed.baseUrl)
            ApiProtocol.GEMINI_GENERATE_CONTENT -> geminiStreamGenerateContentUrl(typed.baseUrl, model)
            ApiProtocol.GEMINI_VERTEX_AI -> {
                val apiBase = if (isOfficialVertexBaseUrl(typed.baseUrl) &&
                    normalizeBaseUrl(typed.baseUrl).toHttpUrlOrNull()?.encodedPath == "/"
                ) {
                    appendPath(typed.baseUrl, BuiltinProviders.VERTEX_DEFAULT_BASE_URL.substringAfterLast('/'))
                } else typed.baseUrl
                "${vertexModelBaseUrl(apiBase, model, config.vertexProject, config.vertexLocation)}:streamGenerateContent?alt=sse"
            }
        }
    }
}