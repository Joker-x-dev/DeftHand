package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Provider 协议依赖注入模块。
 *
 * 创建全局唯一的 Provider 注册表并登记内置协议工厂；新增协议实现时在此登记同类型工厂，
 * 调用点不需要感知新增分支。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AgentProviderModule {

    /**
     * 提供 Provider 工厂注册表。
     *
     * 兼容协议与自定义服务商共用同一协议实现：两者仅来源类型不同，请求差异由来源类型收敛；
     * Anthropic 与 Gemini 各自对应独立协议实现；端侧模型由本地引擎协议实现承担，不经网络端点。
     *
     * @param openAiCompatibleFactory OpenAI 兼容协议工厂
     * @param anthropicFactory Anthropic 协议工厂
     * @param geminiFactory Gemini 协议工厂
     * @param localAgentProviderFactory 端侧模型协议工厂
     * @return 已登记内置协议的注册表
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAgentProviderRegistry(
        openAiCompatibleFactory: OpenAiCompatibleProviderFactory,
        anthropicFactory: AnthropicProviderFactory,
        geminiFactory: GeminiProviderFactory,
        localAgentProviderFactory: LocalAgentProviderFactory,
    ): AgentProviderRegistry = DefaultAgentProviderRegistry().apply {
        register(ProviderTypes.OPENAI_COMPATIBLE, openAiCompatibleFactory)
        register(ProviderTypes.CUSTOM, openAiCompatibleFactory)
        register(ProviderTypes.ANTHROPIC, anthropicFactory)
        register(ProviderTypes.GEMINI, geminiFactory)
        register(ProviderTypes.LOCAL, localAgentProviderFactory)
    }
}
