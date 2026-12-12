package com.joker.defthand.feature.ai.api.model

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 模型下载进度通知。
 *
 * 下载进行中在通知栏展示模型名与百分比进度，全部下载结束后自动移除；
 * 使用户离开下载页面后仍能看到下载状态。
 *
 * @author Joker.X
 */
object ModelDownloadNotifier {

    /** 通知渠道标识。 */
    private const val CHANNEL_ID = "model_download"

    /** 下载通知标识。 */
    private const val NOTIFICATION_ID = 2100

    /**
     * 开始或刷新下载进度通知。
     *
     * @param title 模型显示名
     * @param progress 进度（0..100）
     * @author Joker.X
     */
    fun update(title: String, progress: Int) {
        val context = AppRuntimeContext.application
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            (context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(Intent.ACTION_MAIN)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(CoreRes.drawable.ic_logo)
            .setContentTitle(title)
            .setContentText(
                context.getString(AiRes.string.ai_local_downloading, progress.coerceIn(0, 100)),
            )
            .setProgress(100, progress.coerceIn(0, 100), false)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    /**
     * 移除下载进度通知。
     *
     * @author Joker.X
     */
    fun cancel() {
        val context = AppRuntimeContext.application
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        runCatching { manager.cancel(NOTIFICATION_ID) }
    }

    /**
     * 创建下载通知渠道，已存在时跳过。
     *
     * @param context 应用上下文
     * @author Joker.X
     */
    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(AiRes.string.ai_model_download_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
    }
}
