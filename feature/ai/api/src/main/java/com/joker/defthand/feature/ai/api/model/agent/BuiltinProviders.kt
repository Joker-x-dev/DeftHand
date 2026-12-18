package com.joker.defthand.feature.ai.api.model.agent

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 内置服务商目录。
 *
 * 覆盖主流云端服务商与聚合网关，每项的地址、协议类型、认证方式与端点形态按服务商官方接入方式
 * 给出，设置页据此预填配置。来源类型与协议类型相互独立：同一服务商可因协议切换使用不同官方地址。
 */
object BuiltinProviders {

    /** DeftHand 内置连接的默认系统提示。 */
    const val DEFAULT_SYSTEM_PROMPT =
        "你是 DeftHand，运行在 Android 设备上的 AI 助手。你可以回答问题、与用户交流，" +
            "也可以通过当前可用的工具了解设备情况并执行操作。" +
            "回答使用用户的语言，简洁、直接、自然。"

    /** 内置服务商留空系统提示时完全使用 Agent 内置提示词。 */
    const val BUILTIN_DEFAULT_SYSTEM_PROMPT = ""

    /** OpenAI 的服务商标识。 */
    const val OPENAI_ID = "builtin-openai"
    /** Anthropic 的服务商标识。 */
    const val ANTHROPIC_ID = "builtin-anthropic"
    /** Gemini 的服务商标识。 */
    const val GEMINI_ID = "builtin-gemini"
    /** xAI 的服务商标识。 */
    const val XAI_ID = "builtin-xai"
    /** DeepSeek 的服务商标识。 */
    const val DEEPSEEK_ID = "builtin-deepseek"
    /** 阿里百炼的服务商标识。 */
    const val BAILIAN_ID = "builtin-dashscope"
    /** 火山方舟的服务商标识。 */
    const val VOLCENGINE_ID = "builtin-volcengine"
    /** 智谱 AI 的服务商标识。 */
    const val ZHIPU_ID = "builtin-zhipu"
    /** 腾讯混元的服务商标识。 */
    const val HUNYUAN_ID = "builtin-hunyuan"
    /** Kimi 的服务商标识。 */
    const val KIMI_ID = "builtin-kimi"
    /** MiniMax 的服务商标识。 */
    const val MINIMAX_ID = "builtin-minimax"
    /** MiMo 的服务商标识。 */
    const val MIMO_ID = "builtin-mimo"
    /** StepFun 的服务商标识。 */
    const val STEPFUN_ID = "builtin-stepfun"
    /** OpenRouter 的服务商标识。 */
    const val OPENROUTER_ID = "builtin-openrouter"
    /** 硅基流动的服务商标识。 */
    const val SILICONFLOW_ID = "builtin-siliconflow"
    /** MiniMax 的默认 Base URL。 */
    const val MINIMAX_OPENAI_BASE_URL = "https://api.minimaxi.com/v1"
    /** MiniMax 的 Anthropic 兼容 Base URL。 */
    const val MINIMAX_ANTHROPIC_BASE_URL = "https://api.minimaxi.com/anthropic"
    /** Gemini Interactions 与 GenerateContent 共用的 AI Studio Base URL。 */
    const val GEMINI_STUDIO_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    /** Vertex AI 默认 Base URL。 */
    const val VERTEX_DEFAULT_BASE_URL = "https://aiplatform.googleapis.com/v1beta1"

    /** 内置服务商目录，按展示顺序排列。 */
    val PROVIDERS: List<BuiltinProvider> = listOf(
        BuiltinProvider(OPENAI_ID, "OpenAI", "https://api.openai.com/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.OPENAI, AgentEndpointKind.RESPONSES, sortOrder = 0, accountAuthMode = ProviderAuthModes.OPENAI_CHATGPT),
        BuiltinProvider(ANTHROPIC_ID, "Anthropic", "https://api.anthropic.com", ProviderTypes.ANTHROPIC, ProviderSourceTypes.ANTHROPIC, AgentEndpointKind.ANTHROPIC_MESSAGES, sortOrder = 1),
        BuiltinProvider(GEMINI_ID, "Gemini", GEMINI_STUDIO_BASE_URL, ProviderTypes.GEMINI, ProviderSourceTypes.GEMINI, AgentEndpointKind.GEMINI_INTERACTIONS, sortOrder = 2),
        BuiltinProvider(XAI_ID, "xAI", "https://api.x.ai/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.XAI, AgentEndpointKind.RESPONSES, sortOrder = 3, accountAuthMode = ProviderAuthModes.XAI_GROK),
        BuiltinProvider(DEEPSEEK_ID, "DeepSeek", "https://api.deepseek.com/anthropic", ProviderTypes.ANTHROPIC, ProviderSourceTypes.DEEPSEEK, AgentEndpointKind.ANTHROPIC_MESSAGES, sortOrder = 4),
        BuiltinProvider(BAILIAN_ID, "阿里百炼", "https://dashscope.aliyuncs.com/compatible-mode/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.BAILIAN, AgentEndpointKind.CHAT_COMPLETIONS, sortOrder = 5),
        BuiltinProvider(VOLCENGINE_ID, "火山方舟", "https://ark.cn-beijing.volces.com/api/v3", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.VOLCENGINE, AgentEndpointKind.RESPONSES, sortOrder = 6),
        BuiltinProvider(ZHIPU_ID, "智谱 AI", "https://open.bigmodel.cn/api/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.ZHIPU, AgentEndpointKind.RESPONSES, sortOrder = 7),
        BuiltinProvider(HUNYUAN_ID, "腾讯混元", "https://tokenhub.tencentmaas.com/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.HUNYUAN, AgentEndpointKind.RESPONSES, sortOrder = 8),
        BuiltinProvider(KIMI_ID, "Kimi", "https://api.moonshot.cn/anthropic", ProviderTypes.ANTHROPIC, ProviderSourceTypes.MOONSHOT, AgentEndpointKind.ANTHROPIC_MESSAGES, sortOrder = 9),
        BuiltinProvider(MINIMAX_ID, "MiniMax", MINIMAX_ANTHROPIC_BASE_URL, ProviderTypes.ANTHROPIC, ProviderSourceTypes.MINIMAX, AgentEndpointKind.ANTHROPIC_MESSAGES, sortOrder = 10),
        BuiltinProvider(MIMO_ID, "MiMo", "https://api.xiaomimimo.com/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.MIMO, AgentEndpointKind.CHAT_COMPLETIONS, sortOrder = 11),
        BuiltinProvider(STEPFUN_ID, "StepFun", "https://api.stepfun.com/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.STEPFUN, AgentEndpointKind.CHAT_COMPLETIONS, sortOrder = 12),
        BuiltinProvider(OPENROUTER_ID, "OpenRouter", "https://openrouter.ai/api/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.OPENROUTER, AgentEndpointKind.CHAT_COMPLETIONS, sortOrder = 13),
        BuiltinProvider(SILICONFLOW_ID, "硅基流动", "https://api.siliconflow.cn/v1", ProviderTypes.OPENAI_COMPATIBLE, ProviderSourceTypes.SILICONFLOW, AgentEndpointKind.CHAT_COMPLETIONS, sortOrder = 14),
    )

    /** 每个内置服务商在各协议下的官方按量地址。 */
    private val PROTOCOL_BASE_URLS: Map<String, Map<ApiProtocol, String>> = mapOf(
        GEMINI_ID to mapOf(
            ApiProtocol.GEMINI_INTERACTIONS to GEMINI_STUDIO_BASE_URL,
            ApiProtocol.GEMINI_GENERATE_CONTENT to GEMINI_STUDIO_BASE_URL,
            ApiProtocol.GEMINI_VERTEX_AI to VERTEX_DEFAULT_BASE_URL,
        ),
        DEEPSEEK_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://api.deepseek.com/anthropic",
            ApiProtocol.OPENAI_RESPONSES to "https://api.deepseek.com",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://api.deepseek.com",
        ),
        BAILIAN_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://dashscope.aliyuncs.com/apps/anthropic",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://dashscope.aliyuncs.com/compatible-mode/v1",
        ),
        ZHIPU_ID to mapOf(
            ApiProtocol.OPENAI_RESPONSES to "https://open.bigmodel.cn/api/v1",
            ApiProtocol.ANTHROPIC_MESSAGES to "https://open.bigmodel.cn/api/anthropic",
        ),
        KIMI_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://api.moonshot.cn/anthropic",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://api.moonshot.cn/v1",
        ),
        MINIMAX_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to MINIMAX_ANTHROPIC_BASE_URL,
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to MINIMAX_OPENAI_BASE_URL,
        ),
        MIMO_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://api.xiaomimimo.com/anthropic",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://api.xiaomimimo.com/v1",
        ),
        STEPFUN_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://api.stepfun.com",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://api.stepfun.com/v1",
        ),
        OPENROUTER_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://openrouter.ai/api",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://openrouter.ai/api/v1",
            ApiProtocol.OPENAI_RESPONSES to "https://openrouter.ai/api/v1",
        ),
        SILICONFLOW_ID to mapOf(
            ApiProtocol.ANTHROPIC_MESSAGES to "https://api.siliconflow.cn",
            ApiProtocol.OPENAI_CHAT_COMPLETIONS to "https://api.siliconflow.cn/v1",
        ),
    )

    /**
     * 按标识查找内置服务商。
     *
     * @param id 服务商标识
     * @return 目录项，未收录时为 null
     */
    fun providerById(id: String): BuiltinProvider? = PROVIDERS.firstOrNull { it.id == id }

    /**
     * 按来源类型查找内置服务商。
     *
     * @param sourceType 来源类型
     * @return 目录项，未收录时为 null
     */
    fun providerBySourceType(sourceType: String): BuiltinProvider? =
        PROVIDERS.firstOrNull { it.providerSourceType == sourceType }

    /**
     * 切换协议时把已知官方默认地址替换为目标协议的官方按量地址。
     *
     * 用户填写的自建中转、国际站域名、专属空间或套餐地址保持不变；未知协议组合保持原地址。
     *
     * @param providerId 内置服务商标识，null 表示按 Gemini 协议族推断
     * @param currentBaseUrl 当前 Base URL
     * @param targetProtocol 目标协议
     * @return 目标 Base URL
     */
    fun switchBaseUrlForProtocol(providerId: String?, currentBaseUrl: String, targetProtocol: ApiProtocol): String {
        val trimmed = currentBaseUrl.trim().trimEnd('/')
        val urls = providerId?.let(PROTOCOL_BASE_URLS::get) ?: if (targetProtocol.isGemini) {
            PROTOCOL_BASE_URLS.getValue(GEMINI_ID)
        } else {
            return currentBaseUrl
        }
        val target = urls[targetProtocol] ?: return currentBaseUrl
        val matchesKnownDefault = urls.values.any { it.trimEnd('/').equals(trimmed, ignoreCase = true) }
        return if (matchesKnownDefault) target else currentBaseUrl
    }

    /**
     * 部分内置厂商的 Anthropic 兼容路径不实现 /v1/models，返回同主机的 OpenAI 兼容根地址用于目录回退。
     *
     * @param provider 连接配置
     * @return 可用于目录查询的地址；非内置、地址不匹配或无回退地址时为 null
     */
    fun openAiModelsFallbackBaseUrl(provider: AiProviderConfig): String? {
        if (!provider.isBuiltIn) return null
        val urls = PROTOCOL_BASE_URLS[provider.providerId] ?: return null
        val officialAnthropic = urls[ApiProtocol.ANTHROPIC_MESSAGES]?.trimEnd('/') ?: return null
        val configured = provider.baseUrl.trim().trimEnd('/')
        if (!configured.equals(officialAnthropic, ignoreCase = true)) return null
        val fallback = urls[ApiProtocol.OPENAI_CHAT_COMPLETIONS]
            ?: urls[ApiProtocol.OPENAI_RESPONSES]
            ?: return null
        val configuredHost = configured.toHttpUrlOrNull()?.host ?: return null
        val fallbackHost = fallback.toHttpUrlOrNull()?.host ?: return null
        return fallback.takeIf { configuredHost.equals(fallbackHost, ignoreCase = true) }
    }

    /**
     * 官方目录来源标识。
     *
     * @param providerId 内置服务商标识
     * @return 官方目录标识，非内置时为 null
     */
    fun catalogSourceFor(providerId: String): String? =
        providerById(providerId)?.takeIf { it.isBuiltIn }?.providerSourceType

    /**
     * 解析空集合时的内置默认配置。
     *
     * @return 默认供应商配置
     */
    fun defaultConfig(): AiProviderConfig =
        PROVIDERS.firstOrNull()?.toProviderConfig() ?: AiProviderConfig()
}