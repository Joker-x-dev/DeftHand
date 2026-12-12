package com.joker.defthand.feature.launch.api.di

import com.joker.defthand.feature.launch.api.datastore.LaunchStoreDataSource
import com.joker.defthand.feature.launch.api.datastore.LaunchStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * launch 模块本地存储数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class LaunchStoreModule {

    /**
     * 绑定Launch本地存储数据源。
     *
     * @param impl 数据源实现
     * @return 数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindLaunchStoreDataSource(
        impl: LaunchStoreDataSourceImpl,
    ): LaunchStoreDataSource
}
