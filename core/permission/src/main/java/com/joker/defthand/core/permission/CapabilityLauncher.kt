package com.joker.defthand.core.permission

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.launch

/**
 * 能力开通动作分发。
 *
 * 按能力类型触发对应的系统授权或应用内引导：无障碍在持有「写入安全设置」时静默开启，
 * 否则跳系统设置手动开启；高级权限进入独立引导页；悬浮窗跳授权页；
 * 通知与应用列表发起动态申请。
 *
 * @author Joker.X
 */
object CapabilityLauncher {

    /**
     * 触发单个能力的开通流程。
     *
     * @param context 用于跳转系统页面或发起动态申请的上下文（需为 Activity）
     * @param capability 目标能力
     * @author Joker.X
     */
    fun launch(context: Context, capability: Capability) {
        when (capability) {
            Capability.A11Y -> launchA11y()
            Capability.PRIVILEGE -> SystemEntry.toPrivilegeService()
            Capability.OVERLAY -> launchOverlay(context)
            Capability.NOTIFY -> launchNotify(context)
            Capability.APP_LIST -> launchAppList(context)
        }
    }

    /**
     * 开通无障碍：持有写入安全设置时静默开启，否则跳系统无障碍设置。
     *
     * @author Joker.X
     */
    private fun launchA11y() {
        if (A11yServiceController.isWriteSecureSettingsGranted()) {
            appScope.launch {
                // 用户主动开通：已登记但未连接时重启一次，避免开关卡在连接中导致点击无效果
                if (!A11yServiceController.startService() && A11yServiceController.isServiceEnabled()) {
                    A11yServiceController.restartService()
                }
            }
        } else {
            A11yServiceController.openAccessibilitySettings()
        }
    }

    /**
     * 跳转「显示在其他应用上层」授权页。
     *
     * @param context 上下文
     * @author Joker.X
     */
    private fun launchOverlay(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLogger.d("打开悬浮窗设置失败", it) }
    }

    /**
     * 开通通知：Android 13 及以上发起动态申请，被永久拒绝时框架引导到应用设置；
     * 更低版本直接跳应用通知设置。
     *
     * @param context 上下文
     * @author Joker.X
     */
    private fun launchNotify(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimePermission.requestNotification(context)
            return
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLogger.d("打开通知设置失败", it) }
    }

    /**
     * 开通应用列表：发起动态申请，授权后立即重新枚举。
     *
     * 必须重新枚举：应用列表权限没有可直接查询的系统开关，受限与否由枚举结果判定，
     * 授权后不刷新的话判定仍停留在「受限」，权限弹层不会自动放行。
     *
     * @param context 上下文
     * @author Joker.X
     */
    private fun launchAppList(context: Context) {
        RuntimePermission.requestInstalledApps(context) { granted ->
            if (granted) AppInfoRepository.requestRefresh()
        }
    }
}
