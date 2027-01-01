package com.joker.defthand.feature.system.impl.model

import androidx.compose.runtime.Immutable

/**
 * 本地网络访问状态。
 *
 * 局域网访问在 Android 17 起需要运行时授权，更低版本无需申请。
 *
 * @author Joker.X
 */
enum class LocalNetworkAccess {

    /** 当前系统版本访问局域网无需授权。 */
    NOT_REQUIRED,

    /** 已获得本地网络授权。 */
    GRANTED,

    /** 尚未获得本地网络授权。 */
    DENIED,
}

/**
 * 位置权限与系统定位服务的组合状态。
 *
 * 只有位置权限与系统定位服务同时就绪时才能读取位置，因此按两种条件拆出四种状态。
 *
 * @author Joker.X
 */
enum class LocationAccess {

    /** 未授予任何位置权限。 */
    DENIED,

    /** 仅授予前台位置权限，后台读取会被系统拒绝。 */
    FOREGROUND_ONLY,

    /** 已授予位置权限，但系统定位服务处于关闭状态。 */
    DISABLED,

    /** 位置权限与系统定位服务均已就绪。 */
    AVAILABLE,
}

/**
 * 权限中心各项权限的检测结果快照。
 *
 * 无障碍与高级权限由全局执行通道状态提供，快照只承载其余十项的即时检测结果。
 *
 * @param appListGranted 应用列表是否可完整枚举
 * @param overlayGranted 悬浮窗是否已授权
 * @param notifyGranted 通知是否已开启
 * @param backgroundRunningGranted 是否已忽略电池优化，允许后台持续运行
 * @param localNetwork 本地网络访问状态
 * @param calendarReadGranted 是否允许读取日历
 * @param calendarWriteGranted 是否允许写入日历
 * @param dndGranted 勿扰访问是否已授权
 * @param location 位置权限与系统定位服务的组合状态
 * @param notificationListenerGranted 通知使用权是否已授权
 * @param usageAccessGranted 使用情况访问是否已授权
 * @author Joker.X
 */
@Immutable
data class PermissionCenterSnapshot(
    val appListGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val notifyGranted: Boolean = false,
    val backgroundRunningGranted: Boolean = false,
    val localNetwork: LocalNetworkAccess = LocalNetworkAccess.DENIED,
    val calendarReadGranted: Boolean = false,
    val calendarWriteGranted: Boolean = false,
    val dndGranted: Boolean = false,
    val location: LocationAccess = LocationAccess.DENIED,
    val notificationListenerGranted: Boolean = false,
    val usageAccessGranted: Boolean = false,
) {

    /**
     * 按检测结果生成补充权限项列表。
     *
     * 列表顺序与 [PermissionHealthItemId] 的声明顺序一致，页面按分组过滤后渲染。
     *
     * @return 八项补充权限的就绪状态列表
     * @author Joker.X
     */
    fun healthItems(): List<PermissionHealthItem> = listOf(
        PermissionHealthItem(
            id = PermissionHealthItemId.CALENDAR_READ,
            status = if (calendarReadGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.CALENDAR_WRITE,
            status = if (calendarWriteGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.DND,
            status = if (dndGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.LOCATION,
            status = location.status(),
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.USAGE_ACCESS,
            status = if (usageAccessGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.NOTIFICATION_LISTENER,
            status = if (notificationListenerGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.BACKGROUND_RUNNING,
            status = if (backgroundRunningGranted) PermissionStatus.AVAILABLE else PermissionStatus.MISSING,
        ),
        PermissionHealthItem(
            id = PermissionHealthItemId.LOCAL_NETWORK,
            status = localNetwork.status(),
        ),
    )

    /**
     * 把位置状态映射为权限项状态。
     *
     * @return 位置权限项状态
     * @author Joker.X
     */
    private fun LocationAccess.status(): PermissionStatus = when (this) {
        LocationAccess.DENIED -> PermissionStatus.MISSING
        // 前台授权可用但后台读取被拒，属于需要用户留意的受限状态。
        LocationAccess.FOREGROUND_ONLY -> PermissionStatus.WARNING
        LocationAccess.DISABLED -> PermissionStatus.DISABLED
        LocationAccess.AVAILABLE -> PermissionStatus.AVAILABLE
    }

    /**
     * 把本地网络状态映射为权限项状态。
     *
     * 低版本系统访问局域网无需授权，按已就绪处理，保证权限项状态与真实可用性一致。
     *
     * @return 本地网络权限项状态
     * @author Joker.X
     */
    private fun LocalNetworkAccess.status(): PermissionStatus = when (this) {
        LocalNetworkAccess.NOT_REQUIRED -> PermissionStatus.AVAILABLE
        LocalNetworkAccess.GRANTED -> PermissionStatus.AVAILABLE
        LocalNetworkAccess.DENIED -> PermissionStatus.MISSING
    }
}
