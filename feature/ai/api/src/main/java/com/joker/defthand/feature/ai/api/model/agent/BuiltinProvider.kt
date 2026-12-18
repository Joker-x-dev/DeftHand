package com.joker.defthand.feature.ai.api.model.agent


/**
 * 内置服务商目录项。
 *
 * 描述服务商的身份与接入默认值，作为设置页新建服务商时的预填来源：地址、协议类型、来源类型、
 * 端点形态与默认系统提示均由本项提供，用户只需补充 API Key 与模型标识。
 * API Key 与模型列表属于用户配置，不进入目录。
 *
 * @param id 服务商稳定标识
 * @param name 服务商显示名称
 * @param baseUrl 接口基础地址
 * @param providerType 协议类型，取值见 [ProviderTypes]
 * @param providerSourceType 来源类型，决定同义请求字段的差异
 * @param endpointKind 端点形态，取值见 [AgentEndpointKind]
 * @param defaultSystemPrompt 默认系统提示
 * @param sortOrder 目录展示顺序
 * @param authMode 认证方式，取值见 [ProviderAuthModes]
 * @param isBuiltIn 是否为内置项
 * @param accountAuthMode 内置服务商可选的账号登录方式，空字符串表示仅 API Key
 * @author Joker.X
 */
data class BuiltinProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val providerType: String,
    val providerSourceType: String,
    val endpointKind: AgentEndpointKind,
    val defaultSystemPrompt: String = BuiltinProviders.DEFAULT_SYSTEM_PROMPT,
    val sortOrder: Int = 0,
    val authMode: String = ProviderAuthModes.API_KEY,
    val isBuiltIn: Boolean = true,
    val accountAuthMode: String = "",
) {

    /**
     * OpenAI 兼容协议的端点形态。
     *
     * 由端点形态推导，避免目录项同时声明两个可互相矛盾的字段；非 Responses 端点统一使用
     * Chat Completions 取值，其余协议不使用该字段。
     */
    val openAiEndpointMode: String
        get() = when (endpointKind) {
            AgentEndpointKind.RESPONSES -> OpenAiEndpointMode.RESPONSES
            else -> OpenAiEndpointMode.CHAT_COMPLETIONS
        }

    /**
     * Gemini 协议族的端点形态。
     *
     * 由端点形态推导，非 Gemini Interactions 与 GenerateContent 内置项统一按 Interactions 处理。
     */
    val geminiEndpointMode: String
        get() = when (endpointKind) {
            AgentEndpointKind.GEMINI_GENERATE_CONTENT -> GeminiEndpointMode.GENERATE_CONTENT
            AgentEndpointKind.GEMINI_VERTEX_AI -> GeminiEndpointMode.VERTEX_AI
            else -> GeminiEndpointMode.AI_STUDIO
        }

    /** 是否为 Gemini 专属协议族的内置服务商。 */
    val isGeminiFamily: Boolean
        get() = providerType == ProviderTypes.GEMINI

    /**
     * 该服务商当前连接允许选择的线协议。
     *
     * @param isNew 是否为尚未保存的新增连接
     * @return 可选协议列表
     */
    fun allowedProtocols(isNew: Boolean): List<ApiProtocol> = when {
        isNew || !isBuiltIn -> ApiProtocol.entries
        id == BuiltinProviders.GEMINI_ID -> ApiProtocol.GEMINI
        else -> ApiProtocol.UNIVERSAL
    }

    /**
     * 构造预填该服务商连接默认值的配置。
     *
     * @return 供应商配置
     */
    fun toProviderConfig(): AiProviderConfig = AiProviderConfig(
        configId = "",
        providerId = id,
        providerName = name,
        providerType = providerType,
        providerSourceType = providerSourceType,
        baseUrl = baseUrl,
        authMode = authMode,
        openAiEndpointMode = openAiEndpointMode,
        geminiEndpointMode = geminiEndpointMode,
        systemPrompt = defaultSystemPrompt,
    )
}