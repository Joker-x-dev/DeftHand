package com.joker.defthand.feature.system.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * 系统权限域路由。
 *
 * 承载权限中心与开启高级权限两个页面：权限中心管理执行能力与辅助能力，
 * 开启高级权限提供 Shizuku / Root 二选一手把手引导。
 *
 * @author Joker.X
 */
object SystemRoutes {

    /**
     * 开启高级权限页面。
     *
     * 用于启用自动化通道：申请 Shizuku 授权或以 Root 方式拉起特权服务。
     *
     * @author Joker.X
     */
    @Serializable
    data object PrivilegeService : NavKey

    /**
     * 权限中心页面。
     *
     * 汇总执行能力（辅助点击、高级权限）与辅助能力（悬浮窗、通知）的授权状态与入口。
     *
     * @author Joker.X
     */
    @Serializable
    data object PermissionCenter : NavKey

    /**
     * 设置页面。
     *
     * 承载主题外观、导航栏样式、辅助功能开关与系统能力入口。
     *
     * @author Joker.X
     */
    @Serializable
    data object Settings : NavKey
}
