package com.joker.defthand.feature.ai.impl.di

import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 模型供应商配置仓库绑定。
 *
 * 契约位于 api 层，实现位于 impl 层，绑定位于 impl。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AiProviderConfigModule {

    /**
     * 绑定模型供应商配置仓库。
     *
     * @param impl 仓库实现
     * @return 仓库契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAiProviderConfigRepository(impl: AiProviderConfigRepositoryImpl): AiProviderConfigRepository
}
