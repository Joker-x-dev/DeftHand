package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelModalities
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ModelSources
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderConnectionProfile
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderHeaderRules
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderUrls
import java.util.UUID
import kotlinx.serialization.json.Json

/**
 * 供应商表单草稿。
 *
 * 承载连接级输入与当前模型的可编辑覆写：名称、线协议与端点、认证方式、API Key、Vertex AI 项目与
 * 地域、Anthropic 协议版本、托管联网搜索、自定义请求头与请求体、模型标识、上下文窗口、最大输出、
 * 图片输入、思考开关与强度、模型级协议与地址覆写、系统提示和启用状态。草稿与持久化模型
 * [AiProviderConfig] 分离，未保存输入不进入内存配置，校验与转换集中在 [toConfig]。
 *
 * @property configId 正在编辑的配置标识，空字符串表示新增
 * @property providerId 服务商标识
 * @property providerName 配置名称，可由用户重命名
 * @property providerType 协议族
 * @property providerSourceType 来源类型
 * @property protocol 当前线协议
 * @property baseUrl 接口基础地址
 * @property authMode 认证方式
 * @property apiKey API Key，账号订阅认证模式下为空
 * @property anthropicVersion Anthropic 协议版本
 * @property modelKey 当前模型条目标识，空字符串表示待新建
 * @property model 当前模型标识
 * @property contextWindow 上下文窗口覆写文本，空字符串表示沿用模型元数据
 * @property maxOutputTokens 最大输出 Token 覆写文本，空字符串表示沿用模型元数据
 * @property supportsVision 当前模型是否支持图片输入
 * @property thinkingEnabled 是否启用思考输出
 * @property reasoningEffort 思考强度
 * @property reasoningCapabilities 当前模型生效的思考能力约束
 * @property modelProtocolOverride 当前模型线协议覆写标识，空字符串表示沿用连接协议
 * @property modelBaseUrlOverride 当前模型接口地址覆写
 * @property systemPrompt 服务商级系统提示，空字符串表示使用 Agent 层默认提示
 * @property hostedWebSearchEnabled 是否启用服务商托管的联网搜索
 * @property customHeaders 自定义请求头列表
 * @property customBodyJson 自定义请求体 JSON 文本
 * @property vertexProject Vertex AI 项目标识
 * @property vertexLocation Vertex AI 地域
 * @property enabled 是否启用该配置
 */
internal data class ProviderConfigDraft(
    val configId: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val providerType: String = ProviderTypes.OPENAI_COMPATIBLE,
    val providerSourceType: String = "",
    val protocol: ApiProtocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
    val baseUrl: String = "",
    val authMode: String = ProviderAuthModes.API_KEY,
    val apiKey: String = "",
    val anthropicVersion: String = ModelConfig.DEFAULT_ANTHROPIC_VERSION,
    val modelKey: String = "",
    val model: String = "",
    val contextWindow: String = "",
    val maxOutputTokens: String = "",
    val supportsVision: Boolean = true,
    val thinkingEnabled: Boolean = false,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.OFF,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val modelProtocolOverride: String = "",
    val modelBaseUrlOverride: String = "",
    val systemPrompt: String = "",
    val hostedWebSearchEnabled: Boolean = false,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val customBodyJson: String = "",
    val vertexProject: String = "",
    val vertexLocation: String = "global",
    val enabled: Boolean = true,
) {

    /** 是否尚未保存的新增连接。 */
    val isNew: Boolean get() = configId.isEmpty()

    /** 认证方式是否为订阅账号登录。 */
    val isOAuth: Boolean get() = ProviderAuthModes.isOAuth(authMode)

    /** 是否展示 Anthropic 协议版本。 */
    val supportsAnthropicVersion: Boolean get() = protocol.isAnthropic

    /** 是否展示并允许托管联网搜索。 */
    val supportsHostedWebSearch: Boolean get() = protocol.supportsHostedWebSearch

    /** 是否展示 Vertex AI 项目与地域。 */
    val supportsVertexConfig: Boolean get() = protocol.isVertexAi

    /** 是否需要 API Key。 */
    val apiKeyRequired: Boolean get() = !isOAuth

    /** 当前可选思考强度：模型声明能力时按其约束，未声明时提供全部强度。 */
    val selectableReasoningEfforts: List<ReasoningEffort>
        get() = reasoningCapabilities?.selectableEfforts ?: DEFAULT_REASONING_EFFORTS

    /** 思考开关是否被当前模型能力强制锁定。 */
    val thinkingLocked: Boolean get() = reasoningCapabilities?.mandatory == true

    /** 当前连接是否允许单模型协议与接口地址覆写。 */
    val supportsModelProtocolOverride: Boolean
        get() = ProviderConnectionProfile.forAuthMode(authMode) == null &&
            !(BuiltinProviders.providerById(providerId)?.isBuiltIn == true && providerId == BuiltinProviders.GEMINI_ID) &&
            protocol in ApiProtocol.MODEL_OVERRIDABLE

    /** 当前连接可选线协议。 */
    val allowedProtocols: List<ApiProtocol>
        get() {
            val builtin = BuiltinProviders.providerById(providerId) ?: return ApiProtocol.entries
            if (isNew || !builtin.isBuiltIn) return ApiProtocol.entries
            val allowed = builtin.allowedProtocols(isNew = false)
            // 已保存配置选择过通用协议时保留当前协议在候选中，避免下拉错误显示首个选项。
            return if (protocol in allowed) allowed else listOf(protocol) + allowed
        }

    /** 当前服务商可选的账号登录方式，仅 API Key 时为 null。 */
    val accountAuthMode: String?
        get() {
            if (isOAuth) return authMode
            val builtin = BuiltinProviders.providerById(providerId)?.takeIf { it.isBuiltIn } ?: return null
            return builtin.accountAuthMode.takeIf { it.isNotBlank() }
        }

    /** 账号登录是否具备客户端与端点配置，不可用时表单不展示登录入口。 */
    val accountLoginSupported: Boolean
        get() = accountAuthMode?.let { SubscriptionAuthProvider.forAuthMode(it)?.loginSupported == true } == true

    /** 真实推理 POST 地址预览。 */
    val endpointPreview: String?
        get() = ProviderUrls.previewInferenceUrl(
            protocol = protocol,
            baseUrl = baseUrl,
            vertexProject = vertexProject,
            vertexLocation = vertexLocation,
        )

    /** 自定义请求体解析结果。 */
    val customBodyParsed: ProviderCustomBodyCodec.ParseResult
        get() = ProviderCustomBodyCodec.parseJsonObject(customBodyJson)

    /**
     * 切换线协议。
     *
     * 内置服务商当前地址为已知官方默认地址时替换为目标协议官方地址；自定义中转保持不变。
     * 不支持托管搜索或单模型覆盖的协议同步收敛对应取值。
     *
     * @param next 目标协议
     * @param providerId 内置服务商标识，非内置传 null
     * @return 收敛后的草稿
     */
    fun withProtocol(next: ApiProtocol, providerId: String? = this.providerId.takeIf { id -> BuiltinProviders.providerById(id)?.isBuiltIn == true }): ProviderConfigDraft {
        val updated = copy(
            protocol = next,
            providerType = next.runtimeProviderType,
            baseUrl = BuiltinProviders.switchBaseUrlForProtocol(providerId, baseUrl, next),
            hostedWebSearchEnabled = hostedWebSearchEnabled && next.supportsHostedWebSearch,
            vertexLocation = vertexLocation.ifBlank { "global" },
        )
        return updated.copy(
            modelProtocolOverride = if (updated.supportsModelProtocolOverride) modelProtocolOverride else "",
            modelBaseUrlOverride = if (updated.supportsModelProtocolOverride) modelBaseUrlOverride else "",
        )
    }

    /**
     * 切换认证方式。
     *
     * 订阅方式绑定官方地址与 Responses 协议；切回 API Key 时恢复原草稿中 API Key 初始值或内置默认值。
     *
     * @param mode 目标认证方式
     * @param originalDraft 打开表单时的初始草稿
     * @return 收敛后的草稿
     */
    fun withAuthMode(mode: String, originalDraft: ProviderConfigDraft = this): ProviderConfigDraft {
        val profile = ProviderConnectionProfile.forAuthMode(mode)
        if (profile != null) {
            val bound = ApiProtocol.fromStorage(profile.providerType, openAiEndpointMode = profile.endpointMode)
            return copy(
                authMode = mode,
                providerType = profile.providerType,
                providerSourceType = profile.sourceType,
                baseUrl = profile.baseUrl,
                protocol = bound,
                hostedWebSearchEnabled = hostedWebSearchEnabled && bound.supportsHostedWebSearch,
                modelProtocolOverride = "",
                modelBaseUrlOverride = "",
            )
        }
        if (originalDraft.authMode == ProviderAuthModes.API_KEY) {
            val restored = copy(authMode = mode, baseUrl = originalDraft.baseUrl, protocol = originalDraft.protocol)
            return restored.copy(
                modelProtocolOverride = if (restored.supportsModelProtocolOverride) originalDraft.modelProtocolOverride else "",
                modelBaseUrlOverride = if (restored.supportsModelProtocolOverride) originalDraft.modelBaseUrlOverride else "",
            )
        }
        val fallback = BuiltinProviders.providerById(
            if (this.authMode == ProviderAuthModes.XAI_GROK) BuiltinProviders.XAI_ID else BuiltinProviders.OPENAI_ID,
        ) ?: return copy(authMode = mode)
        return copy(
            authMode = mode,
            baseUrl = fallback.baseUrl,
            protocol = fallback.toProviderConfig().effectiveProtocol,
            modelProtocolOverride = "",
            modelBaseUrlOverride = "",
        )
    }

    /**
     * 应用深度思考默认值。
     *
     * 新建配置时以全局默认值决定思考开关的初始状态：默认开启时使用模型默认强度，关闭时为 OFF；
     * 模型强制思考时保持开启。编辑已有配置不应用该默认值。
     *
     * @param enabled 全局默认是否启用思考
     * @return 应用默认值后的草稿
     */
    fun withThinkingDefault(enabled: Boolean): ProviderConfigDraft {
        val resolved = enabled || thinkingLocked
        return copy(
            thinkingEnabled = resolved,
            reasoningEffort = if (resolved) ReasoningEffort.DEFAULT else ReasoningEffort.OFF,
        )
    }

    /**
     * 切换当前模型，并回填已有模型或远端预设声明的模型级取值。
     *
     * @param modelId 选中的模型标识
     * @param existing 所属连接中已保存的同标识模型
     * @param preset 远端目录或官方目录中的同标识模型
     * @return 应用模型选择后的草稿
     */
    fun selectingModel(modelId: String, existing: ProviderModel? = null, preset: ProviderModel? = null): ProviderConfigDraft {
        val trimmed = modelId.trim()
        val source = existing ?: preset ?: return copy(modelKey = "", model = trimmed)
        val selectedExisting = existing != null
        return copy(
            modelKey = existing?.modelKey.orEmpty(),
            model = trimmed,
            contextWindow = (existing?.contextWindowOverride ?: preset?.contextWindowOverride)?.toString().orEmpty(),
            maxOutputTokens = (existing?.maxOutputTokensOverride ?: preset?.maxOutputTokensOverride)?.toString().orEmpty(),
            supportsVision = source.supportsVision,
            reasoningCapabilities = source.effectiveReasoningCapabilities ?: source.reasoningCapabilities,
            modelProtocolOverride = (existing?.apiProtocolOverride ?: preset?.apiProtocolOverride)
                ?.let(ApiProtocol::normalizeOverride)?.wireId.orEmpty(),
            modelBaseUrlOverride = existing?.baseUrlOverride ?: preset?.baseUrlOverride.orEmpty(),
            thinkingEnabled = if (selectedExisting) source.effectiveReasoning ?: thinkingEnabled else thinkingEnabled,
        )
    }

    /**
     * 校验并转换为可持久化配置。
     *
     * 连接级字段写入配置本身，当前模型选择与覆写写入模型目录并同步旧版单模型字段，未编辑的模型元数据
     * 与运行字段沿用原值；切换服务商后旧模型不再沿用。
     *
     * @param base 已保存配置，用于保留未编辑字段与既有模型目录
     * @param requireModel 是否要求非账号订阅连接必须填写模型
     * @param modelPreset 当前模型在远端或官方目录中的预设元数据
     * @return 转换成功的新配置或首个校验失败原因
     */
    fun toConfig(
        base: AiProviderConfig,
        requireModel: Boolean = true,
        modelPreset: ProviderModel? = null,
    ): ProviderConfigParseResult {
        val trimmedName = providerName.trim()
        if (trimmedName.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.NAME_MISSING)
        val profile = ProviderConnectionProfile.forAuthMode(authMode)
        val trimmedUrl = (profile?.baseUrl ?: baseUrl.trim()).trimEnd('/')
        if (profile == null) {
            if (trimmedUrl.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.BASE_URL_MISSING)
            if (!ProviderUrls.isValidHttpBaseUrl(trimmedUrl)) return ProviderConfigParseResult.Failure(ProviderConfigIssue.BASE_URL_INVALID)
            if (protocol.isVertexAi) {
                try {
                    ProviderUrls.validateVertexChatEndpoint(trimmedUrl, vertexProject, vertexLocation)
                } catch (_: IllegalArgumentException) {
                    return ProviderConfigParseResult.Failure(ProviderConfigIssue.VERTEX_INVALID)
                }
            }
        }
        val trimmedKey = apiKey.trim()
        if (!isOAuth && trimmedKey.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.API_KEY_MISSING)
        val trimmedModel = model.trim()
        if (requireModel && !isOAuth && trimmedModel.isEmpty()) {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.MODEL_MISSING)
        }
        val resolvedContextWindow = contextWindow.parseOptionalPositiveInt().getOrElse {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.CONTEXT_WINDOW_INVALID)
        }
        val resolvedMaxOutput = maxOutputTokens.parseOptionalPositiveInt().getOrElse {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID)
        }
        val resolvedHeaders = customHeaders.filterNot { it.name.isBlank() && it.value.isBlank() }
        ProviderHeaderRules.validationError(resolvedHeaders)?.let { error ->
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.CUSTOM_HEADERS_INVALID, error)
        }
        val parsedBody = customBodyParsed
        if (parsedBody is ProviderCustomBodyCodec.ParseResult.Invalid) {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.CUSTOM_BODY_INVALID, customBodyError(parsedBody.error))
        }
        val entries = (parsedBody as ProviderCustomBodyCodec.ParseResult.Valid).entries
        val effectiveProtocol = if (profile != null) ApiProtocol.OPENAI_RESPONSES else protocol
        val sameProvider = base.providerId == providerId
        val resolvedSource = when {
            profile != null -> profile.sourceType
            else -> BuiltinProviders.providerById(providerId)?.takeIf { it.isBuiltIn }?.providerSourceType
                ?: if (sameProvider && base.providerSourceType.isNotBlank()) base.providerSourceType else ProviderSourceTypes.CUSTOM
        }
        val normalizedHeaders = resolvedHeaders.map { it.copy(name = it.name.trim(), value = it.value.trim()) }
        val normalizedProtocolOverride = ApiProtocol.normalizeOverride(modelProtocolOverride)
        val normalizedBaseUrlOverride = modelBaseUrlOverride.trim().takeIf { it.isNotEmpty() }
        val allowsOverride = !isOAuth &&
            !(BuiltinProviders.providerById(providerId)?.isBuiltIn == true && providerId == BuiltinProviders.GEMINI_ID) &&
            effectiveProtocol in ApiProtocol.MODEL_OVERRIDABLE
        if (allowsOverride && normalizedBaseUrlOverride != null && !normalizedBaseUrlOverride.isHttpUrl()) {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.MODEL_BASE_URL_INVALID)
        }
        val resolvedEffort = resolveReasoningEffort()
        val preset = modelPreset?.takeIf { it.modelId.equals(trimmedModel, ignoreCase = true) }
        var models = base.models
        var activeKey = base.selectedModelKey
        var activeModel = base.activeModel
        if (trimmedModel.isNotEmpty()) {
            if (models.isNotEmpty()) {
                val target = models.firstOrNull { it.modelKey == modelKey && it.modelId.equals(trimmedModel, true) }
                    ?: models.firstOrNull { it.modelId.equals(trimmedModel, true) }
                    ?: models.firstOrNull { it.modelKey == modelKey }
                    ?: activeModel
                    ?: models.first()
                val updatedModel = buildModelEntry(
                    existing = target,
                    preset = preset,
                    fallbackKey = "model-${UUID.randomUUID()}",
                    parsedContextWindow = resolvedContextWindow,
                    parsedMaxOutput = resolvedMaxOutput,
                    allowsOverride = allowsOverride,
                    protocolOverride = normalizedProtocolOverride?.wireId,
                    baseUrlOverride = normalizedBaseUrlOverride.takeIf { allowsOverride },
                    resolvedEffort = resolvedEffort,
                    fallbackCapabilities = base.reasoningCapabilities,
                )
                models = models.map { if (it.modelKey == target.modelKey) updatedModel else it }
                activeKey = updatedModel.modelKey
                activeModel = updatedModel
            } else {
                val updatedModel = buildModelEntry(
                    existing = null,
                    preset = preset,
                    fallbackKey = "model-${UUID.randomUUID()}",
                    parsedContextWindow = resolvedContextWindow,
                    parsedMaxOutput = resolvedMaxOutput,
                    allowsOverride = allowsOverride,
                    protocolOverride = normalizedProtocolOverride?.wireId,
                    baseUrlOverride = normalizedBaseUrlOverride.takeIf { allowsOverride },
                    resolvedEffort = resolvedEffort,
                    fallbackCapabilities = base.reasoningCapabilities,
                )
                models = listOf(updatedModel)
                activeKey = updatedModel.modelKey
                activeModel = updatedModel
            }
        } else if (activeModel != null) {
            activeKey = activeModel.modelKey
        }
        val updated = base.copy(
            configId = configId,
            providerId = providerId,
            providerName = trimmedName,
            providerType = effectiveProtocol.runtimeProviderType,
            providerSourceType = resolvedSource,
            baseUrl = trimmedUrl,
            authMode = authMode,
            apiKey = if (isOAuth) "" else trimmedKey,
            model = activeModel?.modelId ?: trimmedModel.ifEmpty { base.model },
            modelDisplayName = activeModel?.displayName ?: if (sameProvider) base.modelDisplayName else "",
            contextWindow = activeModel?.effectiveContextWindow ?: if (activeModel == null && trimmedModel.isEmpty()) base.contextWindow else null,
            supportsVision = activeModel?.supportsVision ?: supportsVision,
            maxOutputTokens = activeModel?.effectiveMaxOutputTokens ?: if (activeModel == null && trimmedModel.isEmpty()) base.maxOutputTokens else null,
            hostedWebSearchEnabled = hostedWebSearchEnabled && effectiveProtocol.supportsHostedWebSearch,
            openAiEndpointMode = if (effectiveProtocol.isOpenAi) effectiveProtocol.openAiEndpointMode else OpenAiEndpointMode.CHAT_COMPLETIONS,
            geminiEndpointMode = if (effectiveProtocol.isGemini) effectiveProtocol.geminiEndpointMode else GeminiEndpointMode.AI_STUDIO,
            vertexProject = if (protocol.isVertexAi && profile == null) vertexProject.trim() else "",
            vertexLocation = if (protocol.isVertexAi && profile == null) vertexLocation.trim().ifBlank { "global" } else base.vertexLocation,
            anthropicVersion = anthropicVersion.trim().ifBlank { ModelConfig.DEFAULT_ANTHROPIC_VERSION },
            thinkingEnabled = resolvedEffort.enablesReasoning,
            reasoningEffort = resolvedEffort,
            reasoningCapabilities = reasoningCapabilities,
            systemPrompt = systemPrompt.trim(),
            customHeaders = normalizedHeaders,
            customBody = entries,
            extraBodyJson = "",
            enabled = enabled,
            models = if (sameProvider || base.models.isEmpty()) models else emptyList(),
            selectedModelKey = if (sameProvider || base.models.isEmpty()) activeKey else "",
            supportsSearchSuggestions = if (sameProvider) base.supportsSearchSuggestions else false,
        )
        return ProviderConfigParseResult.Success(updated)
    }

    /**
     * 更新当前模型条目并保留未在表单展示的模型能力。
     *
     * @param existing 所属连接中的既有模型条目
     * @param preset 同标识的目录预设
     * @param fallbackKey 新建条目的模型标识
     * @param parsedContextWindow 上下文窗口覆写
     * @param parsedMaxOutput 最大输出覆写
     * @param allowsOverride 连接是否允许模型级协议与地址覆写
     * @param protocolOverride 模型级协议覆写标识
     * @param baseUrlOverride 模型级接口地址覆写
     * @param resolvedEffort 纳入模型能力约束后的思考强度
     * @param fallbackCapabilities 旧版连接声明的思考能力
     * @return 收敛后的模型条目
     */
    private fun buildModelEntry(
        existing: ProviderModel?,
        preset: ProviderModel?,
        fallbackKey: String,
        parsedContextWindow: Int?,
        parsedMaxOutput: Int?,
        allowsOverride: Boolean,
        protocolOverride: String?,
        baseUrlOverride: String?,
        resolvedEffort: ReasoningEffort,
        fallbackCapabilities: ModelReasoningCapabilities?,
    ): ProviderModel {
        val source = existing ?: preset
        val baseModel = source ?: ProviderModel(modelKey = fallbackKey, modelId = model.trim())
        val sameModelId = existing?.modelId?.equals(model.trim(), ignoreCase = true) == true
        val displayName = when {
            existing == null -> preset?.displayName?.takeIf { it.isNotBlank() } ?: model.trim()
            sameModelId -> existing.displayName
            else -> preset?.displayName?.takeIf { it.isNotBlank() } ?: model.trim()
        }
        val extraModalities = baseModel.inputModalities
            .filterNot { it.equals(ModelModalities.TEXT, true) || it.equals(ModelModalities.IMAGE, true) }
            .distinct()
        val inputModalities = buildList {
            add(ModelModalities.TEXT)
            if (supportsVision) add(ModelModalities.IMAGE)
            addAll(extraModalities)
        }
        return baseModel.copy(
            modelKey = existing?.modelKey ?: preset?.modelKey?.takeIf { it.isNotBlank() } ?: fallbackKey,
            modelId = model.trim(),
            displayName = displayName,
            enabled = existing?.enabled ?: preset?.enabled ?: true,
            sortOrder = existing?.sortOrder ?: preset?.sortOrder ?: 0,
            contextWindow = existing?.contextWindow ?: preset?.contextWindow,
            contextWindowOverride = parsedContextWindow,
            maxOutputTokens = existing?.maxOutputTokens ?: preset?.maxOutputTokens,
            maxOutputTokensOverride = parsedMaxOutput,
            inputModalities = inputModalities,
            attachment = supportsVision,
            reasoningCapabilities = existing?.reasoningCapabilities ?: preset?.reasoningCapabilities,
            reasoningOverride = resolvedEffort.enablesReasoning,
            reasoningCapabilitiesOverride = existing?.reasoningCapabilitiesOverride ?: preset?.reasoningCapabilitiesOverride,
            apiProtocolOverride = if (allowsOverride) protocolOverride else null,
            baseUrlOverride = if (allowsOverride) baseUrlOverride else null,
            source = existing?.source ?: preset?.source ?: ModelSources.MANUAL,
            createdAt = existing?.createdAt ?: preset?.createdAt?.takeIf { it > 0 } ?: System.currentTimeMillis(),
            reasoning = existing?.reasoning ?: preset?.reasoning,
            toolCall = existing?.toolCall ?: preset?.toolCall,
            structuredOutput = existing?.structuredOutput ?: preset?.structuredOutput,
            supportsTemperature = existing?.supportsTemperature ?: preset?.supportsTemperature,
            ownedBy = existing?.ownedBy ?: preset?.ownedBy,
            reasoningField = existing?.reasoningField ?: preset?.reasoningField,
            customHeaders = existing?.customHeaders.orEmpty(),
            customBody = existing?.customBody.orEmpty(),
        ).let { if (existing == null && preset == null && fallbackCapabilities != null) it.copy(reasoningCapabilities = fallbackCapabilities) else it }
    }

    /**
     * 解析最终生效的思考强度。
     *
     * 关闭思考时请求 OFF；强制思考或已开启时使用当前选择，并经模型能力约束收敛到可接受取值。
     *
     * @return 最终生效的思考强度
     */
    private fun resolveReasoningEffort(): ReasoningEffort {
        val capabilities = reasoningCapabilities
        val requested = when {
            thinkingEnabled -> reasoningEffort.takeIf { it.enablesReasoning } ?: ReasoningEffort.DEFAULT
            capabilities?.mandatory == true -> ReasoningEffort.DEFAULT
            else -> ReasoningEffort.OFF
        }
        return capabilities?.normalize(requested) ?: requested
    }

    companion object {

        /** 模型未声明思考能力时提供的全部强度，按强度升序排列。 */
        private val DEFAULT_REASONING_EFFORTS: List<ReasoningEffort> = ReasoningEffort.entries.toList()

        /**
         * 由已保存配置构造草稿。
         *
         * @param config 已保存的供应商配置
         * @return 表单草稿
         */
        fun fromConfig(config: AiProviderConfig): ProviderConfigDraft {
            val profile = ProviderConnectionProfile.forAuthMode(config.authMode)
            val active = config.activeModel
            val customBody = if (config.customBody.isNotEmpty()) config.customBody else runCatching {
                (Json.parseToJsonElement(config.extraBodyJson) as? kotlinx.serialization.json.JsonObject)?.map { (k, v) ->
                    ProviderCustomBody(k, v)
                }.orEmpty()
            }.getOrDefault(emptyList())
            val capabilities = active?.effectiveReasoningCapabilities ?: config.reasoningCapabilities
            val rawEffort = config.toModelConfig("").effectiveReasoningEffort
            // 草稿强度经模型能力收敛，保证下拉选中项与保存结果一致。
            val effort = capabilities?.normalize(rawEffort) ?: rawEffort
            val effectiveThinking = active?.effectiveReasoning ?: config.thinkingEnabled
            return ProviderConfigDraft(
                configId = config.configId,
                providerId = config.providerId,
                providerName = config.providerName,
                providerType = config.effectiveProtocolFor(null).runtimeProviderType,
                providerSourceType = config.providerSourceType,
                protocol = config.effectiveProtocol,
                baseUrl = profile?.baseUrl ?: config.baseUrl,
                authMode = config.authMode,
                apiKey = config.apiKey,
                anthropicVersion = config.anthropicVersion,
                modelKey = active?.modelKey.orEmpty(),
                model = active?.modelId ?: config.model,
                contextWindow = if (active != null) {
                    active.contextWindowOverride?.toString().orEmpty()
                } else {
                    config.contextWindow?.toString().orEmpty()
                },
                maxOutputTokens = if (active != null) {
                    active.maxOutputTokensOverride?.toString().orEmpty()
                } else {
                    config.maxOutputTokens?.toString().orEmpty()
                },
                supportsVision = active?.supportsVision ?: config.supportsVision,
                thinkingEnabled = effectiveThinking,
                reasoningEffort = effort,
                reasoningCapabilities = capabilities,
                modelProtocolOverride = active?.apiProtocolOverride?.let(ApiProtocol::normalizeOverride)?.wireId.orEmpty(),
                modelBaseUrlOverride = active?.baseUrlOverride.orEmpty(),
                systemPrompt = config.systemPrompt,
                hostedWebSearchEnabled = config.hostedWebSearchEnabled,
                customHeaders = config.customHeaders,
                customBodyJson = ProviderCustomBodyCodec.formatJsonObject(customBody),
                vertexProject = config.vertexProject,
                vertexLocation = config.vertexLocation.ifBlank { "global" },
                enabled = config.enabled,
            )
        }

        /**
         * 由服务商目录项构造新建草稿。
         *
         * @param profile 选中的服务商
         * @return 表单草稿
         */
        fun fromProfile(profile: ProviderProfile): ProviderConfigDraft = ProviderConfigDraft(
            providerId = profile.id,
            providerName = profile.name,
            providerType = profile.providerType,
            providerSourceType = profile.providerSourceType,
            protocol = profile.protocol,
            baseUrl = profile.baseUrl,
            authMode = profile.authMode,
            anthropicVersion = ModelConfig.DEFAULT_ANTHROPIC_VERSION,
            model = profile.defaultModel,
            systemPrompt = profile.systemPrompt,
            vertexLocation = "global",
        )
    }
}

/**
 * 将自定义请求体校验错误映射为说明文本。
 *
 * @param error 校验错误
 * @return 面向用户的说明
 */
internal fun customBodyError(error: ProviderCustomBodyCodec.CustomBodyValidationError): String = when (error) {
    ProviderCustomBodyCodec.CustomBodyValidationError.TooLarge -> "自定义请求体超过 16 KB 上限"
    ProviderCustomBodyCodec.CustomBodyValidationError.InvalidJson -> "自定义请求体不是合法 JSON"
    ProviderCustomBodyCodec.CustomBodyValidationError.NotJsonObject -> "自定义请求体必须是 JSON 对象"
    ProviderCustomBodyCodec.CustomBodyValidationError.BlankKey -> "自定义请求体不能包含空白字段名"
    is ProviderCustomBodyCodec.CustomBodyValidationError.ProtectedKey -> "字段 ${error.key} 由运行时控制，不能自定义覆盖"
}

/**
 * 草稿转换结果。
 */
internal sealed interface ProviderConfigParseResult {
    /** 转换成功。 */
    data class Success(val config: AiProviderConfig) : ProviderConfigParseResult

    /** 转换失败。 */
    data class Failure(val issue: ProviderConfigIssue, val detail: String? = null) : ProviderConfigParseResult
}

/**
 * 草稿校验失败原因。
 */
internal enum class ProviderConfigIssue {
    /** 配置名称为空。 */
    NAME_MISSING,

    /** 接口地址为空。 */
    BASE_URL_MISSING,

    /** 接口地址不是 http(s) 地址。 */
    BASE_URL_INVALID,

    /** API Key 为空。 */
    API_KEY_MISSING,

    /** 自定义请求头不合法。 */
    CUSTOM_HEADERS_INVALID,

    /** 自定义请求体不合法。 */
    CUSTOM_BODY_INVALID,

    /** Vertex AI 项目、地域或端点不合法。 */
    VERTEX_INVALID,

    /** 模型标识为空。 */
    MODEL_MISSING,

    /** 上下文窗口不是正整数。 */
    CONTEXT_WINDOW_INVALID,

    /** 最大输出 Token 不是正整数。 */
    MAX_OUTPUT_TOKENS_INVALID,

    /** 模型级接口地址覆写不是合法地址。 */
    MODEL_BASE_URL_INVALID,
}

/**
 * 判断文本是否为合法 HTTP(S) 地址。
 *
 * @return 带主机部分时返回 true
 */
internal fun String.isHttpUrl(): Boolean {
    val text = trim()
    val scheme = when {
        text.startsWith("http://", ignoreCase = true) -> "http://"
        text.startsWith("https://", ignoreCase = true) -> "https://"
        else -> return false
    }
    return text.substring(scheme.length).substringBefore('/').isNotBlank()
}

/**
 * 判断协议类型是否需要区分 OpenAI 端点形态。
 *
 * @return OpenAI 兼容协议族返回 true
 */
internal fun String.requiresEndpointMode(): Boolean =
    this == ProviderTypes.OPENAI_COMPATIBLE || this == ProviderTypes.CUSTOM

/**
 * 解析可正整数字段。
 *
 * 空文本表示未设置，按合法处理并得到 null；非数字或非正数视为非法，通过失败结果返回。
 *
 * @return 成功时携带解析结果（可能为 null），文本非法时为失败
 */
private fun String.parseOptionalPositiveInt(): Result<Int?> = runCatching {
    val text = trim()
    if (text.isEmpty()) {
        null
    } else {
        text.toIntOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("非正整数")
    }
}
