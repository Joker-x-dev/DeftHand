package com.joker.defthand.feature.launch.api.navigation

import com.joker.defthand.core.navigation.navigate

/**
 * 启动流程模块导航封装
 *
 * 统一管理启动流程页面跳转，避免业务层直接拼装路由对象。
 *
 * @author Joker.X
 */
object LaunchNavigator {

    /**
     * 跳转到引导页
     *
     * @author Joker.X
     */
    fun toGuide() {
        navigate(LaunchRoutes.Guide)
    }
}
