package com.joker.defthand.feature.rule.api.di

import com.joker.defthand.feature.rule.api.network.SubscriptionManifestService
import com.joker.defthand.feature.rule.api.network.SubscriptionManifestNetworkDataSource
import com.joker.defthand.feature.rule.api.network.SubscriptionManifestNetworkDataSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

/**
 * 规则模块网络数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object RuleNetworkModule {

    /**
     * 提供订阅更新正文网络数据源。
     *
     * @param subscriptionManifestService 订阅更新服务接口
     * @return 订阅更新正文网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSubscriptionManifestNetworkDataSource(
        subscriptionManifestService: SubscriptionManifestService,
    ): SubscriptionManifestNetworkDataSource {
        return SubscriptionManifestNetworkDataSourceImpl(subscriptionManifestService)
    }

    /**
     * 提供SubscriptionManifest服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideSubscriptionManifestService(@com.joker.defthand.core.network.annotation.ExternalApi retrofit: Retrofit): SubscriptionManifestService {
        return retrofit.create(SubscriptionManifestService::class.java)
    }
}
