package com.joker.defthand.feature.system.impl.repository

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.system.impl.model.LocalNetworkAccess
import com.joker.defthand.feature.system.impl.model.LocationAccess
import com.joker.defthand.feature.system.impl.model.PERMISSION_BACKGROUND_LOCATION
import com.joker.defthand.feature.system.impl.model.PERMISSION_COARSE_LOCATION
import com.joker.defthand.feature.system.impl.model.PERMISSION_FINE_LOCATION
import com.joker.defthand.feature.system.impl.model.PERMISSION_READ_CALENDAR
import com.joker.defthand.feature.system.impl.model.PERMISSION_WRITE_CALENDAR
import com.joker.defthand.feature.system.impl.model.PermissionCenterSnapshot
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.runtimePermissions
import com.joker.defthand.feature.system.impl.service.NotificationAccessService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** 权限状态没有系统变化通知，观察流按固定间隔重新检测。 */
private const val PERMISSION_POLL_INTERVAL_MILLIS = 700L

/**
 * 权限中心检测仓库。
 *
 * 应用列表、悬浮窗与通知复用 [CapabilityState] 的既有判定，其余七项在本仓库内按
 * 各自系统接口检测，保证权限中心的展示与真实授权状态一致。
 * 悬浮窗、通知与系统设置类权限都没有可订阅的变化通知，观察流以固定间隔轮询兜底。
 *
 * @param context 应用上下文
 * @author Joker.X
 */
@Singleton
internal class PermissionCenterRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {

    /**
     * 立即检测全部权限项。
     *
     * @return 权限检测结果快照
     * @author Joker.X
     */
    fun snapshot(): PermissionCenterSnapshot = PermissionCenterSnapshot(
        appListGranted = CapabilityState.isGranted(Capability.APP_LIST),
        overlayGranted = CapabilityState.isGranted(Capability.OVERLAY),
        notifyGranted = CapabilityState.isGranted(Capability.NOTIFY),
        backgroundRunningGranted = isIgnoringBatteryOptimizations(),
        localNetwork = localNetworkAccess(),
        calendarGranted = hasPermission(PERMISSION_READ_CALENDAR) &&
                hasPermission(PERMISSION_WRITE_CALENDAR),
        dndGranted = isNotificationPolicyAccessGranted(),
        location = locationAccess(),
        notificationListenerGranted = isNotificationListenerGranted(),
        usageAccessGranted = hasUsageAccess(),
    )

    /**
     * 持续观察权限检测结果。
     *
     * 应用列表授权后需要重新枚举才会翻转，因此与轮询流合并，使授权结果立即反映到页面。
     *
     * @return 权限检测结果流
     * @author Joker.X
     */
    fun observe(): Flow<PermissionCenterSnapshot> = combine(
        AppInfoRepository.appListRestrictedFlow,
        permissionPollTicker(),
    ) { _, _ -> snapshot() }.distinctUntilChanged()

    /**
     * 构造按固定间隔触发重新检测的轮询流。
     *
     * @return 每次发射代表一次重新检测时机
     * @author Joker.X
     */
    private fun permissionPollTicker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(PERMISSION_POLL_INTERVAL_MILLIS)
        }
    }

    /**
     * 查询单个运行时权限的授予结果。
     *
     * @param permission 待查询的权限名
     * @return 已授予时返回 true
     * @author Joker.X
     */
    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * 查询本应用是否已被排除在电池优化之外。
     *
     * @return 已忽略电池优化时返回 true
     * @author Joker.X
     */
    private fun isIgnoringBatteryOptimizations(): Boolean =
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true

    /**
     * 检测本地网络访问状态。
     *
     * 低版本系统没有本地网络权限，按无需授权处理。
     *
     * @return 本地网络访问状态
     * @author Joker.X
     */
    private fun localNetworkAccess(): LocalNetworkAccess {
        val permissions = PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(Build.VERSION.SDK_INT)
        if (permissions.isEmpty()) return LocalNetworkAccess.NOT_REQUIRED
        return if (permissions.all(::hasPermission)) {
            LocalNetworkAccess.GRANTED
        } else {
            LocalNetworkAccess.DENIED
        }
    }

    /**
     * 查询勿扰访问授权结果。
     *
     * @return 已授权时返回 true
     * @author Joker.X
     */
    private fun isNotificationPolicyAccessGranted(): Boolean =
        context.getSystemService(NotificationManager::class.java)
            ?.isNotificationPolicyAccessGranted == true

    /**
     * 检测位置权限与系统定位服务的组合状态。
     *
     * @return 位置访问状态
     * @author Joker.X
     */
    private fun locationAccess(): LocationAccess {
        // 粗略与精确定位任一授予即可读取最近一次位置。
        val foregroundGranted = hasPermission(PERMISSION_COARSE_LOCATION) ||
                hasPermission(PERMISSION_FINE_LOCATION)
        if (!foregroundGranted) return LocationAccess.DENIED
        if (!hasPermission(PERMISSION_BACKGROUND_LOCATION)) {
            return LocationAccess.FOREGROUND_ONLY
        }
        val manager = context.getSystemService(LocationManager::class.java) ?: return LocationAccess.DISABLED
        return if (LocationManagerCompat.isLocationEnabled(manager)) {
            LocationAccess.AVAILABLE
        } else {
            LocationAccess.DISABLED
        }
    }

    /**
     * 查询通知使用权授权结果。
     *
     * @return 已授权时返回 true
     * @author Joker.X
     */
    private fun isNotificationListenerGranted(): Boolean {
        // Android 8.1 之前没有按组件查询的接口，退回已启用监听器包名集合判定。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.isNotificationListenerAccessGranted(
            ComponentName(context, NotificationAccessService::class.java),
        )
    }

    /**
     * 查询使用情况访问授权结果。
     *
     * 该权限没有权限位可查询，只能按 AppOps 记录判定；Android 10 起提供不带记录副作用的检查接口，
     * 更低版本只有旧接口，两条分支都不带归属标签，因此统一使用三参数形式。
     *
     * @return 已授权时返回 true
     * @author Joker.X
     */
    @Suppress("DEPRECATION")
    private fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
