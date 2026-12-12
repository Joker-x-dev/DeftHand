package com.joker.defthand.feature.user.api.di

import com.joker.defthand.feature.user.api.datastore.UserInfoStoreDataSource
import com.joker.defthand.feature.user.api.datastore.UserInfoStoreDataSourceImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 用户模块本地存储数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class UserStoreModule {

    /**
     * 绑定用户信息本地存储数据源。
     *
     * @param impl 用户信息数据源实现
     * @return 用户信息数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindUserInfoStoreDataSource(
        impl: UserInfoStoreDataSourceImpl,
    ): UserInfoStoreDataSource
}
