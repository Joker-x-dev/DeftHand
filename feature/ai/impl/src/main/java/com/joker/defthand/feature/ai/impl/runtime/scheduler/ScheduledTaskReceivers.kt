package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 定时任务系统入口，供广播接收器解析应用级组件。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ScheduledTaskEntryPoint {
    /** 获取运行编排。 */
    fun scheduledTaskRunner(): ScheduledTaskRunner

    /** 获取系统控制器。 */
    fun scheduledTaskSystemController(): ScheduledTaskSystemController
}

/**
 * 定时任务动作广播接收器。
 *
 * 处理系统闹钟触发、通知上的立即执行与停止操作。广播需在系统限制时间内返回，
 * 因此使用 goAsync 将实际工作转入应用级协程，并在工作结束后归还广播。
 */
class ScheduledTaskActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pending = goAsync()
        val application = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val entry = EntryPointAccessors.fromApplication(application, ScheduledTaskEntryPoint::class.java)
                when (action) {
                    ACTION_ALARM_FIRE -> entry.scheduledTaskRunner().onAlarmFired(System.currentTimeMillis())
                    ACTION_RUN_TASK_NOW -> {
                        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
                        if (taskId.isNotBlank()) entry.scheduledTaskRunner().requestRunNow(taskId)
                    }
                    ACTION_STOP_TASK -> {
                        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
                        if (taskId.isNotBlank()) entry.scheduledTaskRunner().cancelRunningTask(taskId)
                    }
                    else -> Unit
                }
            } catch (failure: Throwable) {
                AppLogger.e("定时任务广播处理失败", action, failure)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** 系统闹钟到期的广播动作。 */
        const val ACTION_ALARM_FIRE = "com.joker.defthand.action.SCHEDULED_ALARM_FIRE"

        /** 通知中立即执行任务的广播动作。 */
        const val ACTION_RUN_TASK_NOW = "com.joker.defthand.action.SCHEDULED_RUN_NOW"

        /** 通知中停止任务的广播动作。 */
        const val ACTION_STOP_TASK = "com.joker.defthand.action.SCHEDULED_STOP_TASK"

        /** 任务标识附加字段。 */
        const val EXTRA_TASK_ID = "scheduled_task_id"
    }
}

/**
 * 系统状态广播接收器。
 *
 * 开机、应用升级、系统时间与时区变化、精确闹钟授权变化时对账任务：清理上次进程残留的运行中记录，
 * 时间与时区变化重算全部启用任务的触发时间，其余场景只补齐缺失的下次触发并重新注册唯一主闹钟。
 */
class ScheduledTaskSystemReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pending = goAsync()
        val application = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val entry = EntryPointAccessors.fromApplication(application, ScheduledTaskEntryPoint::class.java)
                val now = System.currentTimeMillis()
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED -> {
                        entry.scheduledTaskSystemController().reconcile(now, recomputeAllSchedules = action == Intent.ACTION_TIME_CHANGED)
                    }
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        entry.scheduledTaskSystemController().reconcile(now, recomputeAllSchedules = true)
                    }
                    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> {
                        entry.scheduledTaskSystemController().resyncAlarm(now)
                    }
                    else -> Unit
                }
            } catch (failure: Throwable) {
                AppLogger.e("定时任务系统广播处理失败", action, failure)
            } finally {
                pending.finish()
            }
        }
    }
}
