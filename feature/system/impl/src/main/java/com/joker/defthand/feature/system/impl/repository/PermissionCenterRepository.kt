package com.joker.defthand.feature.system.impl.repository

import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.system.impl.model.LocalNetworkAccess
import com.joker.defthand.feature.system.impl.model.LocationAccess
import com.joker.defthand.feature.system.impl.model.PERMISSION_BACKGROUND_LOCATION
import com.joker.defthand.feature.system.impl.model.PermissionCenterSnapshot
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.runtimePermissions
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
 * 授权检查复用 [CapabilityState]，本仓库补充后台运行、局域网及系统定位服务状态。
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
        calendarReadGranted = CapabilityState.systemGranted(context, Capability.CALENDAR_READ),
        calendarWriteGranted = CapabilityState.systemGranted(context, Capability.CALENDAR_WRITE),
        dndGranted = CapabilityState.systemGranted(context, Capability.DND),
        location = locationAccess(),
        notificationListenerGranted = CapabilityState.systemGranted(context, Capability.LISTENER),
        usageAccessGranted = CapabilityState.systemGranted(context, Capability.USAGE),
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
     * 检测位置权限与系统定位服务的组合状态。
     *
     * @return 位置访问状态
     * @author Joker.X
     */
    private fun locationAccess(): LocationAccess {
        // 粗略与精确定位任一授予即可读取最近一次位置。
        val foregroundGranted = CapabilityState.systemGranted(context, Capability.LOCATION)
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
}
