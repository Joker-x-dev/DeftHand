package com.joker.defthand.navigation

import com.joker.defthand.core.navigation.RouteLoginPolicy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 应用层导航绑定。
 *
 * 需要登录才能访问的页面清单包含各业务域路由，因此由应用层声明并提供给导航引擎。
 *
 * @author Joker.X
 */
@Module
@InstallIn(SingletonComponent::class)
internal object AppNavigationModule {

    /**
     * 提供路由登录策略。
     *
     * @return 路由登录策略实现
     * @author Joker.X
     */
    @Provides
    @Singleton
    fun provideRouteLoginPolicy(): RouteLoginPolicy = RouteInterceptor()
}
