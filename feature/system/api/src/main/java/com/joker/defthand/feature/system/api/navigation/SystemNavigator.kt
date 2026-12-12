package com.joker.defthand.feature.system.api.navigation

import com.joker.defthand.core.navigation.navigate

/**
 * 系统权限域导航入口。
 *
 * @author Joker.X
 */
object SystemNavigator {

    /** 打开开启高级权限页面。 */
    fun toPrivilegeService() = navigate(SystemRoutes.PrivilegeService)

    /** 打开权限中心页面。 */
    fun toPermissionCenter() = navigate(SystemRoutes.PermissionCenter)

    /** 打开设置页面。 */
    fun toSettings() = navigate(SystemRoutes.Settings)
}
