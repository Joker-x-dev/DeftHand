package com.joker.defthand.feature.ai.impl.state

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.joker.defthand.core.foundation.util.log.AppLogger

/**
 * 定时任务运行所需的后台环境快照。
 *
 * 仅记录当前授权与开关状态，不主动申请权限。
 */
data class ScheduledTaskHealthSnapshot(
    /** 应用是否已不受电池优化限制。 */
    val batteryUnrestricted: Boolean = true,
    /** 是否允许按计划时刻精确触发闹钟。 */
    val exactAlarmAllowed: Boolean = true,
    /** 应用通知开关是否开启。 */
    val notificationsEnabled: Boolean = true,
) {
    /** 是否仍有需要用户处理的限制。 */
    val hasIssues: Boolean get() = !batteryUnrestricted || !exactAlarmAllowed || !notificationsEnabled
}

/**
 * 后台执行环境的读取与系统设置入口。
 *
 * 权限只展示当前结果并提供跳转入口，由用户在系统设置页自行决定是否授权。
 */
object ScheduledTaskHealth {
    /**
     * 读取当前后台执行环境快照。
     *
     * @param context 应用上下文
     * @return 电池优化、精确闹钟与通知开关的当前状态
     */
    fun snapshot(context: Context): ScheduledTaskHealthSnapshot {
        val power = context.getSystemService(PowerManager::class.java)
        val battery = power?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        // 精确闹钟授权判定只在 Android 12 及以上存在，旧版本不受该限制
        val exact = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            context.getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else {
            true
        }
        val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
        return ScheduledTaskHealthSnapshot(battery, exact, notifications)
    }

    /**
     * 打开电池优化设置页，供用户将应用设为不受限制。
     *
     * @param context 应用上下文
     */
    fun openBatterySettings(context: Context) {
        launch(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    /**
     * 打开本应用的精确闹钟授权设置页。
     *
     * @param context 应用上下文
     */
    fun openExactAlarmSettings(context: Context) {
        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:" + context.packageName)
            }
        } else {
            // 旧版本没有精确闹钟授权页，改为打开本应用详情页
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:" + context.packageName)
            }
        }
        launch(context, intent)
    }

    /**
     * 打开本应用的通知设置页。
     *
     * @param context 应用上下文
     */
    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        launch(context, intent)
    }

    /** 以新任务方式拉起系统设置页，失败只记录日志，不阻断页面操作。 */
    private fun launch(context: Context, intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { failure -> AppLogger.e("定时任务系统设置页打开失败", failure) }
    }
}