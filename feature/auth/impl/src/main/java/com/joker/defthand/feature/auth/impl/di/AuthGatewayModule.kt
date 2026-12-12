package com.joker.defthand.feature.auth.impl.di

import com.joker.defthand.core.network.interceptor.AuthGateway
import com.joker.defthand.feature.auth.impl.repository.AuthGatewayImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 认证网关绑定。
 *
 * 网关契约在 core，实现留在 impl，绑定只能出现在 impl。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class AuthGatewayModule {

    /**
     * 绑定认证网关实现。
     *
     * @param impl 认证网关实现
     * @return 认证网关契约
     * @author Joker.X
     */
    @Binds
    @Singleton
    internal abstract fun bindAuthGateway(impl: AuthGatewayImpl): AuthGateway
}
