package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.GeminiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes

/**
 * 供应商选择弹层的展示项。
 *
 * 由内置服务商目录转换而来，只保留供应商页需要的展示字段与新建配置时的预填值；
 * 协议类型由页面映射为本地化文案，系统提示、接口地址与默认模型作为选中该项时的初值。
 *
 * 自定义配置项使用空标识与 [isCustom]，其接口地址、协议与模型全部由用户填写。
 *
 * @property id 服务商稳定标识，空字符串表示自定义配置
 * @property name 服务商显示名称
 * @property providerType 协议类型，取值见 `ProviderTypes`
 * @property providerSourceType 来源类型，取值见 `ProviderSourceTypes`
 * @property baseUrl 接口基础地址
 * @property authMode 认证方式，取值见 `ProviderAuthModes`
 * @property openAiEndpointMode OpenAI 兼容协议的端点形态
 * @property protocol 新建草稿的初始线协议
 * @property systemPrompt 服务商默认系统提示
 * @property defaultModel 服务商默认模型标识，空字符串表示目录未提供默认值
 * @property isCustom 是否为用户自定义配置项
 * @author Joker.X
 */
internal data class ProviderProfile(
    val id: String,
    val name: String,
    val providerType: String,
    val providerSourceType: String,
    val baseUrl: String,
    val authMode: String,
    val openAiEndpointMode: String,
    val systemPrompt: String,
    val protocol: ApiProtocol = ApiProtocol.fromStorage(providerType, openAiEndpointMode),
    val defaultModel: String = "",
    val isCustom: Boolean = false,
) {

    companion object {

        /**
         * 构造自定义配置项。
         *
         * 自定义配置不预填任何地址与模型，协议默认 OpenAI 兼容，用户可在表单内改选接口格式。
         *
         * @param name 自定义配置的展示名称
         * @return 自定义配置项
         * @author Joker.X
         */
        fun custom(name: String): ProviderProfile = ProviderProfile(
            id = "",
            name = name,
            providerType = ProviderTypes.OPENAI_COMPATIBLE,
            providerSourceType = ProviderSourceTypes.CUSTOM,
            baseUrl = "",
            authMode = ProviderAuthModes.API_KEY,
            openAiEndpointMode = OpenAiEndpointMode.CHAT_COMPLETIONS,
            systemPrompt = "",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS,
            isCustom = true,
        )
    }
}
