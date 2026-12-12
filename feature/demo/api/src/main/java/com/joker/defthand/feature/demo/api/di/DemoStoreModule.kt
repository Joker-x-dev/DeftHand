package com.joker.defthand.feature.demo.api.di

import com.joker.defthand.feature.demo.api.database.DemoDataSource
import com.joker.defthand.feature.demo.api.database.DemoDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Demo 模块数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DemoStoreModule {

    /**
     * 绑定 Demo 数据源。
     *
     * @param impl Demo 数据源实现
     * @return Demo 数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindDemoDataSource(impl: DemoDataSourceImpl): DemoDataSource
}
