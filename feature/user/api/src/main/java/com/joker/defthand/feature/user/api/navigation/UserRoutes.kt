package com.joker.defthand.feature.user.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 用户模块路由
 *
 * @author Joker.X
 */
object UserRoutes {

    /**
     * 个人中心路由
     *
     * @param avatarUrl 头像地址，随路由传入以消除共享元素转场开始时的默认头像闪烁
     * @author Joker.X
     */
    @Serializable
    data class Profile(val avatarUrl: String = "") : NavKey

    /**
     * 绑定邮箱路由
     *
     * @author Joker.X
     */
    @Serializable
    data object BindEmail : NavKey

    /**
     * 修改密码路由
     *
     * @author Joker.X
     */
    @Serializable
    data object UpdatePassword : NavKey
}
