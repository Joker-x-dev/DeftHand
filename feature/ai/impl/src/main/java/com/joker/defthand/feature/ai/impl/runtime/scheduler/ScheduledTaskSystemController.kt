package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.content.Context
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 定时任务系统控制器。
 *
 * 汇总应用启动与系统广播需要的入口：初始化通知渠道、重启后对账残留运行与触发时间、重新注册主闹钟。
 */
@Singleton
class ScheduledTaskSystemController @Inject constructor(
    private val repository: ScheduledTaskRepository,
    private val alarmSync: ScheduledTaskAlarmSync,
) {
    /** 初始化通知渠道。 */
    fun ensureChannels(context: Context) = ScheduledTaskNotifications.ensureChannels(context)

    /**
     * 进程重启或时间变化后对账任务。
     *
     * @param nowMs 当前时刻
     * @param recomputeAllSchedules 是否按新的时间基准重算全部已启用任务的触发时间
     */
    suspend fun reconcile(nowMs: Long, recomputeAllSchedules: Boolean) {
        repository.reconcileAfterRestartOrClockChange(
            nowMs = nowMs,
            recomputeAllSchedules = recomputeAllSchedules,
            rescheduleAlarm = true,
        )
    }

    /** 重新注册唯一主闹钟。 */
    suspend fun resyncAlarm(nowMs: Long) {
        alarmSync.syncNextAlarm(nowMs)
    }
}

/**
 * 应用入口的定时任务初始化器。
 *
 * 在应用启动后创建通知渠道，并在后台对账上次进程残留的运行中状态与唯一主闹钟。
 */
@Singleton
class ScheduledTaskBootstrapper @Inject constructor(
    private val controller: ScheduledTaskSystemController,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {
    /** 执行通知渠道初始化，并在应用作用域内完成后台对账。 */
    fun initialize(context: Context) {
        controller.ensureChannels(context)
        applicationScope.launch {
            runCatching { controller.reconcile(System.currentTimeMillis(), recomputeAllSchedules = false) }
        }
    }
}
