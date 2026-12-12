package com.joker.defthand.core.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.joker.defthand.core.foundation.context.AppRuntimeContext

/**
 * 为服务注册通知栏「停止」广播。
 *
 * 必须在服务 `init` 中调用，随服务创建注册、销毁注销。
 *
 * @author Joker.X
 */
fun BaseService.useStopReceiver() {
    val receiver = ServiceStopReceiver(this)
    onCreated { receiver.register() }
    onDestroyed { receiver.close() }
}

/**
 * 服务停止广播接收器。
 *
 * 通知栏的「停止」操作通过广播送达对应服务实例，由服务自行停止，
 * 避免在通知侧持有服务引用。
 *
 * @param service 目标服务实例
 * @author Joker.X
 */
class ServiceStopReceiver(private val service: Service) : BroadcastReceiver(), AutoCloseable {

    private var registered = false

    /**
     * 广播目标为当前服务时停止自身。
     *
     * @author Joker.X
     */
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != STOP_ACTION) return
        if (intent.getStringExtra(STOP_ACTION) == service.javaClass.name) {
            service.stopSelf()
        }
    }

    /**
     * 注册接收器，重复注册时直接复用。
     *
     * @return 接收器自身
     * @author Joker.X
     */
    fun register(): ServiceStopReceiver {
        if (registered) return this
        ContextCompat.registerReceiver(
            service,
            this,
            IntentFilter(STOP_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
        return this
    }

    /**
     * 注销接收器，未注册时不处理。
     *
     * @author Joker.X
     */
    override fun close() {
        if (!registered) return
        runCatching { service.unregisterReceiver(this) }
        registered = false
    }

    companion object {
        private val STOP_ACTION: String
            get() = AppRuntimeContext.application.packageName + ".STOP_SERVICE"

        /**
         * 构造停止指定服务的广播意图。
         *
         * @param clazz 目标服务类
         * @return 广播意图
         * @author Joker.X
         */
        fun intent(clazz: Class<out Service>): Intent {
            val context = AppRuntimeContext.application
            return Intent().apply {
                action = STOP_ACTION
                putExtra(STOP_ACTION, clazz.name)
                setPackage(context.packageName)
            }
        }
    }
}
