package com.joker.defthand.feature.ai.impl.runtime.scheduler

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import java.util.concurrent.ConcurrentHashMap

/**
 * 定时任务的前台执行服务。
 *
 * 仅在任务运行期间存在，以前台服务身份保证后台模型请求与工具执行不被系统冻结。
 * 每个运行持有独立通知；开启运行进度开关时通知带停止操作，关闭时保持常驻但低打扰。
 * 运行释放租约后立即停止自身，不常驻后台。
 */
class ScheduledTaskExecutionService : Service() {

    /** 运行标识到通知标识的映射。 */
    private val runNotifications = ConcurrentHashMap<String, Int>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val runId = intent.getStringExtra(EXTRA_RUN_ID).orEmpty()
                val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
                val taskName = intent.getStringExtra(EXTRA_TASK_NAME).orEmpty()
                val startedAt = intent.getLongExtra(EXTRA_STARTED_AT, System.currentTimeMillis())
                val showProgress = intent.getBooleanExtra(EXTRA_SHOW_PROGRESS, false)
                if (runId.isBlank()) return START_NOT_STICKY
                val notificationId = NOTIFICATION_ID_BASE + (runId.hashCode() and 0x0FFF)
                val notification = ScheduledTaskNotifications.buildExecutionNotification(
                    context = this,
                    taskId = taskId,
                    taskName = taskName,
                    runId = runId,
                    startedAt = startedAt,
                    showProgress = showProgress,
                )
                val first = runNotifications.isEmpty()
                runNotifications[runId] = notificationId
                if (first) {
                    // API 34 起使用带类型的重载；低版本由清单声明类型
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    } else {
                        startForeground(notificationId, notification)
                    }
                } else {
                    getSystemService(android.app.NotificationManager::class.java)?.notify(notificationId, notification)
                }
            }
            ACTION_STOP_LEASE -> {
                val runId = intent.getStringExtra(EXTRA_RUN_ID).orEmpty()
                runNotifications.remove(runId)?.let { id ->
                    runCatching { getSystemService(android.app.NotificationManager::class.java)?.cancel(id) }
                }
                if (runNotifications.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runNotifications.clear()
        super.onDestroy()
    }

    companion object {
        /** 启动一次运行的租约。 */
        const val ACTION_START = "com.joker.defthand.action.SCHEDULED_SERVICE_START"

        /** 释放指定运行的租约。 */
        const val ACTION_STOP_LEASE = "com.joker.defthand.action.SCHEDULED_SERVICE_STOP_LEASE"

        /** 运行标识附加字段。 */
        const val EXTRA_RUN_ID = "scheduled_service_run_id"

        /** 任务标识附加字段。 */
        const val EXTRA_TASK_ID = "scheduled_service_task_id"

        /** 任务名称附加字段。 */
        const val EXTRA_TASK_NAME = "scheduled_service_task_name"

        /** 运行开始时间附加字段。 */
        const val EXTRA_STARTED_AT = "scheduled_service_started_at"

        /** 是否展示运行进度附加字段。 */
        const val EXTRA_SHOW_PROGRESS = "scheduled_service_show_progress"

        /** 通知标识基数。 */
        private const val NOTIFICATION_ID_BASE = 41_000

        /** 构造启动运行的意图。 */
        fun startIntent(
            context: Context,
            taskId: String,
            taskName: String,
            runId: String,
            startedAt: Long,
            showProgress: Boolean,
        ): Intent = Intent(context, ScheduledTaskExecutionService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_RUN_ID, runId)
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_NAME, taskName)
            putExtra(EXTRA_STARTED_AT, startedAt)
            putExtra(EXTRA_SHOW_PROGRESS, showProgress)
        }
    }
}
