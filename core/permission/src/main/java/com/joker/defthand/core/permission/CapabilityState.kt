package com.joker.defthand.core.permission

import android.content.pm.PackageManager
import android.content.Context
import android.os.Process
import android.os.Build
import android.app.NotificationManager
import android.app.AppOpsManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.joker.defthand.core.accessibility.A11yPresence
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** 悬浮窗与通知权限无法监听变化，观察流按固定间隔兜底重查。 */
private val CAPABILITY_POLL_INTERVAL = 700.milliseconds

/**
 * 能力授权状态的唯一真源。
 *
 * 无障碍与高级权限有可观察的状态流，悬浮窗与通知只能即时查询系统；
 * 模式校验与权限弹层都通过本对象取值，不各自探测系统权限。
 *
 * @author Joker.X
 */
object CapabilityState {

    /**
     * 即时查询单个能力是否已就绪。
     *
     * @param capability 目标能力
     * @return 已就绪时返回 true
     * @author Joker.X
     */
    fun isGranted(capability: Capability): Boolean = when (capability) {
        Capability.MICROPHONE -> AppRuntimeContext.applicationOrNull
            ?.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        Capability.A11Y -> A11yPresence.running.value
        Capability.PRIVILEGE -> PrivilegeState.uiState.value.privilegedExecution
        Capability.ROOT -> PrivilegeState.uiState.value.rootExecution
        Capability.USAGE, Capability.LISTENER, Capability.LOCATION, Capability.CALENDAR_READ, Capability.CALENDAR_WRITE, Capability.DND ->
            AppRuntimeContext.applicationOrNull?.let { systemGranted(it, capability) } == true
        // 悬浮窗与通知权限依赖进程级上下文；设计期预览没有 Application 生命周期，按未授权处理。
        Capability.OVERLAY -> AppRuntimeContext.applicationOrNull
            ?.let { Settings.canDrawOverlays(it) } == true
        // 尚未创建的渠道没有被用户关闭，服务首次启动时负责创建。
        Capability.RULE_STATUS_NOTIFICATION -> isGranted(Capability.NOTIFY) &&
            AppRuntimeContext.applicationOrNull?.getSystemService(NotificationManager::class.java)?.let {
                it.getNotificationChannel(RULE_STATUS_CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
            } == true
        Capability.NOTIFY -> AppRuntimeContext.applicationOrNull
            ?.let { NotificationManagerCompat.from(it).areNotificationsEnabled() } == true
        // 应用列表没有可直接查询的系统开关：部分 ROM 会静默只返回极少量应用，
        // 因此以枚举结果是否被限制为判定依据，与页面引导共用同一份状态。
        Capability.APP_LIST -> !AppInfoRepository.appListRestrictedFlow.value
    }

    /**
     * 判断模式所需的必须能力是否全部就绪。
     *
     * @param mode 模式
     * @return 全部必须能力就绪时返回 true
     * @author Joker.X
     */
    fun isReady(mode: PermissionMode): Boolean = snapshot(mode.required).isReady(mode.required)

    /**
     * 统一读取系统授权，定位只需前台粗略或精确位置之一。
     * @param context 应用上下文
     * @param capability 系统能力
     * @return 已授予对应权限时为 true
     */
    fun systemGranted(context: Context, capability: Capability): Boolean = when (capability) {
        Capability.USAGE -> hasUsageAccess(context)
        Capability.LISTENER -> NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        Capability.DND -> context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        Capability.LOCATION -> context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED || context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        Capability.CALENDAR_READ -> context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        Capability.CALENDAR_WRITE -> context.checkSelfPermission(android.Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        else -> isGranted(capability)
    }

    /**
     * 通过系统操作记录查询应用使用情况访问权。
     * @param context 应用上下文
     * @return 当前应用获准读取时为 true
     */
    @Suppress("DEPRECATION")
    private fun hasUsageAccess(context: Context): Boolean {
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

    /**
     * 即时判定一组能力的授权结果。
     *
     * @param capabilities 待判定的能力集合
     * @return 授权结果快照
     * @author Joker.X
     */
    fun snapshot(capabilities: Collection<Capability>): CapabilityGrants =
        CapabilityGrants(capabilities.distinct().associateWith { isGranted(it) })

    /**
     * 持续观察一组能力的授权结果。
     *
     * 无障碍与高级权限的状态流变化会立即触发重判；应用列表受限与否由枚举结果决定，
     * 授权后重新枚举即会翻转；悬浮窗与通知权限不可监听，由固定间隔轮询兜底。
     * 相同结果会被去重，订阅方只在授权状态真正变化时收到通知。
     *
     * @param capabilities 待观察的能力集合
     * @return 授权结果快照流
     * @author Joker.X
     */
    fun observe(capabilities: Collection<Capability>): Flow<CapabilityGrants> {
        if (capabilities.isEmpty()) return flowOf(CapabilityGrants.Empty)
        // 有事件源的能力无需在后台定时轮询。
        val requiresPolling = capabilities.any {
            it != Capability.A11Y && it != Capability.PRIVILEGE && it != Capability.ROOT && it != Capability.APP_LIST
        }
        val ticker = if (!requiresPolling) flowOf(Unit) else flow {
            while (true) {
                emit(Unit)
                delay(CAPABILITY_POLL_INTERVAL)
            }
        }
        return combine(
            A11yPresence.running,
            PrivilegeState.uiState.executionChanges(),
            // 应用列表受限与否由枚举结果决定，授权后重新枚举即会翻转，需要即时反映到弹层；
            // StateFlow 自身已去重，不再叠加 distinctUntilChanged。
            AppInfoRepository.appListRestrictedFlow,
            ticker,
        ) { _, _, _, _ -> snapshot(capabilities) }.distinctUntilChanged()
    }
}

/**
 * 观察执行资格，断开过程中连接标识和服务身份可能保持不变。
 * @receiver 高级权限状态流
 * @return 高级执行与 Root 执行资格发生变化时的状态对
 */
internal fun Flow<PrivilegeUiState>.executionChanges(): Flow<Pair<Boolean, Boolean>> =
    map { it.privilegedExecution to it.rootExecution }.distinctUntilChanged()
