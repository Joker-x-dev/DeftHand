package com.joker.defthand.core.navigation

import androidx.navigation3.runtime.NavKey

/**
 * 路由登录策略。
 *
 * `core` 无法引用各业务域的路由类型，需要登录才能访问的页面清单由应用层声明，
 * 引擎在统一导航入口通过本策略判断并改写目标路由。
 *
 * @author Joker.X
 */
interface RouteLoginPolicy {

    /**
     * 判断目标路由是否需要登录。
     *
     * @param route 目标路由
     * @return 需要登录时为 true
     * @author Joker.X
     */
    fun requiresLogin(route: NavKey): Boolean

    /**
     * 登录页面路由。
     *
     * @return 未登录时实际跳转的路由
     * @author Joker.X
     */
    fun loginRoute(): NavKey
}
