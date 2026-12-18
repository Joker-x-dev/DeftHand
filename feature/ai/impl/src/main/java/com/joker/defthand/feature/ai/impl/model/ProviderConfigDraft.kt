package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderConnectionProfile
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec
import com.joker.defthand.feature.ai.api.model.agent.ProviderHeaderRules
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderUrls
import kotlinx.serialization.json.Json

/**
 * 供应商连接表单草稿。
 *
 * 只承载连接级输入：名称、线协议与端点、认证方式、API Key、Vertex AI 项目与地域、Anthropic
 * 协议版本、托管联网搜索、自定义请求头与请求体、系统提示和启用状态。模型列表与模型参数由模型
 * 页面独立编辑；未在表单展示的运行设置沿用 [AiProviderConfig] 的已保存取值。
 *
 * @property configId 正在编辑的配置标识，空字符串表示新增
 * @property providerId 服务商标识
 * @property providerType 协议族
 * @property providerSourceType 来源类型
 * @property protocol 当前线协议
 * @property authMode 认证方式
 * @property vertexProject Vertex AI 项目标识
 * @property vertexLocation Vertex AI 地域
 * @property customBodyJson 自定义请求体 JSON 文本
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

    /** 当前连接可选线协议。 */
    val allowedProtocols: List<ApiProtocol>
        get() {
            val builtin = BuiltinProviders.providerById(providerId) ?: return ApiProtocol.entries
            if (isNew || !builtin.isBuiltIn) return ApiProtocol.entries
            return builtin.allowedProtocols(isNew = false)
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
     * 不支持托管搜索的协议关闭搜索开关。
     *
     * @param next 目标协议
     * @param providerId 内置服务商标识，非内置传 null
     * @return 收敛后的草稿
     */
    fun withProtocol(next: ApiProtocol, providerId: String? = this.providerId.takeIf { id -> BuiltinProviders.providerById(id)?.isBuiltIn == true }): ProviderConfigDraft = copy(
        protocol = next,
        providerType = next.runtimeProviderType,
        baseUrl = BuiltinProviders.switchBaseUrlForProtocol(providerId, baseUrl, next),
        hostedWebSearchEnabled = hostedWebSearchEnabled && next.supportsHostedWebSearch,
        vertexLocation = vertexLocation.ifBlank { "global" },
    )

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
            )
        }
        if (originalDraft.authMode == ProviderAuthModes.API_KEY) return copy(authMode = mode, baseUrl = originalDraft.baseUrl, protocol = originalDraft.protocol)
        val fallback = BuiltinProviders.providerById(
            if (this.authMode == ProviderAuthModes.XAI_GROK) BuiltinProviders.XAI_ID else BuiltinProviders.OPENAI_ID,
        ) ?: return copy(authMode = mode)
        return copy(
            authMode = mode,
            baseUrl = fallback.baseUrl,
            protocol = fallback.toProviderConfig().effectiveProtocol,
        )
    }

    /**
     * 校验并转换为可持久化连接配置。
     *
     * @param base 已保存配置，用于保留未在表单出现的字段
     * @return 转换成功的新配置或首个校验失败原因
     */
    fun toConfig(base: AiProviderConfig): ProviderConfigParseResult {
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
        val resolvedSource = when {
            profile != null -> profile.sourceType
            base.isBuiltIn -> base.providerSourceType
            else -> ProviderSourceTypes.CUSTOM
        }
        val sameProvider = base.providerId == providerId
        val normalizedHeaders = resolvedHeaders.map { it.copy(name = it.name.trim(), value = it.value.trim()) }
        val updated = base.copy(
            configId = configId,
            providerId = providerId,
            providerName = trimmedName,
            providerType = effectiveProtocol.runtimeProviderType,
            providerSourceType = resolvedSource,
            baseUrl = if (effectiveProtocol.isGemini) trimmedUrl else trimmedUrl,
            authMode = authMode,
            apiKey = trimmedKey,
            model = if (sameProvider) base.model else "",
            modelDisplayName = if (sameProvider) base.modelDisplayName else "",
            contextWindow = if (sameProvider) base.contextWindow else null,
            supportsVision = if (sameProvider) base.supportsVision else true,
            hostedWebSearchEnabled = hostedWebSearchEnabled && effectiveProtocol.supportsHostedWebSearch,
            openAiEndpointMode = if (effectiveProtocol.isOpenAi) effectiveProtocol.openAiEndpointMode else OpenAiEndpointMode.CHAT_COMPLETIONS,
            geminiEndpointMode = if (effectiveProtocol.isGemini) effectiveProtocol.geminiEndpointMode else GeminiEndpointMode.AI_STUDIO,
            vertexProject = if (protocol.isVertexAi && profile == null) vertexProject.trim() else "",
            vertexLocation = if (protocol.isVertexAi && profile == null) vertexLocation.trim().ifBlank { "global" } else base.vertexLocation,
            anthropicVersion = anthropicVersion.trim().ifBlank { ModelConfig.DEFAULT_ANTHROPIC_VERSION },
            systemPrompt = systemPrompt.trim(),
            customHeaders = normalizedHeaders,
            customBody = entries,
            extraBodyJson = "",
            enabled = enabled,
            models = if (sameProvider) base.models else emptyList(),
            selectedModelKey = if (sameProvider) base.selectedModelKey else "",
            supportsSearchSuggestions = if (sameProvider) base.supportsSearchSuggestions else false,
        )
        return ProviderConfigParseResult.Success(updated)
    }

    companion object {

        /**
         * 由已保存配置构造草稿。
         *
         * @param config 已保存的供应商连接配置
         * @return 表单草稿
         */
        fun fromConfig(config: AiProviderConfig): ProviderConfigDraft {
            val profile = ProviderConnectionProfile.forAuthMode(config.authMode)
            val customBody = if (config.customBody.isNotEmpty()) config.customBody else runCatching {
                (Json.parseToJsonElement(config.extraBodyJson) as? kotlinx.serialization.json.JsonObject)?.map { (k, v) ->
                    ProviderCustomBody(k, v)
                }.orEmpty()
            }.getOrDefault(emptyList())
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
