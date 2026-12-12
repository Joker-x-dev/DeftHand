package com.joker.defthand.feature.market.api.di

import com.joker.defthand.feature.market.api.datastore.MarketSearchHistoryStoreDataSource
import com.joker.defthand.feature.market.api.datastore.MarketSearchHistoryStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 方案市场模块本地存储数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class MarketStoreModule {

    /**
     * 绑定方案市场搜索历史数据源。
     *
     * @param impl 搜索历史数据源实现
     * @return 搜索历史数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindMarketSearchHistoryStoreDataSource(
        impl: MarketSearchHistoryStoreDataSourceImpl,
    ): MarketSearchHistoryStoreDataSource
}
