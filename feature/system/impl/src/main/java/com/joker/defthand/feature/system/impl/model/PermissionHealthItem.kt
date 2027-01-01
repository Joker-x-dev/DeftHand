package com.joker.defthand.feature.system.impl.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.feature.system.impl.R

/** 本地网络权限在 Android 17 起生效。 */
private const val LOCAL_NETWORK_PERMISSION_API = 37

/** Android 16 起局域网发现改用 NEARBY_WIFI_DEVICES。 */
private const val NEARBY_WIFI_DEVICES_API = 36

/*
 * 权限名称常量。
 *
 * 取值与 android.Manifest.permission 一致，集中声明让申请与检测使用同一来源，
 * 模型层因此不依赖 Android 框架常量，状态映射可直接在 JVM 单元测试中验证。
 */

/** 日历读取权限名。 */
internal const val PERMISSION_READ_CALENDAR = "android.permission.READ_CALENDAR"

/** 日历写入权限名。 */
internal const val PERMISSION_WRITE_CALENDAR = "android.permission.WRITE_CALENDAR"

/** 粗略位置权限名。 */
internal const val PERMISSION_COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"

/** 精确位置权限名。 */
internal const val PERMISSION_FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"

/** 后台位置权限名。 */
internal const val PERMISSION_BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"

/** 本地网络权限名。 */
internal const val PERMISSION_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** 附近设备（Wi-Fi）权限名。 */
internal const val PERMISSION_NEARBY_WIFI_DEVICES = "android.permission.NEARBY_WIFI_DEVICES"

/**
 * 权限项分组。
 *
 * 执行能力是 Agent 直接调用的系统能力，辅助能力是保证应用持续运行与联网的支撑条件。
 *
 * @author Joker.X
 */
enum class PermissionGroup {

    /** 执行能力：Agent 直接调用的系统能力。 */
    EXECUTION,

    /** 辅助能力：后台运行与网络访问等运行条件。 */
    AUXILIARY,
}

/**
 * 权限项授权状态。
 *
 * @param labelResId 右侧状态文案资源 ID
 * @author Joker.X
 */
enum class PermissionStatus(@param:StringRes val labelResId: Int) {

    /** 已授权且可正常使用。 */
    AVAILABLE(R.string.impl_permission_status_available),

    /** 尚未授权，点击权限项触发授权引导。 */
    MISSING(R.string.impl_permission_status_missing),

    /** 已授权但能力受限，需要用户进一步处理。 */
    WARNING(R.string.impl_permission_status_warning),

    /** 权限已授予但依赖的系统开关处于关闭状态。 */
    DISABLED(R.string.impl_permission_status_disabled),
}

/**
 * 权限中心补充权限项标识。
 *
 * 枚举声明顺序即同组内的展示顺序。
 *
 * @param titleResId 权限项名称资源 ID
 * @param summaryResId 权限项用途说明资源 ID
 * @param group 权限项所属分组
 * @author Joker.X
 */
enum class PermissionHealthItemId(
    @param:StringRes val titleResId: Int,
    @param:StringRes val summaryResId: Int,
    val group: PermissionGroup,
) {

    /** 查看日历事件。 */
    CALENDAR_READ(
        titleResId = Capability.CALENDAR_READ.nameResId,
        summaryResId = Capability.CALENDAR_READ.summaryResId,
        group = PermissionGroup.EXECUTION,
    ),

    /** 创建或修改日历事件。 */
    CALENDAR_WRITE(
        titleResId = Capability.CALENDAR_WRITE.nameResId,
        summaryResId = Capability.CALENDAR_WRITE.summaryResId,
        group = PermissionGroup.EXECUTION,
    ),

    /** 勿扰访问：切换静音、振动与响铃。 */
    DND(
        titleResId = R.string.impl_permission_health_dnd_title,
        summaryResId = R.string.impl_permission_health_dnd_summary,
        group = PermissionGroup.EXECUTION,
    ),

    /** 位置权限：读取设备位置。 */
    LOCATION(
        titleResId = R.string.impl_permission_health_location_title,
        summaryResId = R.string.impl_permission_health_location_summary,
        group = PermissionGroup.EXECUTION,
    ),

    /** 使用情况访问：应用使用统计。 */
    USAGE_ACCESS(
        titleResId = R.string.impl_permission_health_usage_title,
        summaryResId = R.string.impl_permission_health_usage_summary,
        group = PermissionGroup.EXECUTION,
    ),

    /** 通知使用权：读取历史通知。 */
    NOTIFICATION_LISTENER(
        titleResId = R.string.impl_permission_health_notification_listener_title,
        summaryResId = R.string.impl_permission_health_notification_listener_summary,
        group = PermissionGroup.EXECUTION,
    ),

    /** 后台运行：任务在后台不被省电策略中断。 */
    BACKGROUND_RUNNING(
        titleResId = R.string.impl_permission_health_background_title,
        summaryResId = R.string.impl_permission_health_background_summary,
        group = PermissionGroup.AUXILIARY,
    ),

    /** 本地网络：局域网设备与服务访问。 */
    LOCAL_NETWORK(
        titleResId = R.string.impl_permission_health_local_network_title,
        summaryResId = R.string.impl_permission_health_local_network_summary,
        group = PermissionGroup.AUXILIARY,
    ),
}

/**
 * 单个权限项的就绪状态。
 *
 * @param id 权限项标识
 * @param status 当前授权状态
 * @author Joker.X
 */
@Immutable
data class PermissionHealthItem(
    val id: PermissionHealthItemId,
    val status: PermissionStatus,
) {
    /** 已授权时仅展示结果，位置受限时说明对应的系统设置。 */
    @get:StringRes
    val guidanceResId: Int?
        get() = when (status) {
            PermissionStatus.AVAILABLE -> null
            PermissionStatus.MISSING -> id.summaryResId
            PermissionStatus.WARNING -> id.locationGuidance(R.string.impl_permission_location_background)
            PermissionStatus.DISABLED -> id.locationGuidance(R.string.impl_permission_location_service)
        }
}

/**
 * 仅位置权限返回对应系统设置说明，其他权限项不显示位置文案。
 *
 * @param messageResId 位置权限的系统设置说明资源 ID
 * @return 位置权限返回说明资源 ID，其他权限项返回 null
 * @author Joker.X
 */
private fun PermissionHealthItemId.locationGuidance(@StringRes messageResId: Int): Int? =
    if (this == PermissionHealthItemId.LOCATION) messageResId else null

/**
 * 权限项未就绪时的引导动作。
 *
 * @author Joker.X
 */
sealed interface PermissionHealthAction {

    /**
     * 发起运行时权限申请。
     *
     * @param permissions 待申请的运行时权限
     * @author Joker.X
     */
    data class RequestPermissions(val permissions: List<String>) : PermissionHealthAction

    /**
     * 跳转系统设置页。
     *
     * @param target 目标系统设置页
     * @author Joker.X
     */
    data class OpenSettings(val target: PermissionSettingsTarget) : PermissionHealthAction

    /** 权限已就绪，无需引导。 */
    data object Idle : PermissionHealthAction
}

/**
 * 权限项引导跳转的系统设置页。
 *
 * @author Joker.X
 */
enum class PermissionSettingsTarget {

    /** 电池优化设置列表，关闭本应用的省电限制。 */
    BATTERY_OPTIMIZATION,

    /** 勿扰访问授权列表。 */
    NOTIFICATION_POLICY_ACCESS,

    /** 使用情况访问授权列表。 */
    USAGE_ACCESS,

    /** 通知使用权授权列表。 */
    NOTIFICATION_LISTENER_ACCESS,

    /** 系统定位服务开关。 */
    LOCATION_SOURCE,

    /** 本应用权限详情页。 */
    APP_DETAILS,
}

/**
 * 读取权限项在未授权时需要申请的运行时权限。
 *
 * 本地网络的权限随系统版本变化：Android 17 起为 ACCESS_LOCAL_NETWORK，
 * Android 16 为 NEARBY_WIFI_DEVICES，更低版本无需申请，返回空列表。
 *
 * @param sdkInt 当前系统 API 级别
 * @return 需要申请的运行时权限列表；无需申请时返回空列表
 * @author Joker.X
 */
fun PermissionHealthItemId.runtimePermissions(sdkInt: Int): List<String> = when (this) {
    PermissionHealthItemId.CALENDAR_READ -> listOf(PERMISSION_READ_CALENDAR)
    PermissionHealthItemId.CALENDAR_WRITE -> listOf(PERMISSION_WRITE_CALENDAR)

    PermissionHealthItemId.LOCATION -> listOf(
        PERMISSION_FINE_LOCATION,
        PERMISSION_COARSE_LOCATION,
    )

    PermissionHealthItemId.LOCAL_NETWORK -> when {
        sdkInt >= LOCAL_NETWORK_PERMISSION_API -> listOf(PERMISSION_LOCAL_NETWORK)
        sdkInt >= NEARBY_WIFI_DEVICES_API -> listOf(PERMISSION_NEARBY_WIFI_DEVICES)
        else -> emptyList()
    }

    PermissionHealthItemId.DND,
    PermissionHealthItemId.USAGE_ACCESS,
    PermissionHealthItemId.NOTIFICATION_LISTENER,
    PermissionHealthItemId.BACKGROUND_RUNNING,
    -> emptyList()
}

/**
 * 计算权限项的引导动作。
 *
 * 运行时权限走系统授权弹窗，特殊权限跳转对应系统设置页；已就绪的权限项不再引导。
 * 位置权限的前台受限与系统定位服务关闭分别落到应用详情页与定位服务开关。
 *
 * @param sdkInt 当前系统 API 级别
 * @return 权限项引导动作
 * @author Joker.X
 */
fun PermissionHealthItem.action(sdkInt: Int): PermissionHealthAction = when (status) {
    PermissionStatus.AVAILABLE -> PermissionHealthAction.Idle
    PermissionStatus.MISSING -> when (id) {
        PermissionHealthItemId.CALENDAR_READ,
        PermissionHealthItemId.CALENDAR_WRITE,
        PermissionHealthItemId.LOCATION,
        PermissionHealthItemId.LOCAL_NETWORK,
        // 低版本系统没有对应运行时权限时不发起空申请。
        -> id.runtimePermissions(sdkInt)
            .takeIf { permissions -> permissions.isNotEmpty() }
            ?.let { permissions -> PermissionHealthAction.RequestPermissions(permissions) }
            ?: PermissionHealthAction.Idle

        PermissionHealthItemId.DND -> PermissionHealthAction.OpenSettings(
            PermissionSettingsTarget.NOTIFICATION_POLICY_ACCESS,
        )

        PermissionHealthItemId.USAGE_ACCESS -> PermissionHealthAction.OpenSettings(
            PermissionSettingsTarget.USAGE_ACCESS,
        )

        PermissionHealthItemId.NOTIFICATION_LISTENER -> PermissionHealthAction.OpenSettings(
            PermissionSettingsTarget.NOTIFICATION_LISTENER_ACCESS,
        )

        PermissionHealthItemId.BACKGROUND_RUNNING -> PermissionHealthAction.OpenSettings(
            PermissionSettingsTarget.BATTERY_OPTIMIZATION,
        )
    }

    // 位置权限仅前台授权时，需要到应用详情页改为允许后台读取。
    PermissionStatus.WARNING -> if (id == PermissionHealthItemId.LOCATION) {
        PermissionHealthAction.OpenSettings(PermissionSettingsTarget.APP_DETAILS)
    } else {
        PermissionHealthAction.Idle
    }

    // 系统定位服务关闭时，只能由用户在系统定位开关处重新打开。
    PermissionStatus.DISABLED -> if (id == PermissionHealthItemId.LOCATION) {
        PermissionHealthAction.OpenSettings(PermissionSettingsTarget.LOCATION_SOURCE)
    } else {
        PermissionHealthAction.Idle
    }
}

/**
 * 将系统拒绝结果映射回发起申请的权限项。任一前台位置权限已授权即满足定位需求。
 *
 * @param grants 本轮系统授权结果，取消请求时可能为空
 * @param sdkInt 当前系统 API 级别
 * @return 需要补授权的权限项，已满足或未返回结果时为空
 */
internal fun deniedRuntimeItem(grants: Map<String, Boolean>, sdkInt: Int): PermissionHealthItemId? =
    PermissionHealthItemId.entries.firstOrNull { item ->
        val permissions = item.runtimePermissions(sdkInt)
        permissions.any { grants[it] == false } && permissions.none { grants[it] == true }
    }

/**
 * 使用实际申请的系统权限名称，便于在应用详情中定位对应开关。
 * @param sdkInt 当前系统 API 级别
 * @return 权限中心及拒绝提示共用的名称资源
 */
@StringRes
internal fun PermissionHealthItemId.settingsTitle(sdkInt: Int): Int =
    if (this == PermissionHealthItemId.LOCAL_NETWORK && PERMISSION_NEARBY_WIFI_DEVICES in runtimePermissions(sdkInt)) {
        R.string.impl_permission_nearby_devices
    } else {
        titleResId
    }
