package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.feature.ai.impl.runtime.action.ActionExecutor
import com.joker.defthand.feature.ai.impl.runtime.action.LocalActionExecutor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * AI 模式依赖注入模块。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {

    /**
     * 绑定动作执行器实现。
     *
     * @param impl 本地动作执行器
     * @return 动作执行器接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindActionExecutor(impl: LocalActionExecutor): ActionExecutor
}