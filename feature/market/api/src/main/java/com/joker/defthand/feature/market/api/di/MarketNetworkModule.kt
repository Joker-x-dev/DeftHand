package com.joker.defthand.feature.market.api.di

import com.joker.defthand.feature.market.api.network.MarketService
import com.joker.defthand.feature.market.api.network.MarketNetworkDataSource
import com.joker.defthand.feature.market.api.network.MarketNetworkDataSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

/**
 * 方案市场模块网络数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object MarketNetworkModule {

    /**
     * 提供方案市场网络数据源。
     *
     * @param marketService 方案市场服务接口
     * @return 方案市场网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMarketNetworkDataSource(
        marketService: MarketService,
    ): MarketNetworkDataSource {
        return MarketNetworkDataSourceImpl(marketService)
    }

    /**
     * 提供Market服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideMarketService(retrofit: Retrofit): MarketService {
        return retrofit.create(MarketService::class.java)
    }
}
