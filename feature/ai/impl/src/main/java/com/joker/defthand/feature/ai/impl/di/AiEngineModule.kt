package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.impl.runtime.inference.AiEngineProviderImpl
import com.joker.defthand.feature.ai.impl.runtime.local.LocalAgentEngine
import com.joker.defthand.feature.ai.impl.runtime.local.LocalLlmAgentEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * AI 推理引擎绑定。
 *
 * 契约在 api 层，实现留在 impl 层，绑定只能出现在 impl。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AiEngineModule {

    /**
     * 绑定推理引擎提供者。
     *
     * @param impl 推理引擎提供者实现
     * @return 推理引擎提供者契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiEngineProvider(impl: AiEngineProviderImpl): AiEngineProvider

    /**
     * 绑定端侧引擎的 Agent 访问契约。
     *
     * Provider 层只依赖契约，端侧实现与单元测试替身可以互相替换。
     *
     * @param impl 端侧引擎访问实现
     * @return 端侧引擎访问契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindLocalAgentEngine(impl: LocalLlmAgentEngine): LocalAgentEngine
}
