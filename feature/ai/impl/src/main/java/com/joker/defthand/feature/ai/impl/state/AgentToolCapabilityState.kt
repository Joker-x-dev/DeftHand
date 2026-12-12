package com.joker.defthand.feature.ai.impl.state

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 工具页面设备能力状态。
 *
 * 汇总 Root、无障碍与各项系统授权的当前结果，供工具列表页判断「当前设备」可用范围并展示能力提示。
 * Root 与无障碍订阅全局状态，系统授权没有变化通知，因此在页面回到前台或切换标签时主动刷新。
 *
 * 检测只读取授权结果，不主动申请授权；权限中心负责授权流程，本状态只把缺失能力映射到对应入口。
 *
 * @param context 应用上下文
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AgentToolCapabilityState @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 手动刷新信号，用于重新检测没有系统变化通知的授权。 */
    private val refreshSignal = MutableStateFlow(0)

    /** 设备能力快照可变状态源。 */
    private val _capabilities = MutableStateFlow(snapshot())

    /** 对外暴露的设备能力快照。 */
    val capabilities: StateFlow<AgentToolCapabilities> = _capabilities.asStateFlow()

    init {
        // Root 与无障碍由全局状态驱动；系统授权只能按刷新信号重新检测。
        applicationScope.launch {
            combine(
                PrivilegeState.uiState,
                A11yPresence.running,
                refreshSignal,
            ) { _, _, _ -> snapshot() }.collect { snapshot -> _capabilities.value = snapshot }
        }
    }

    /** 重新检测系统授权。 */
    fun refresh() {
        refreshSignal.update { value -> value + 1 }
    }

    /**
     * 读取当前设备能力快照。
     *
     * @return 设备能力快照
     * @author Joker.X
     */
    private fun snapshot(): AgentToolCapabilities {
        val privilege = PrivilegeState.uiState.value
        return AgentToolCapabilities(
            rootAvailable = privilege.rootAvailable,
            accessibilityAvailable = A11yPresence.running.value,
            notificationsAllowed = isNotificationListenerGranted(),
            usageAllowed = hasUsageAccess(),
            locationAllowed = hasPermission(PERMISSION_FINE_LOCATION) ||
                hasPermission(PERMISSION_COARSE_LOCATION),
            calendarReadable = hasPermission(PERMISSION_READ_CALENDAR),
            calendarWritable = hasPermission(PERMISSION_WRITE_CALENDAR),
            flashlightAvailable = hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH),
            hotspotAvailable = true,
            nfcAvailable = hasSystemFeature(PackageManager.FEATURE_NFC),
            nightLightAvailable = true,
        )
    }

    /**
     * 查询运行时权限的授予结果。
     *
     * @param permission 权限名
     * @return 已授予时为 true
     * @author Joker.X
     */
    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * 查询通知使用权是否已授予。
     *
     * @return 本应用在已启用的通知监听器集合中时为 true
     * @author Joker.X
     */
    private fun isNotificationListenerGranted(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /**
     * 查询应用使用情况访问权限是否已授予。
     *
     * @return 系统应用操作记录允许读取使用情况时为 true
     * @author Joker.X
     */
    private fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * 查询设备是否具备指定系统特性。
     *
     * @param feature 系统特性名
     * @return 具备时为 true
     * @author Joker.X
     */
    private fun hasSystemFeature(feature: String): Boolean =
        context.packageManager.hasSystemFeature(feature)

    private companion object {

        /** 精确定位权限。 */
        const val PERMISSION_FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"

        /** 粗略定位权限。 */
        const val PERMISSION_COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"

        /** 读取日历权限。 */
        const val PERMISSION_READ_CALENDAR = "android.permission.READ_CALENDAR"

        /** 写入日历权限。 */
        const val PERMISSION_WRITE_CALENDAR = "android.permission.WRITE_CALENDAR"
    }
}
