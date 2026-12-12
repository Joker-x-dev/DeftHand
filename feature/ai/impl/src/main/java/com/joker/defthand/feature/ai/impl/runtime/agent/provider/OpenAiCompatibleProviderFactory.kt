package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OpenAI 兼容协议的工厂实现。
 *
 * 按模型配置的端点形态选择协议客户端：Chat Completions 与 Responses 两套端点共用同一协议类型，
 * 端点选择属于协议内部细节，注册表只按协议类型查找本工厂。
 *
 * @param chatCompletionsProvider Chat Completions 协议实现
 * @param responsesProvider Responses 协议实现
 * @author Joker.X
 */
@Singleton
internal class OpenAiCompatibleProviderFactory @Inject constructor(
    private val chatCompletionsProvider: OpenAiChatCompletionsProvider,
    private val responsesProvider: OpenAiResponsesProvider,
) : AgentProviderFactory {

    /**
     * 按模型配置创建协议客户端。
     *
     * @param config 模型配置
     * @return 协议客户端
     * @author Joker.X
     */
    override fun createClient(config: ModelConfig): AgentProviderClient =
        when (config.openAiEndpointMode) {
            OpenAiEndpointMode.RESPONSES -> responsesProvider
            else -> chatCompletionsProvider
        }
}
