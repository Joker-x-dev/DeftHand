package com.joker.defthand.feature.ai.impl.state

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.joker.defthand.core.foundation.util.log.AppLogger

/** 定时任务列表页面阶段。 */
sealed interface ScheduledTasksUiState {
    /** 首帧加载中。 */
    data object Loading : ScheduledTasksUiState

    /** 已读取到任务集合，可能为空。 */
    data object Success : ScheduledTasksUiState

    /** 读取任务集合失败。 */
    data object Error : ScheduledTasksUiState
}

/** 定时任务详情页面阶段。 */
sealed interface ScheduledTaskDetailUiState {
    /** 加载中。 */
    data object Loading : ScheduledTaskDetailUiState

    /** 任务存在。 */
    data object Success : ScheduledTaskDetailUiState

    /** 任务不存在或已被删除。 */
    data object NotFound : ScheduledTaskDetailUiState
}

/** 定时任务编辑页面阶段。 */
sealed interface ScheduledTaskEditorUiState {
    /** 读取任务或套用模板中。 */
    data object Loading : ScheduledTaskEditorUiState

    /** 草稿可编辑。 */
    data object Ready : ScheduledTaskEditorUiState

    /** 待编辑的任务已不存在。 */
    data object NotFound : ScheduledTaskEditorUiState
}

/**
 * 定时任务运行所需的后台环境快照。
 *
 * 仅记录当前授权与开关状态，不主动申请权限。
 */
data class ScheduledTaskHealthSnapshot(
    val batteryUnrestricted: Boolean = true,
    val exactAlarmAllowed: Boolean = true,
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
    /** 读取当前后台执行环境快照。 */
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

    /** 打开电池优化设置页，供用户将应用设为不受限制。 */
    fun openBatterySettings(context: Context) {
        launch(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    /** 打开本应用的精确闹钟授权设置页。 */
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

    /** 打开本应用的通知设置页。 */
    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        launch(context, intent)
    }

    private fun launch(context: Context, intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { failure -> AppLogger.e("定时任务系统设置页打开失败", failure) }
    }
}

/** 定时任务编辑页的模型下拉项。 */
data class ScheduledTaskModelOption(
    val id: String,
    val label: String,
)

/** 定时任务编辑器保存前的结果。 */
sealed interface ScheduledTaskEditorSaveResult {
    /** 已保存。 */
    data object Saved : ScheduledTaskEditorSaveResult

    /** 校验或写入失败，消息可直接展示。 */
    data class Invalid(val message: String) : ScheduledTaskEditorSaveResult
}
