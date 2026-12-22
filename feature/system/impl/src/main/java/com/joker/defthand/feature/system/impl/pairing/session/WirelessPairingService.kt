package com.joker.defthand.feature.system.impl.pairing.session

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.service.ServiceNotification
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingCoordinator
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier

/**
 * 无线调试配对会话前台服务。
 *
 * 用户切换到系统设置操作配对弹窗时，前台服务保持进程存活，
 * 使 mDNS 发现、通知输入与无障碍自动读码能够持续运行。
 *
 * @author Joker.X
 */
internal class WirelessPairingService : Service() {

    /** 服务不提供绑定。 */
    override fun onBind(intent: Intent?): IBinder? = null

    /** 启动时挂载配对会话常驻通知。 */
    override fun onCreate() {
        super.onCreate()
        ServiceNotification.startForeground(
            service = this,
            notificationId = WirelessPairingNotifier.NOTIFY_ALIVE_ID,
            notification = WirelessPairingNotifier.aliveNotification(this),
        )
    }

    /**
     * 处理通知栏取消配对操作。
     *
     * @param intent 启动意图
     * @param flags 启动标记
     * @param startId 启动标识
     * @return 启动模式
     * @author Joker.X
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            WirelessPairingCoordinator.cancel()
            stopSelf()
        }
        // 会话状态保存在进程内，进程被回收后不自动重建。
        return START_NOT_STICKY
    }

    /** 销毁时移除前台通知。 */
    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {

        /** 通知栏取消配对操作。 */
        const val ACTION_CANCEL = "com.joker.defthand.action.CANCEL_WIRELESS_PAIRING"

        /**
         * 启动配对会话前台服务。
         *
         * @param context 上下文
         * @author Joker.X
         */
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, WirelessPairingService::class.java),
                )
            }.onFailure { AppLogger.d("启动无线调试配对服务失败", it) }
        }

        /**
         * 停止配对会话前台服务。
         *
         * @param context 上下文
         * @author Joker.X
         */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, WirelessPairingService::class.java)) }
                .onFailure { AppLogger.d("停止无线调试配对服务失败", it) }
        }
    }
}
