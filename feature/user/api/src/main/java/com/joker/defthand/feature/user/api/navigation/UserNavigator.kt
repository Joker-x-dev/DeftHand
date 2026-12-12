package com.joker.defthand.feature.user.api.navigation

import com.joker.defthand.core.navigation.navigate

/**
 * 用户模块导航封装
 *
 * @author Joker.X
 */
object UserNavigator {

    /**
     * 跳转到个人中心页
     *
     * @param avatarUrl 头像地址，用于共享元素过渡动画消除闪烁
     * @author Joker.X
     */
    fun toProfile(avatarUrl: String = "") {
        navigate(UserRoutes.Profile(avatarUrl = avatarUrl))
    }

    /**
     * 跳转到绑定邮箱页
     *
     * @author Joker.X
     */
    fun toBindEmail() {
        navigate(UserRoutes.BindEmail)
    }

    /**
     * 跳转到修改密码页
     *
     * @author Joker.X
     */
    fun toUpdatePassword() {
        navigate(UserRoutes.UpdatePassword)
    }
}
