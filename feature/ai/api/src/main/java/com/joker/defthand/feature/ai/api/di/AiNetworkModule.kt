package com.joker.defthand.feature.ai.api.di

import com.joker.defthand.feature.ai.api.network.AiModelService
import com.joker.defthand.feature.ai.api.network.CloudModelService
import com.joker.defthand.feature.ai.api.network.AiModelNetworkDataSource
import com.joker.defthand.feature.ai.api.network.AiModelNetworkDataSourceImpl
import com.joker.defthand.feature.ai.api.network.CloudModelNetworkDataSource
import com.joker.defthand.feature.ai.api.network.CloudModelNetworkDataSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit
import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.feature.ai.api.model.CloudModel

/**
 * AI 模块网络数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object AiNetworkModule {

    /**
     * 提供 AI 模型网络数据源。
     *
     * @param aiModelService AI 模型服务接口
     * @return AI 模型网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiModelNetworkDataSource(aiModelService: AiModelService): AiModelNetworkDataSource {
        return AiModelNetworkDataSourceImpl(aiModelService)
    }

    /**
     * 提供云端模型接口（外部端点）网络数据源。
     *
     * @param cloudModelService 云端模型服务接口
     * @return 云端模型网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideCloudModelNetworkDataSource(
        cloudModelService: CloudModelService,
    ): CloudModelNetworkDataSource {
        return CloudModelNetworkDataSourceImpl(cloudModelService)
    }

    /**
     * 提供AiModel服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAiModelService(retrofit: Retrofit): AiModelService {
        return retrofit.create(AiModelService::class.java)
    }

    /**
     * 提供CloudModel服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideCloudModelService(@com.joker.defthand.core.network.annotation.ExternalApi retrofit: Retrofit): CloudModelService {
        return retrofit.create(CloudModelService::class.java)
    }
}
