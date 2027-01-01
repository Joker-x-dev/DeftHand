package com.joker.defthand.core.permission

import android.service.notification.NotificationListenerService
import java.util.concurrent.atomic.AtomicReference

/** 通知使用权服务的在线连接，不保存通知内容。 */
object NotificationListenerConnection {
    /** 仅持有已完成系统绑定的实例。 */
    private val active = AtomicReference<NotificationListenerService?>(null)

    /**
     * 登记已就绪的系统监听器。
     * @param listener 完成绑定的服务
     */
    fun connected(listener: NotificationListenerService) {
        active.set(listener)
    }

    /**
     * 旧服务的退出回调不能清除新连接。
     * @param listener 已断开的服务
     */
    fun disconnected(listener: NotificationListenerService) {
        active.compareAndSet(listener, null)
    }

    /**
     * 按需读取当前通知，断开或撤权时丢弃本次结果。
     * @param transform 仅提取业务所需的通知字段
     * @return 当前连接的提取结果，服务未就绪时为空引用
     */
    fun <T> read(transform: (Array<android.service.notification.StatusBarNotification>) -> T): T? {
        val listener = active.get() ?: return null
        if (!CapabilityState.isGranted(Capability.LISTENER)) return null
        val entries = try {
            listener.activeNotifications ?: return null
        } catch (_: SecurityException) {
            return null
        } catch (_: IllegalStateException) {
            return null
        }
        val result = transform(entries)
        return result.takeIf { active.get() === listener && CapabilityState.isGranted(Capability.LISTENER) }
    }
}
