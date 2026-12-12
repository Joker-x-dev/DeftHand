package com.joker.defthand.feature.system.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.system.api.navigation.SystemRoutes
import com.joker.defthand.feature.system.impl.view.PermissionCenterRoute
import com.joker.defthand.feature.system.impl.view.PrivilegeServiceRoute
import com.joker.defthand.feature.system.impl.view.SettingRoute

/**
 * 系统权限域导航图。
 *
 * 注册权限中心、开启高级权限与设置页面，供主页面与业务模块跳转。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.systemGraph() {
    entry<SystemRoutes.PrivilegeService> {
        PrivilegeServiceRoute()
    }
    entry<SystemRoutes.PermissionCenter> {
        PermissionCenterRoute()
    }
    entry<SystemRoutes.Settings> {
        SettingRoute()
    }
}
