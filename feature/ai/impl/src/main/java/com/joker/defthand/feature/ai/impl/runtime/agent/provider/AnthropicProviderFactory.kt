package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Anthropic 协议的工厂实现。
 *
 * 协议类型与端点形态一一对应，工厂直接返回唯一实现，不按品牌或地址分支。
 *
 * @param anthropicMessagesProvider Anthropic Messages 协议实现
 * @author Joker.X
 */
@Singleton
internal class AnthropicProviderFactory @Inject constructor(
    private val anthropicMessagesProvider: AnthropicMessagesProvider,
) : AgentProviderFactory {

    /**
     * 按模型配置创建协议客户端。
     *
     * @param config 模型配置
     * @return Anthropic Messages 协议客户端
     * @author Joker.X
     */
    override fun createClient(config: ModelConfig): AgentProviderClient =
        anthropicMessagesProvider
}
