package com.joker.defthand.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import com.joker.defthand.core.service.R
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 前台服务通知。
 *
 * 以独立通知渠道与通知标识把服务挂到前台，通知附带跳转应用与停止服务的操作；
 * 悬浮窗、轨迹层与采集服务共用同一套通知形态。
 *
 * @author Joker.X
 */
object ServiceNotification {

    private const val CONTENT_REQUEST_CODE = 2000

    /**
     * 创建通知渠道，已存在时跳过。
     *
     * @param channelId 渠道标识
     * @param name 渠道名称
     * @param description 渠道说明
     * @param importance 通知重要性
     * @author Joker.X
     */
    fun ensureChannel(
        channelId: String,
        name: String,
        description: String,
        importance: Int = NotificationManager.IMPORTANCE_MIN,
    ) {
        val context = AppRuntimeContext.application
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(channelId) != null) return
        manager.createNotificationChannel(
            NotificationChannel(channelId, name, importance).apply {
                this.description = description
                setShowBadge(false)
            },
        )
    }

    /**
     * 构建悬浮窗前台通知。
     *
     * @param service 目标服务
     * @param channelId 渠道标识
     * @param title 通知标题
     * @param text 通知内容
     * @param notificationId 通知标识
     * @param serviceClass 停止服务对应的服务类
     * @return 通知
     * @author Joker.X
     */
    fun build(
        service: Service,
        channelId: String,
        title: String,
        text: String?,
        notificationId: Int,
        serviceClass: Class<out Service>,
    ): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(
            service,
            CONTENT_REQUEST_CODE + notificationId,
            // 通过启动界面打开应用，避免服务模块反向依赖应用模块
            service.packageManager.getLaunchIntentForPackage(service.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: Intent(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags,
        )
        val stopIntent = PendingIntent.getBroadcast(
            service,
            notificationId,
            ServiceStopReceiver.intent(serviceClass),
            flags,
        )
        return NotificationCompat.Builder(service, channelId)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent)
            .addAction(0, service.getString(R.string.service_notification_stop), stopIntent)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    /**
     * 以指定通知挂载前台。
     *
     * @param service 目标服务
     * @param notificationId 通知标识
     * @param notification 通知
     * @author Joker.X
     */
    fun startForeground(service: Service, notificationId: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            service.startForeground(notificationId, notification)
        }
    }
}

/**
 * 以常驻通知把服务挂到前台。
 *
 * 渠道不存在时按同一文案创建，渠道名称与通知标题一致，渠道说明与通知内容一致；
 * 停止操作使用服务自身的类，通知不会残留。
 *
 * @param channelId 通知渠道标识
 * @param title 通知标题，同时作为渠道名称
 * @param text 通知内容，同时作为渠道说明
 * @param notificationId 通知标识
 * @param importance 通知重要性
 * @author Joker.X
 */
fun Service.startForegroundServiceNotification(
    channelId: String,
    title: String,
    text: String? = null,
    notificationId: Int,
    importance: Int = NotificationManager.IMPORTANCE_MIN,
) {
    ServiceNotification.ensureChannel(
        channelId = channelId,
        name = title,
        description = text ?: title,
        importance = importance,
    )
    ServiceNotification.startForeground(
        service = this,
        notificationId = notificationId,
        notification = ServiceNotification.build(
            service = this,
            channelId = channelId,
            title = title,
            text = text,
            notificationId = notificationId,
            serviceClass = javaClass,
        ),
    )
}
