package com.joker.defthand.feature.rule.impl.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.RULE_STATUS_CHANNEL_ID
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.impl.runtime.engine.RuleRuntimeStatusSource
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.model.runtimeOptions
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则服务常驻状态通知。
 *
 * 以前台服务承载常驻通知，降低无障碍服务在后台被系统回收的概率。
 * 通知文案优先使用用户自定义内容，为空时展示当前执行通道与累计触发次数。
 *
 * @author Joker.X
 */
class RuleStatusService : Service() {

    /** 服务实例的通知订阅，停用后不得重新发布通知。 */
    private var notificationJob: Job? = null

    /** 常驻通知不提供绑定接口。 */
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * 系统重启服务和应用主动启动均复检开关与通知渠道。
     * @param intent 启动请求
     * @param flags 系统启动标志
     * @param startId 启动序号
     * @return 后台恢复策略
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!RuleSettingsState.storeFlow.value.runtimeOptions.enableStatusService ||
            !CapabilityState.isGranted(Capability.RULE_STATUS_NOTIFICATION)
        ) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startAsForeground()
        observeState()
        // 后台常驻关闭时不再由系统重启，避免结束运行后应用被静默拉起。
        return if (PrivilegeState.backgroundResident.value) START_STICKY else START_NOT_STICKY
    }

    /** 释放通知订阅及前台状态。 */
    override fun onDestroy() {
        notificationJob?.cancel()
        super.onDestroy()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    /**
     * 以前台服务身份启动并挂上常驻通知。
     *
     * @author Joker.X
     */
    private fun startAsForeground() {
        createChannel()
        val notification = buildNotification(title = null, text = null)
        // specialUse 类型常量从 API 34 起才可用；34 以下由 Manifest 声明类型，调用两参重载即可
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /**
     * 订阅设置与运行状态，变化时刷新通知内容。
     *
     * 仅在状态真正变化时重建通知，避免高频触发刷新。
     *
     * @author Joker.X
     */
    private fun observeState() {
        if (notificationJob != null) return
        notificationJob = appScope.launch {
            combine(
                RuleSettingsState.storeFlow.map { it.statusNotifTitle to it.statusNotifText },
                RuleRuntimeStatusSource.status.map { it.effectiveRunning },
                RuleSettingsState.actionCountFlow,
            ) { custom, running, hits -> Triple(custom, running, hits) }
                .distinctUntilChanged()
                .collect { (custom, running, hits) ->
                    val (title, text) = custom
                    notify(buildNotification(title.ifBlank { null }, text.ifBlank { null }, running, hits))
                }
        }
    }

    /**
     * 构建常驻通知。
     *
     * @param title 自定义标题，为空时使用应用名称
     * @param text 自定义内容，为空时展示运行状态
     * @param running 执行通道是否正在运行
     * @param hits 累计触发次数
     * @return 通知
     * @author Joker.X
     */
    private fun buildNotification(
        title: String?,
        text: String?,
        running: Boolean = RuleRuntimeStatusSource.status.value.effectiveRunning,
        hits: Long = RuleSettingsState.actionCountFlow.value,
    ): Notification {
        val context = AppRuntimeContext.application
        val resolvedTitle = title ?: context.getString(CoreRes.string.app_name)
        val resolvedText = text ?: if (running) {
            context.getString(RuleRes.string.rule_status_notif_running, hits)
        } else {
            context.getString(RuleRes.string.rule_status_notif_stopped)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            // 通过启动界面打开应用，避免实现模块反向依赖应用模块
            (context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(Intent.ACTION_MAIN)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(resolvedTitle)
            .setContentText(resolvedText)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /**
     * 刷新常驻通知。
     *
     * @param notification 通知
     * @author Joker.X
     */
    private fun notify(notification: Notification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
            .onFailure { AppLogger.d("刷新常驻通知失败", it) }
    }

    /**
     * 创建常驻通知渠道。
     *
     * @author Joker.X
     */
    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(RuleRes.string.rule_status_notif_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(RuleRes.string.rule_status_notif_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        /** 规则常驻通知的固定渠道。 */
        private const val CHANNEL_ID = RULE_STATUS_CHANNEL_ID
        private const val NOTIFICATION_ID = 1001

        /**
         * 按开关同步常驻服务。
         *
         * @param enabled 是否启用常驻通知
         * @author Joker.X
         */
        fun sync(enabled: Boolean) {
            val context = AppRuntimeContext.application
            val intent = Intent(context, RuleStatusService::class.java)
            runCatching {
                if (enabled) {
                    context.startForegroundService(intent)
                } else {
                    context.stopService(intent)
                }
            }.onFailure { AppLogger.d("同步常驻服务失败", it) }
        }
    }
}
