package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** 定时任务通知的 Android 实现，委托给通知构建器。 */
@Singleton
internal class AndroidScheduledTaskNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ScheduledTaskNotifier {
    override fun notifyResult(task: ScheduledTask, run: com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun, summary: String): Boolean =
        ScheduledTaskNotifications.notifyResult(context, task, run, summary)

    override fun notifyFailureOrAutoDisabled(task: ScheduledTask, reason: String, autoDisabled: Boolean): Boolean =
        ScheduledTaskNotifications.notifyFailureOrAutoDisabled(context, task, reason, autoDisabled)

    override fun notifyGuiReadyForUser(task: ScheduledTask, reason: String): Boolean =
        ScheduledTaskNotifications.notifyGuiReadyForUser(context, task, reason)

    override fun clearProgress(runId: String) = ScheduledTaskNotifications.clearProgress(context, runId)
}

/**
 * 定时任务平台副作用实现：锁屏检测、有界唤醒锁与前台执行服务租约。
 *
 * 持有 WakeLock 的时长以任务超时加收尾余量为上限，运行结束立即释放；
 * 前台服务启动被系统拒绝时返回失败，由调用方记录跳过并提示用户检查权限。
 */
@Singleton
internal class AndroidScheduledTaskPlatformEffects @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ScheduledTaskPlatformEffects {

    /** 进行中的唤醒锁，按运行标识登记以便释放。 */
    private val wakeLocks = java.util.concurrent.ConcurrentHashMap<String, PowerManager.WakeLock>()

    /** 已获取前台租约的运行标识。 */
    private val activeLeases = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    override fun isDeviceLocked(): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return false
        return keyguard.isKeyguardLocked
    }

    override suspend fun acquireRunLease(task: ScheduledTask, runId: String, startedAt: Long): Boolean {
        val timeoutMs = task.timeoutSeconds.coerceIn(1, ScheduledTask.MAX_TIMEOUT_SECONDS) * 1000L
        val power = context.getSystemService(PowerManager::class.java)
        if (power != null) {
            runCatching {
                val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "defthand:scheduled:" + task.id)
                lock.setReferenceCounted(false)
                lock.acquire(timeoutMs + WAKE_LOCK_SLACK_MS)
                wakeLocks[runId] = lock
            }.onFailure { failure -> AppLogger.e("定时任务唤醒锁获取失败", failure) }
        }
        val intent = ScheduledTaskExecutionService.startIntent(
            context = context,
            taskId = task.id,
            taskName = task.name,
            runId = runId,
            startedAt = startedAt,
            showProgress = task.showRunningNotification,
        )
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            activeLeases.add(runId)
            true
        } catch (failure: RuntimeException) {
            AppLogger.e("定时任务前台执行服务启动被拒绝", failure)
            releaseWakeLock(runId)
            false
        }
    }

    override suspend fun releaseRunLease(task: ScheduledTask, runId: String) {
        releaseWakeLock(runId)
        if (activeLeases.remove(runId)) {
            val intent = Intent(context, ScheduledTaskExecutionService::class.java).apply {
                action = ScheduledTaskExecutionService.ACTION_STOP_LEASE
                putExtra(ScheduledTaskExecutionService.EXTRA_RUN_ID, runId)
            }
            // 仅移除本次运行的进度通知，由服务在所有运行结束后自行退出，避免停止其他运行的前台租约
            runCatching { context.startService(intent) }
                .onFailure { failure -> AppLogger.e("定时任务释放租约通知发送失败", failure) }
        }
    }

    private fun releaseWakeLock(runId: String) {
        val lock = wakeLocks.remove(runId) ?: return
        runCatching { if (lock.isHeld) lock.release() }
    }

    private companion object {
        /** 唤醒锁在任务超时之外的收尾余量。 */
        const val WAKE_LOCK_SLACK_MS = 30_000L
    }
}
