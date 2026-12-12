package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 端侧模型协议的工厂实现。
 *
 * 协议与端侧引擎一一对应，工厂直接返回单例客户端；创建客户端不加载模型，引擎加载由客户端在首个
 * 请求前完成，避免每次运行重建推理引擎。
 *
 * @param localAgentProviderClient 端侧协议客户端
 * @author Joker.X
 */
@Singleton
internal class LocalAgentProviderFactory @Inject constructor(
    private val localAgentProviderClient: LocalAgentProviderClient,
) : AgentProviderFactory {

    /**
     * 按模型配置创建协议客户端。
     *
     * @param config 模型配置
     * @return 端侧协议客户端
     * @author Joker.X
     */
    override fun createClient(config: ModelConfig): AgentProviderClient =
        localAgentProviderClient
}
