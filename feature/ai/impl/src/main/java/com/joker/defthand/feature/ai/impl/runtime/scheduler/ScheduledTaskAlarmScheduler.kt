package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 单一主闹钟调度器。
 *
 * 始终只向系统 AlarmManager 注册最近一个即将到期的任务时间点，避免多任务同时占用唤醒配额。
 * 进程被杀或重启后由闹钟冷启动或系统广播重新对账；精确闹钟未授权时降级为非精确唤醒，不绕过授权。
 */
@Singleton
internal class ScheduledTaskAlarmScheduler @Inject constructor(
    private val repository: ScheduledTaskRepository,
) : ScheduledTaskAlarmSync {
    /** 重算下次触发并注册或取消唯一主闹钟。 */
    override suspend fun syncNextAlarm(nowMs: Long) {
        val context = com.joker.defthand.core.foundation.context.AppRuntimeContext.applicationOrNull ?: return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val nextTask = repository.nextEnabledTask()
        val pendingIntent = buildAlarmPendingIntent(context)
        val scheduledAt = nextTask?.nextRunAt
        if (scheduledAt == null) {
            runCatching { alarmManager.cancel(pendingIntent) }
            return
        }
        // 刚过期的时间点立即触发，避免系统拒绝过去时刻导致任务永久停滞
        val triggerAt = maxOf(scheduledAt, nowMs + MIN_FUTURITY_MS)
        val canExact = runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (security: SecurityException) {
            // 精确闹钟权限可能在并发瞬间被撤销，降级为非精确唤醒
            AppLogger.e("定时任务精确闹钟未授权，降级为非精确唤醒", security)
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent) }
        } catch (failure: RuntimeException) {
            AppLogger.e("定时任务闹钟同步失败", failure)
        }
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ScheduledTaskActionReceiver::class.java).apply {
            action = ScheduledTaskActionReceiver.ACTION_ALARM_FIRE
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        /** 请求码固定，确保始终覆盖同一个 PendingIntent。 */
        private const val REQUEST_CODE = 20401
        /** 系统闹钟最小提前量。 */
        private const val MIN_FUTURITY_MS = 5_000L
    }
}
