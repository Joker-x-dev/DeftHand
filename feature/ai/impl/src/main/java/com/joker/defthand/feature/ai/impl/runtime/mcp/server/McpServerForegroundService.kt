package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R
import dagger.hilt.android.EntryPointAccessors

/**
 * 本地 MCP 服务的独立前台宿主。
 *
 * 常驻展示监听地址与「停止服务」入口，与一次性对话任务和其他前台服务解耦。
 * 服务因系统回收重建或停止时通知进程内宿主同步释放监听。
 *
 * @author Joker.X
 */
internal class McpServerForegroundService : Service() {

    /** 是否已进入前台。 */
    private var foregroundActive = false

    /** 最近一次启动标识，用于停止时避免误关新启动的服务实例。 */
    private var lastStartId = 0

    /** 创建服务并立即以常驻通知进入前台。 */
    override fun onCreate() {
        super.onCreate()
        instance = this
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.mcp_host_title),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        ensureForeground()
    }

    /** 处理启动请求、刷新通知并按宿主状态决定是否退出。 */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ensureForeground()
        refreshOrStop()
        return START_NOT_STICKY
    }

    /** 服务不提供绑定。 */
    override fun onBind(intent: Intent?): IBinder? = null

    /** 服务销毁时清理实例并通知宿主释放监听。 */
    override fun onDestroy() {
        if (instance === this) instance = null
        foregroundActive = false
        McpServerHost.onForegroundDestroyed(applicationContext)
        super.onDestroy()
    }

    /** 进入前台并挂载常驻通知；系统拒绝时回滚宿主状态。 */
    private fun ensureForeground() {
        if (foregroundActive) return
        try {
            val notification = buildNotification(this, McpServerHost.status.value)
            // specialUse 类型常量从 API 34 起可用；更低版本由 Manifest 声明类型，调用两参重载
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundActive = true
        } catch (failure: RuntimeException) {
            AppLogger.d("本地 MCP 前台服务启动失败", "type=" + failure.javaClass.simpleName)
            McpServerHost.onForegroundRejected(applicationContext)
            stopSelf()
        }
    }

    /** 宿主仍在运行时刷新通知，否则退出前台并按启动标识停止。 */
    private fun refreshOrStop() {
        val status = McpServerHost.status.value
        if (!status.running) {
            if (foregroundActive) {
                foregroundActive = false
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
            // 退出前台后若已有新的 startForegroundService，无条件 stopSelf 会让系统判定未及时进入前台
            stopSelf(lastStartId)
        } else if (foregroundActive) {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(this, status))
        }
    }

    companion object {
        /** 前台通知渠道标识。 */
        internal const val CHANNEL_ID = "defthand_mcp_server_foreground"

        /** 前台通知标识。 */
        internal const val NOTIFICATION_ID = 22_989

        /** 主线程处理器，用于把通知刷新切回主线程。 */
        private val mainHandler = Handler(Looper.getMainLooper())

        /** 当前存活的第一个服务实例。 */
        @Volatile
        private var instance: McpServerForegroundService? = null

        /**
         * 启动前台服务。
         *
         * @param context 应用上下文
         * @return 是否成功提交启动请求
         */
        fun start(context: Context): Boolean = try {
            context.applicationContext.startForegroundService(
                Intent(context, McpServerForegroundService::class.java),
            )
            true
        } catch (failure: RuntimeException) {
            AppLogger.d("本地 MCP 前台服务启动被拒绝", "type=" + failure.javaClass.simpleName)
            false
        }

        /** 在主线程刷新通知或停止服务。 */
        fun refresh() {
            mainHandler.post { instance?.refreshOrStop() }
        }

        /**
         * 构造常驻通知。
         *
         * @param context 应用上下文
         * @param status 当前运行状态
         * @return 运行地址与停止动作通知
         */
        internal fun buildNotification(context: Context, status: McpServerHost.Status): Notification {
            val appContext = context.applicationContext
            val configuredPort = EntryPointAccessors.fromApplication(
                appContext,
                McpServerHostEntryPoint::class.java,
            ).dependencies().settingsRepository.settings.value.port
            val port = status.port ?: configuredPort
            val endpointUrl = status.lanAddresses.firstOrNull()
                ?.let { "http://$it:$port/mcp" }
                ?: "http://127.0.0.1:$port/mcp"
            val openIntent = (appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                ?: Intent(Intent.ACTION_MAIN))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val openPending = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopPending = PendingIntent.getBroadcast(
                appContext,
                NOTIFICATION_ID,
                Intent(appContext, McpServerActionReceiver::class.java).setAction(McpServerHost.ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(CoreRes.drawable.ic_logo)
                .setContentTitle(appContext.getString(R.string.mcp_host_fg_title))
                .setContentText(endpointUrl)
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        appContext.getString(R.string.mcp_host_action_stop),
                        stopPending,
                    ).build(),
                )
                .build()
        }
    }
}
