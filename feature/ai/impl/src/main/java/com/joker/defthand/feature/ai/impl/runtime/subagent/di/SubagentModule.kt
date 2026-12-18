package com.joker.defthand.feature.ai.impl.runtime.subagent.di

import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentConcurrencyPool
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentExecutor
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentRunToolHandler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 子智能体模块装配。
 *
 * 执行器、会话存储与并发池以单例装配，均不持有单次运行状态；运行期状态由每次派发创建。
 */
@Module
@InstallIn(SingletonComponent::class)
internal object SubagentModule {

    /**
     * 提供进程级子智能体并发池。
     *
     * @return 并发池
     */
    @Provides
    @Singleton
    fun provideSubagentConcurrencyPool(): SubagentConcurrencyPool = SubagentConcurrencyPool()

    /**
     * 提供子智能体工具执行器。
     *
     * @param executor 子智能体执行器
     * @return 派发工具执行器
     */
    @Provides
    @Singleton
    fun provideSubagentRunToolHandler(executor: SubagentExecutor): SubagentRunToolHandler =
        SubagentRunToolHandler(executor)
}
