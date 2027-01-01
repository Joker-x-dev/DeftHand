package com.joker.defthand.feature.system.impl.service

import com.joker.defthand.core.permission.NotificationListenerConnection
import android.service.notification.NotificationListenerService

/**
 * 通知使用权宿主服务。
 *
 * 仅在系统绑定期间提供按需查询入口，不收集或持久化历史通知。
 *
 * @author Joker.X
 */
class NotificationAccessService : NotificationListenerService() {

    /** 系统完成绑定后允许查询。 */
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationListenerConnection.connected(this)
    }

    /** 系统断开绑定后禁止沿用旧实例。 */
    override fun onListenerDisconnected() {
        NotificationListenerConnection.disconnected(this)
        super.onListenerDisconnected()
    }

    /** 回收未收到断连回调的服务实例。 */
    override fun onDestroy() {
        NotificationListenerConnection.disconnected(this)
        super.onDestroy()
    }
}
