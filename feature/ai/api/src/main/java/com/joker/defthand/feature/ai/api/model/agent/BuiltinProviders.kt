package com.joker.defthand.feature.ai.api.model.agent


/**
 * 内置服务商目录。
 *
 * 覆盖主流云端服务商与聚合网关，每项的地址、协议类型与端点形态均按服务商官方接入方式给出，
 * 设置页据此预填配置，避免用户手工录入易错的接口地址。
 *
 * OpenAI 官方接入使用 Responses 端点，其余 OpenAI 兼容服务商与自定义服务商使用
 * Chat Completions 端点；Anthropic 与 Gemini 各自使用对应协议实现。
 *
 * @author Joker.X
 */
object BuiltinProviders {

    /** 默认系统提示。 */
    const val DEFAULT_SYSTEM_PROMPT =
        "你是 DeftHand，运行在 Android 设备上的 AI 助手。你可以回答问题、与用户交流，" +
            "也可以通过当前可用的工具了解设备情况并执行操作。" +
            "回答使用用户的语言，简洁、直接、自然。"

    /** OpenAI 的服务商标识。 */
    const val OPENAI_ID = "builtin-openai"

    /** Anthropic 的服务商标识。 */
    const val ANTHROPIC_ID = "builtin-anthropic"

    /** 阿里百炼的服务商标识。 */
    const val BAILIAN_ID = "builtin-dashscope"

    /** DeepSeek 的服务商标识。 */
    const val DEEPSEEK_ID = "builtin-deepseek"

    /** Kimi 的服务商标识。 */
    const val KIMI_ID = "builtin-kimi"

    /** MiMo 的服务商标识。 */
    const val MIMO_ID = "builtin-mimo"

    /** MiniMax 的服务商标识。 */
    const val MINIMAX_ID = "builtin-minimax"

    /** 阶跃星辰的服务商标识。 */
    const val STEPFUN_ID = "builtin-stepfun"

    /** 硅基流动的服务商标识。 */
    const val SILICONFLOW_ID = "builtin-siliconflow"

    /** OpenRouter 的服务商标识。 */
    const val OPENROUTER_ID = "builtin-openrouter"

    /** xAI 的服务商标识。 */
    const val XAI_ID = "builtin-xai"

    /** Gemini 的服务商标识。 */
    const val GEMINI_ID = "builtin-gemini"

    /** 内置服务商目录，按展示顺序排列。 */
    val PROVIDERS: List<BuiltinProvider> = listOf(
        BuiltinProvider(
            id = OPENAI_ID,
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.OPENAI,
            endpointKind = AgentEndpointKind.RESPONSES,
            sortOrder = 0,
        ),
        BuiltinProvider(
            id = ANTHROPIC_ID,
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com",
            providerType = ProviderTypes.ANTHROPIC,
            providerSourceType = ProviderSourceTypes.ANTHROPIC,
            endpointKind = AgentEndpointKind.ANTHROPIC_MESSAGES,
            sortOrder = 1,
        ),
        BuiltinProvider(
            id = BAILIAN_ID,
            name = "阿里百炼",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.BAILIAN,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 2,
        ),
        BuiltinProvider(
            id = DEEPSEEK_ID,
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.DEEPSEEK,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 3,
        ),
        BuiltinProvider(
            id = KIMI_ID,
            name = "Kimi",
            baseUrl = "https://api.moonshot.cn/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.MOONSHOT,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 4,
        ),
        BuiltinProvider(
            id = MIMO_ID,
            name = "MiMo",
            baseUrl = "https://api.xiaomimimo.com/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.MIMO,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 5,
        ),
        BuiltinProvider(
            id = MINIMAX_ID,
            name = "MiniMax",
            baseUrl = "https://api.minimaxi.com/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.MINIMAX,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 6,
        ),
        BuiltinProvider(
            id = STEPFUN_ID,
            name = "StepFun",
            baseUrl = "https://api.stepfun.com/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.STEPFUN,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 7,
        ),
        BuiltinProvider(
            id = SILICONFLOW_ID,
            name = "硅基流动",
            baseUrl = "https://api.siliconflow.cn/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.SILICONFLOW,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 8,
        ),
        BuiltinProvider(
            id = OPENROUTER_ID,
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.OPENROUTER,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 9,
        ),
        BuiltinProvider(
            id = XAI_ID,
            name = "xAI",
            baseUrl = "https://api.x.ai/v1",
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.XAI,
            endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
            sortOrder = 10,
        ),
        BuiltinProvider(
            id = GEMINI_ID,
            name = "Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            providerType = ProviderTypes.GEMINI,
            providerSourceType = ProviderSourceTypes.GEMINI,
            endpointKind = AgentEndpointKind.GEMINI_INTERACTIONS,
            sortOrder = 11,
        ),
    )

    /**
     * 按标识查找内置服务商。
     *
     * @param id 服务商标识
     * @return 目录项，未收录时为 null
     * @author Joker.X
     */
    fun providerById(id: String): BuiltinProvider? = PROVIDERS.firstOrNull { it.id == id }

    /**
     * 按来源类型查找内置服务商。
     *
     * @param sourceType 来源类型
     * @return 目录项，未收录时为 null
     * @author Joker.X
     */
    fun providerBySourceType(sourceType: String): BuiltinProvider? =
        PROVIDERS.firstOrNull { it.providerSourceType == sourceType }
}
