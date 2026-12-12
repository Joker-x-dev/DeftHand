package com.joker.defthand.feature.auth.api.di

import com.joker.defthand.feature.auth.api.network.AuthService
import com.joker.defthand.feature.auth.api.network.AuthNetworkDataSource
import com.joker.defthand.feature.auth.api.network.AuthNetworkDataSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import retrofit2.Retrofit

/**
 * 认证模块网络数据源绑定。
 *
 * 数据源只在本模块内可见，跨模块访问统一走仓库。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
object AuthNetworkModule {

    /**
     * 提供认证网络数据源。
     *
     * @param authService 认证服务接口
     * @return 认证网络数据源实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAuthNetworkDataSource(authService: AuthService): AuthNetworkDataSource {
        return AuthNetworkDataSourceImpl(authService)
    }

    /**
     * 提供Auth服务接口。
     *
     * @param retrofit Retrofit 实例
     * @return 服务接口实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideAuthService(retrofit: Retrofit): AuthService {
        return retrofit.create(AuthService::class.java)
    }
}
