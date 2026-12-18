package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 定时任务结果、告警与运行进度的通知。
 *
 * 结果与告警使用独立通知渠道：结果通知点击后打开归档会话，告警通知点击后打开任务详情页；
 * 锁屏状态下需要物理主屏操作的任务只发送可交互提醒，由用户点按后立即执行。
 * 通知是否允许由系统通知开关决定，未授权时静默返回 false，不阻塞任务执行。
 */
internal object ScheduledTaskNotifications {
    /** 结果通知渠道。 */
    const val CHANNEL_RESULTS = "defthand_scheduled_results"
    /** 告警通知渠道。 */
    const val CHANNEL_ALERTS = "defthand_scheduled_alerts"
    /** 进度通知渠道。 */
    const val CHANNEL_PROGRESS = "defthand_scheduled_progress"

    /** 通知点击后打开归档会话的动作。 */
    const val ACTION_OPEN_SCHEDULED_RUN = "com.joker.defthand.action.OPEN_SCHEDULED_RUN"
    /** 通知点击后打开任务详情的动作。 */
    const val ACTION_OPEN_SCHEDULED_TASK = "com.joker.defthand.action.OPEN_SCHEDULED_TASK"
    /** 对话归属键附加字段。 */
    const val EXTRA_CONVERSATION_KEY = "scheduled_conversation_key"
    /** 任务标识附加字段。 */
    const val EXTRA_TASK_ID = "scheduled_task_id"

    /** 创建结果、告警与进度渠道，已存在时跳过。 */
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            android.app.NotificationChannel(
                CHANNEL_RESULTS,
                context.getString(AiImplRes.string.ai_scheduled_notification_channel_results),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(AiImplRes.string.ai_scheduled_notification_channel_results_desc)
            }
        )
        manager.createNotificationChannel(
            android.app.NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(AiImplRes.string.ai_scheduled_notification_channel_alerts),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(AiImplRes.string.ai_scheduled_notification_channel_alerts_desc)
            }
        )
        manager.createNotificationChannel(
            android.app.NotificationChannel(
                CHANNEL_PROGRESS,
                context.getString(AiImplRes.string.ai_scheduled_notification_channel_progress),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(AiImplRes.string.ai_scheduled_notification_channel_progress_desc)
                setShowBadge(false)
            }
        )
    }

    /** 发送结果通知，摘要支持展开阅读；返回是否已送达通知管理器。 */
    fun notifyResult(
        context: Context,
        task: ScheduledTask,
        run: ScheduledTaskRun,
        summaryText: String,
    ): Boolean {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val cleanSummary = summaryText.trim().ifBlank {
            context.getString(AiImplRes.string.ai_scheduled_notification_completed_fallback)
        }
        val contentIntent = buildOpenRunIntent(context, task.id, run.archiveConversationKey)
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULTS)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(task.name.ifBlank { context.getString(AiImplRes.string.ai_scheduled_title) })
            .setContentText(cleanSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanSummary.take(600)))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        return runCatching {
            manager.notify(resultNotificationId(task.id, run.id), notification)
            true
        }.getOrElse { failure ->
            AppLogger.e("定时任务结果通知发送失败", failure)
            false
        }
    }

    /** 发送失败或自动停用告警通知；自动停用时标题说明已暂停。 */
    fun notifyFailureOrAutoDisabled(
        context: Context,
        task: ScheduledTask,
        reason: String,
        autoDisabled: Boolean,
    ): Boolean {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val title = if (autoDisabled) {
            context.getString(AiImplRes.string.ai_scheduled_notification_auto_disabled_title, task.name)
        } else {
            context.getString(AiImplRes.string.ai_scheduled_notification_failed_title, task.name)
        }
        val body = reason.trim().ifBlank {
            context.getString(AiImplRes.string.ai_scheduled_notification_failed_fallback)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(400)))
            .setContentIntent(buildOpenTaskDetailIntent(context, task.id))
            .setAutoCancel(true)
            .build()
        return runCatching {
            manager.notify(alertNotificationId(task.id), notification)
            true
        }.getOrElse { failure ->
            AppLogger.e("定时任务告警通知发送失败", failure)
            false
        }
    }

    /** 发送锁屏 GUI 任务待用户点按执行的提醒通知。 */
    fun notifyGuiReadyForUser(context: Context, task: ScheduledTask, reason: String): Boolean {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val runNowIntent = Intent(context, ScheduledTaskActionReceiver::class.java).apply {
            action = ScheduledTaskActionReceiver.ACTION_RUN_TASK_NOW
            putExtra(ScheduledTaskActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val runNowPendingIntent = PendingIntent.getBroadcast(
            context,
            ("run_now:${task.id}".hashCode() and 0x7FFFFFFF),
            runNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(context.getString(AiImplRes.string.ai_scheduled_notification_gui_ready_title, task.name))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setContentIntent(buildOpenTaskDetailIntent(context, task.id))
            .addAction(
                0,
                context.getString(AiImplRes.string.ai_scheduled_action_run_now),
                runNowPendingIntent,
            )
            .setAutoCancel(true)
            .build()
        return runCatching {
            manager.notify(alertNotificationId(task.id), notification)
            true
        }.getOrDefault(false)
    }

    /** 发送运行中进度通知（静默运行模式不调用）。 */
    fun notifyRunning(context: Context, task: ScheduledTask, runId: String, startedAt: Long) {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        val stopIntent = Intent(context, ScheduledTaskActionReceiver::class.java).apply {
            action = ScheduledTaskActionReceiver.ACTION_STOP_TASK
            putExtra(ScheduledTaskActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            ("stop_run:${task.id}".hashCode() and 0x7FFFFFFF),
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(task.name.ifBlank { context.getString(AiImplRes.string.ai_scheduled_title) })
            .setContentText(context.getString(AiImplRes.string.ai_scheduled_notification_running_text))
            .setWhen(startedAt)
            .setOngoing(true)
            .setContentIntent(buildOpenTaskDetailIntent(context, task.id))
            .addAction(
                0,
                context.getString(AiImplRes.string.ai_scheduled_action_stop),
                stopPendingIntent,
            )
            .build()
        runCatching { manager.notify(progressNotificationId(runId), notification) }
    }

    /**
     * 构造前台执行服务所需的常驻通知。
     *
     * 开启运行进度开关时使用带停止操作的进度通知；关闭时使用低打扰的常驻通知以满足前台服务约束。
     */
    fun buildExecutionNotification(
        context: Context,
        taskId: String,
        taskName: String,
        runId: String,
        startedAt: Long,
        showProgress: Boolean,
    ): android.app.Notification {
        ensureChannels(context)
        val stopIntent = Intent(context, ScheduledTaskActionReceiver::class.java).apply {
            action = ScheduledTaskActionReceiver.ACTION_STOP_TASK
            putExtra(ScheduledTaskActionReceiver.EXTRA_TASK_ID, taskId)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            ("stop_run:" + taskId).hashCode() and 0x7FFFFFFF,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = taskName.ifBlank { context.getString(AiImplRes.string.ai_scheduled_title) }
        val body = context.getString(AiImplRes.string.ai_scheduled_notification_running_text)
        return NotificationCompat.Builder(context, if (showProgress) CHANNEL_PROGRESS else CHANNEL_ALERTS)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setWhen(startedAt)
            .setShowWhen(false)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(buildOpenTaskDetailIntent(context, taskId))
            .addAction(0, context.getString(AiImplRes.string.ai_scheduled_action_stop), stopPendingIntent)
            .build()
    }

    /** 清除指定运行的进度通知。 */
    fun clearProgress(context: Context, runId: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(progressNotificationId(runId)) }
    }

    private fun buildOpenRunIntent(context: Context, taskId: String, archiveConversationKey: String?): PendingIntent {
        if (archiveConversationKey.isNullOrBlank()) return buildOpenTaskDetailIntent(context, taskId)
        val intent = launchIntent(context, ACTION_OPEN_SCHEDULED_RUN).apply {
            putExtra(EXTRA_CONVERSATION_KEY, archiveConversationKey)
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getActivity(
            context,
            ("open_run:$taskId:${archiveConversationKey.orEmpty()}".hashCode() and 0x7FFFFFFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )!!
    }

    private fun buildOpenTaskDetailIntent(context: Context, taskId: String): PendingIntent {
        val intent = launchIntent(context, ACTION_OPEN_SCHEDULED_TASK).apply {
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getActivity(
            context,
            ("open_task:$taskId".hashCode() and 0x7FFFFFFF),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )!!
    }

    private fun launchIntent(context: Context, action: String): Intent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setPackage(context.packageName)
        return launch.apply {
            this.action = action
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    }

    private fun resultNotificationId(taskId: String, runId: String): Int =
        31_000 + ((taskId.hashCode() * 31 + runId.hashCode()) and 0x0FFF)

    private fun alertNotificationId(taskId: String): Int =
        35_000 + (taskId.hashCode() and 0x0FFF)

    private fun progressNotificationId(runId: String): Int =
        39_000 + (runId.hashCode() and 0x0FFF)
}
