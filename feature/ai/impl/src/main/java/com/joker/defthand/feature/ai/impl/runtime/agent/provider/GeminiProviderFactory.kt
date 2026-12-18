package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gemini 协议的工厂实现。
 *
 * 协议类型与端点形态一一对应，工厂直接返回唯一实现，不按品牌或地址分支。
 *
 * @param geminiInteractionsProvider Gemini Interactions 协议实现
 * @param geminiGenerateContentProvider Gemini GenerateContent 协议实现
 * @param providerReasoningFactory 能力声明选择
 */
@Singleton
internal class GeminiProviderFactory @Inject constructor(
    private val geminiInteractionsProvider: GeminiInteractionsProvider,
    private val geminiGenerateContentProvider: GeminiGenerateContentProvider,
) : AgentProviderFactory {

    /**
     * 按模型配置创建协议客户端。
     *
     * @param config 模型配置
     * @return Gemini Interactions 协议客户端
     * @author Joker.X
     */
    override fun createClient(config: ModelConfig): AgentProviderClient =
        if (config.apiProtocol == ApiProtocol.GEMINI_INTERACTIONS) geminiInteractionsProvider else geminiGenerateContentProvider
}
