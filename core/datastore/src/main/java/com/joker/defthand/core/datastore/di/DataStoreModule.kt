package com.joker.defthand.core.datastore.di

import com.joker.defthand.core.datastore.datasource.a11y.A11yStoreDataSource
import com.joker.defthand.core.datastore.datasource.a11y.A11yStoreDataSourceImpl
import com.joker.defthand.core.datastore.datasource.settings.AppSettingsStoreDataSource
import com.joker.defthand.core.datastore.datasource.settings.AppSettingsStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 数据存储模块
 * 提供用户认证和用户信息相关的数据源依赖
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreModule {

    /**
     * 提供无障碍用户意图数据源接口实现
     *
     * @param impl 无障碍用户意图数据源实现类
     * @return 无障碍用户意图数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindA11yStoreDataSource(
        impl: A11yStoreDataSourceImpl
    ): A11yStoreDataSource

    /**
     * 绑定应用设置本地存储数据源。
     *
     * @param impl 应用设置数据源实现
     * @return 应用设置数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAppSettingsStoreDataSource(
        impl: AppSettingsStoreDataSourceImpl
    ): AppSettingsStoreDataSource

}
