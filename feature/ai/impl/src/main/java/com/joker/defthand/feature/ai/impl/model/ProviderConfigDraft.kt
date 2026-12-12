package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 供应商配置表单草稿。
 *
 * 表单页的全部输入值集中在此：名称、接口格式、接口地址、API Key、Anthropic 协议版本、联网搜索、
 * 自定义请求头、模型名、上下文窗口、思考开关与强度、系统提示与启用开关。草稿与持久化模型
 * [AiProviderConfig] 分离，使未保存的中间输入不进入内存配置，校验与转换集中在 [toConfig]。
 *
 * 工具分组、自动压缩、自定义请求体与最大输出属于独立设置入口，不在供应商表单中暴露；这些字段由
 * [toConfig] 沿用 [AiProviderConfig] 中的已保存取值，新建配置保持字段默认值。
 *
 * @property configId 正在编辑的配置标识，空字符串表示新增
 * @property providerId 服务商标识
 * @property providerName 配置名称，可由用户重命名
 * @property providerType 协议类型，取值见 [ProviderTypes]
 * @property providerSourceType 来源类型
 * @property baseUrl 接口基础地址
 * @property authMode 认证方式，取值见 [ProviderAuthModes]；表单不提供切换入口，保存时沿用原值
 * @property apiKey API Key，账号订阅认证模式下为空
 * @property model 模型标识
 * @property contextWindow 上下文窗口文本，空字符串表示使用模型默认值
 * @property supportsVision 是否支持图片输入，默认开启；关闭后只发送文本
 * @property openAiEndpointMode OpenAI 兼容协议的端点形态
 * @property anthropicVersion Anthropic 协议版本
 * @property thinkingEnabled 是否启用思考输出
 * @property reasoningEffort 思考强度
 * @property reasoningCapabilities 模型思考能力约束，为空表示服务商未声明
 * @property systemPrompt 服务商级系统提示，空字符串表示使用 Agent 层默认提示
 * @property hostedWebSearchEnabled 是否启用服务商托管的联网搜索
 * @property customHeaders 自定义请求头列表
 * @property enabled 是否启用该配置
 * @author Joker.X
 */
internal data class ProviderConfigDraft(
    val configId: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val providerType: String = ProviderTypes.OPENAI_COMPATIBLE,
    val providerSourceType: String = "",
    val baseUrl: String = "",
    val authMode: String = ProviderAuthModes.API_KEY,
    val apiKey: String = "",
    val model: String = "",
    val contextWindow: String = "",
    val supportsVision: Boolean = true,
    val openAiEndpointMode: String = OpenAiEndpointMode.CHAT_COMPLETIONS,
    val anthropicVersion: String = ModelConfig.DEFAULT_ANTHROPIC_VERSION,
    val thinkingEnabled: Boolean = false,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.OFF,
    val reasoningCapabilities: ModelReasoningCapabilities? = null,
    val systemPrompt: String = "",
    val hostedWebSearchEnabled: Boolean = false,
    val customHeaders: List<ProviderCustomHeader> = emptyList(),
    val enabled: Boolean = true,
) {

    /** 可选的思考强度：模型声明能力时按其约束，未声明时提供全部强度。 */
    val selectableReasoningEfforts: List<ReasoningEffort>
        get() = reasoningCapabilities?.selectableEfforts ?: DEFAULT_REASONING_EFFORTS

    /** 是否展示端点形态：仅 OpenAI 兼容协议族需要区分 Chat Completions 与 Responses。 */
    val supportsEndpointMode: Boolean
        get() = providerType.requiresEndpointMode()

    /** 是否展示 Anthropic 协议版本：仅 Claude 格式使用该请求头。 */
    val supportsAnthropicVersion: Boolean
        get() = providerType == ProviderTypes.ANTHROPIC

    /** 是否展示联网搜索开关：Gemini 与 OpenAI Responses 支持服务端搜索，Anthropic 不提供该能力。 */
    val supportsHostedWebSearch: Boolean
        get() = providerType == ProviderTypes.GEMINI ||
            (providerType.requiresEndpointMode() && openAiEndpointMode == OpenAiEndpointMode.RESPONSES)

    /** 认证方式是否为账号订阅，账号订阅不需要 API Key。 */
    val apiKeyRequired: Boolean
        get() = !ProviderAuthModes.isOAuth(authMode)

    /** 思考开关是否被模型强制锁定。 */
    val thinkingLocked: Boolean
        get() = reasoningCapabilities?.mandatory == true

    /** 是否支持连接测试：只有 OpenAI 兼容协议族提供可探测的模型列表端点。 */
    val supportsConnectionTest: Boolean
        get() = providerType == ProviderTypes.OPENAI_COMPATIBLE || providerType == ProviderTypes.CUSTOM

    /**
     * 校验并转换为可持久化的供应商配置。
     *
     * 只覆盖表单可编辑字段；表单不提供的设置（工具分组、自动压缩、自定义请求体、最大输出）与运行期
     * 不需要编辑的字段（模型目录能力、端侧模型偏好等）沿用 [base]。切换服务商后旧模型的能力声明与
     * 模型显示名不再适用，按服务商标识是否一致决定是否保留。
     *
     * @param base 当前已持久化的配置，提供未编辑字段
     * @return 转换成功的新配置，或首个校验失败原因
     * @author Joker.X
     */
    fun toConfig(base: AiProviderConfig): ProviderConfigParseResult {
        val trimmedName = providerName.trim()
        if (trimmedName.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.NAME_MISSING)
        val trimmedBaseUrl = baseUrl.trim()
        if (trimmedBaseUrl.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.BASE_URL_MISSING)
        if (!trimmedBaseUrl.isHttpUrl()) {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.BASE_URL_INVALID)
        }
        val trimmedModel = model.trim()
        if (trimmedModel.isEmpty()) return ProviderConfigParseResult.Failure(ProviderConfigIssue.MODEL_MISSING)
        val oauth = ProviderAuthModes.isOAuth(authMode)
        val trimmedApiKey = apiKey.trim()
        if (!oauth && trimmedApiKey.isEmpty()) {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.API_KEY_MISSING)
        }
        val resolvedContextWindow = contextWindow.parseOptionalPositiveInt().getOrElse {
            return ProviderConfigParseResult.Failure(ProviderConfigIssue.CONTEXT_WINDOW_INVALID)
        }
        val headers = resolveCustomHeaders()
            ?: return ProviderConfigParseResult.Failure(ProviderConfigIssue.CUSTOM_HEADERS_INVALID)
        // 同一服务商内保留模型显示名与搜索能力；切换服务商后这些值属于旧模型。
        val sameProvider = base.providerId == providerId
        // 思考开关与强度在保存时按模型能力收敛为同一个取值，避免两者互相矛盾。
        val effort = resolveReasoningEffort()
        return ProviderConfigParseResult.Success(
            base.copy(
                configId = configId,
                providerId = providerId,
                providerName = trimmedName,
                providerType = providerType,
                providerSourceType = resolveSourceType(),
                baseUrl = trimmedBaseUrl.trimEnd('/'),
                authMode = authMode,
                apiKey = if (oauth) "" else trimmedApiKey,
                model = trimmedModel,
                modelDisplayName = if (sameProvider) base.modelDisplayName else "",
                contextWindow = resolvedContextWindow,
                supportsVision = supportsVision,
                openAiEndpointMode = openAiEndpointMode,
                anthropicVersion = anthropicVersion.trim().ifBlank {
                    ModelConfig.DEFAULT_ANTHROPIC_VERSION
                },
                thinkingEnabled = effort.enablesReasoning,
                reasoningEffort = effort,
                reasoningCapabilities = reasoningCapabilities,
                systemPrompt = systemPrompt.trim(),
                hostedWebSearchEnabled = if (supportsHostedWebSearch) hostedWebSearchEnabled else false,
                // 搜索建议能力属于模型目录信息，切换服务商后只保留同一服务商的取值。
                supportsSearchSuggestions = if (sameProvider) base.supportsSearchSuggestions else false,
                customHeaders = headers,
                enabled = enabled,
            )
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
     * @author Joker.X
     */
    fun withThinkingDefault(enabled: Boolean): ProviderConfigDraft {
        val resolved = enabled || thinkingLocked
        return copy(
            thinkingEnabled = resolved,
            reasoningEffort = if (resolved) ReasoningEffort.DEFAULT else ReasoningEffort.OFF,
        )
    }

    /**
     * 校验并转换自定义请求头。
     *
     * 名称与值都为空的行视为未填写的占位行，转换时丢弃；名称为空但值非空的行属于格式错误。
     *
     * @return 请求头列表；名称非法时返回 null
     * @author Joker.X
     */
    private fun resolveCustomHeaders(): List<ProviderCustomHeader>? {
        val resolved = mutableListOf<ProviderCustomHeader>()
        for (header in customHeaders) {
            val name = header.name.trim()
            val value = header.value.trim()
            if (name.isEmpty() && value.isEmpty()) continue
            if (name.isEmpty()) return null
            resolved += ProviderCustomHeader(name = name, value = value)
        }
        return resolved
    }

    /**
     * 收敛来源类型。
     *
     * Anthropic 与 Gemini 协议各自只有单一来源，切换接口格式后品牌级来源不再适用；OpenAI 兼容
     * 格式保留原品牌来源，用于同义请求字段的差异处理。
     *
     * @return 与接口格式一致的来源类型
     * @author Joker.X
     */
    private fun resolveSourceType(): String = when (providerType) {
        ProviderTypes.ANTHROPIC -> ProviderSourceTypes.ANTHROPIC
        ProviderTypes.GEMINI -> ProviderSourceTypes.GEMINI
        else -> providerSourceType
    }

    /**
     * 解析最终生效的思考强度。
     *
     * 关闭思考时请求 OFF；强制思考或已开启时使用当前选择，并经模型能力约束收敛到可接受取值。
     *
     * @return 最终生效的思考强度
     * @author Joker.X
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
         * @author Joker.X
         */
        fun fromConfig(config: AiProviderConfig): ProviderConfigDraft {
            val effort = config.effectiveReasoningEffort
            return ProviderConfigDraft(
                configId = config.configId,
                providerId = config.providerId,
                providerName = config.providerName,
                providerType = config.providerType,
                providerSourceType = config.providerSourceType,
                baseUrl = config.baseUrl,
                authMode = config.authMode,
                apiKey = config.apiKey,
                model = config.model,
                contextWindow = config.contextWindow?.toString().orEmpty(),
                supportsVision = config.supportsVision,
                openAiEndpointMode = config.openAiEndpointMode,
                anthropicVersion = config.anthropicVersion,
                thinkingEnabled = effort.enablesReasoning,
                reasoningEffort = effort,
                reasoningCapabilities = config.reasoningCapabilities,
                systemPrompt = config.systemPrompt,
                hostedWebSearchEnabled = config.hostedWebSearchEnabled,
                customHeaders = config.customHeaders,
                enabled = config.enabled,
            )
        }

        /**
         * 由服务商目录项构造新建草稿。
         *
         * 接口地址、协议类型、认证方式、端点形态与默认系统提示取自目录；模型名只在目录提供默认值时
         * 预填，否则留空由用户填写；API Key 与思考能力属于具体账号与模型，从空值开始。
         *
         * @param profile 选中的服务商
         * @return 表单草稿
         * @author Joker.X
         */
        fun fromProfile(profile: ProviderProfile): ProviderConfigDraft = ProviderConfigDraft(
            providerId = profile.id,
            providerName = profile.name,
            providerType = profile.providerType,
            providerSourceType = profile.providerSourceType,
            baseUrl = profile.baseUrl,
            authMode = profile.authMode,
            openAiEndpointMode = profile.openAiEndpointMode,
            model = profile.defaultModel,
            systemPrompt = profile.systemPrompt,
        )
    }
}

/**
 * 供应商配置草稿的转换结果。
 *
 * @author Joker.X
 */
internal sealed interface ProviderConfigParseResult {

    /**
     * 转换成功。
     *
     * @property config 待保存的供应商配置
     */
    data class Success(val config: AiProviderConfig) : ProviderConfigParseResult

    /**
     * 转换失败。
     *
     * @property issue 首个校验失败原因
     */
    data class Failure(val issue: ProviderConfigIssue) : ProviderConfigParseResult
}

/**
 * 供应商配置校验失败原因。
 *
 * @author Joker.X
 */
internal enum class ProviderConfigIssue {

    /** 配置名称为空。 */
    NAME_MISSING,

    /** 接口地址为空。 */
    BASE_URL_MISSING,

    /** 接口地址不是 http(s) 地址。 */
    BASE_URL_INVALID,

    /** 模型名为空。 */
    MODEL_MISSING,

    /** API Key 为空且认证方式不是账号订阅。 */
    API_KEY_MISSING,

    /** 上下文窗口不是正整数。 */
    CONTEXT_WINDOW_INVALID,

    /** 自定义请求头名称为空。 */
    CUSTOM_HEADERS_INVALID,
}

/**
 * 解析可正整数字段。
 *
 * 空文本表示未设置，按合法处理并得到 null；非数字或非正数视为非法，通过失败结果返回。
 *
 * @return 成功时携带解析结果（可能为 null），文本非法时为失败
 * @author Joker.X
 */
private fun String.parseOptionalPositiveInt(): Result<Int?> = runCatching {
    val text = trim()
    if (text.isEmpty()) {
        null
    } else {
        text.toIntOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("非正整数")
    }
}

/**
 * 判断文本是否为 http(s) 地址。
 *
 * 只校验协议前缀与主机部分，避免完整 URL 解析对本地地址产生额外限制。
 *
 * @return 以 http:// 或 https:// 开头且包含主机时为 true
 * @author Joker.X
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
 * @param providerType 协议类型
 * @return OpenAI 兼容协议族返回 true
 * @author Joker.X
 */
internal fun String.requiresEndpointMode(): Boolean =
    this == ProviderTypes.OPENAI_COMPATIBLE || this == ProviderTypes.CUSTOM
