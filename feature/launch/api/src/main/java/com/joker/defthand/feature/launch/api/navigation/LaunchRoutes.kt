package com.joker.defthand.feature.launch.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 启动流程模块路由
 *
 * @author Joker.X
 */
object LaunchRoutes {

    /**
     * 引导页路由，展示多页引导内容，关闭后回到打开它的页面
     *
     * @author Joker.X
     */
    @Serializable
    data object Guide : NavKey
}
