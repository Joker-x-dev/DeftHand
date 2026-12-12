package com.joker.defthand.core.automation.di

import com.joker.defthand.core.automation.privilege.PrivilegeStoreDataSource
import com.joker.defthand.core.automation.privilege.PrivilegeStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 提权能力依赖模块。
 *
 * 提权配置的本地存储由特权层自己持有，不经过通用数据层。
 * 绑定方法保持公开可见，Hilt 在应用模块聚合时才可正确引用。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PrivilegeModule {

    /**
     * 绑定提权配置数据源。
     *
     * @param impl 提权配置数据源实现
     * @return 提权配置数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindPrivilegeStoreDataSource(
        impl: PrivilegeStoreDataSourceImpl
    ): PrivilegeStoreDataSource
}
