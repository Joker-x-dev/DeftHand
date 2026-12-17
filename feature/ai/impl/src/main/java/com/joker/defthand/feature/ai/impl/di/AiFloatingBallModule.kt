package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallRuntime
import com.joker.defthand.feature.ai.impl.coordinator.AiFloatingBallCoordinator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 悬浮球运行时装配。
 *
 * 语音识别与 Agent 运行接入属于 AI 实现层内部依赖，通过公开契约暴露给引导器与覆盖层。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AiFloatingBallModule {

    /**
     * 提供悬浮球语音运行时。
     *
     * @param controller 悬浮球控制器实现
     * @return 悬浮球语音运行时契约
     */
    @Provides
    @Singleton
    fun provideAiFloatingBallRuntime(controller: AiFloatingBallCoordinator): AiFloatingBallRuntime = controller
}
