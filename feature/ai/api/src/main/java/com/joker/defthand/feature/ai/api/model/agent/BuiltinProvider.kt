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
}
