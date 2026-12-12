package com.joker.defthand.feature.auth.api.di

import com.joker.defthand.core.network.interceptor.AuthGateway
import com.joker.defthand.core.network.interceptor.AuthTokenProvider
import com.joker.defthand.feature.auth.api.datastore.AuthStoreDataSource
import com.joker.defthand.feature.auth.api.datastore.AuthStoreDataSourceImpl
import com.joker.defthand.feature.auth.api.datastore.CredentialStoreDataSource
import com.joker.defthand.feature.auth.api.datastore.CredentialStoreDataSourceImpl
import com.joker.defthand.feature.auth.api.repository.AuthStoreRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 认证模块本地存储数据源绑定。
 *
 * token 仓库与凭证仓库共用本模块的本地存储实现，其他模块只能通过仓库访问。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AuthStoreModule {

    /**
     * 绑定认证本地存储数据源。
     *
     * @param impl 认证数据源实现
     * @return 认证数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAuthStoreDataSource(
        impl: AuthStoreDataSourceImpl,
    ): AuthStoreDataSource

    /**
     * 绑定登录凭证本地存储数据源。
     *
     * @param impl 登录凭证数据源实现
     * @return 登录凭证数据源接口
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindCredentialStoreDataSource(
        impl: CredentialStoreDataSourceImpl,
    ): CredentialStoreDataSource

    /**
     * 将认证存储仓库绑定为网络层的令牌提供者。
     *
     * 网络层只依赖 `AuthTokenProvider`，不感知认证模块的本地存储实现。
     *
     * @param impl 认证存储仓库
     * @return 认证令牌提供者
     * @author Joker.X
     */
    @Binds
    @Singleton
    abstract fun bindAuthTokenProvider(impl: AuthStoreRepository): AuthTokenProvider
}
