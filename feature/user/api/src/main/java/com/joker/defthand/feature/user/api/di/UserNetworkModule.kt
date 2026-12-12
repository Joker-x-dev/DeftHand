package com.joker.defthand.feature.user.api.di

import com.joker.defthand.feature.user.api.network.UserInfoService
import com.joker.defthand.feature.user.api.network.UserInfoNetworkDataSource
import com.joker.defthand.feature.user.api.network.UserInfoNetworkDataSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

/**
 * 用户模块网络数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object UserNetworkModule {

    /**
     * 提供用户信息网络数据源。
     *
     * @param userInfoService 用户信息服务接口
     * @return 用户信息网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideUserInfoNetworkDataSource(
        userInfoService: UserInfoService,
    ): UserInfoNetworkDataSource {
        return UserInfoNetworkDataSourceImpl(userInfoService)
    }

    /**
     * 提供UserInfo服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideUserInfoService(retrofit: Retrofit): UserInfoService {
        return retrofit.create(UserInfoService::class.java)
    }
}
