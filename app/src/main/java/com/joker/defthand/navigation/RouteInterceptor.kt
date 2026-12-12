package com.joker.defthand.navigation

import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.navigation.RouteLoginPolicy
import com.joker.defthand.feature.auth.api.navigation.AuthRoutes
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.feature.user.api.navigation.UserRoutes
import kotlin.reflect.KClass

/**
 * 路由拦截器
 *
 * 负责管理需要登录的页面配置和路由拦截逻辑
 * 使用类型安全的方式处理路由拦截
 *
 * @author Joker.X
 */
internal class RouteInterceptor : RouteLoginPolicy {

    /**
     * 需要登录的路由类型集合
     *
     * 集中声明需要登录才能访问的页面类型。
     *
     * @author Joker.X
     */
    private val loginRequiredRouteTypes: Set<KClass<out NavKey>> = setOf(
        UserRoutes.Profile::class,
        UserRoutes.BindEmail::class,
        UserRoutes.UpdatePassword::class,
        // 发布方案需要作者身份，未登录时统一引导到登录页。
        MarketRoutes.MarketPublish::class,
        // 我的发布只展示本人记录，未登录时先引导登录。
        MarketRoutes.MarketMyPublish::class,
        // 我的收藏只展示当前账号收藏的方案，未登录时先引导登录。
        MarketRoutes.MarketFavorite::class
    )

    /**
     * 检查指定路由对象是否需要登录
     *
     * @param route 要检查的路由对象（类型安全）
     * @return true表示需要登录，false表示不需要登录
     * @author Joker.X
     */
    override fun requiresLogin(route: NavKey): Boolean {
        val routeClass = route::class
        return loginRequiredRouteTypes.contains(routeClass)
    }

    /**
     * 获取登录页面路由对象
     *
     * @return 登录页面的路由对象
     * @author Joker.X
     */
    override fun loginRoute(): NavKey = AuthRoutes.Login
}
