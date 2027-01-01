package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import android.app.Notification
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.NotificationListenerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 系统通知使用权下的当前通知快照。
 * @param granted 通知使用权检查
 * @param snapshot 按包名与数量读取通知，空引用表示监听器未就绪
 */
internal class ListenerAgentNotificationRepository(
    private val granted: () -> Boolean = { CapabilityState.isGranted(Capability.LISTENER) },
    private val snapshot: (String?, Int) -> List<AgentNotificationEntry>? = ::readNotifications,
) : AgentNotificationRepository {

    /**
     * 获取当前可见通知，授权变化时舍弃结果。
     * @param packageName 来源应用过滤条件
     * @param limit 返回上限
     * @return 授权状态或当前通知
     */
    override suspend fun currentNotifications(packageName: String?, limit: Int): AgentNotificationRead =
        withContext(Dispatchers.IO) {
            if (!granted()) return@withContext AgentNotificationRead.Denied
            val entries = snapshot(packageName, limit)
            when {
                !granted() -> AgentNotificationRead.Denied
                entries == null -> AgentNotificationRead.Disconnected
                else -> AgentNotificationRead.Granted(entries, "notification_listener")
            }
        }
}

/**
 * 仅提取符合包名和数量限制的当前通知，不读取历史或缓存原始通知。
 * @param packageName 来源应用过滤条件
 * @param limit 返回上限
 * @return 通知列表，断连时为空引用
 */
private fun readNotifications(packageName: String?, limit: Int): List<AgentNotificationEntry>? =
    NotificationListenerConnection.read { entries ->
        entries.asSequence()
            .filter { packageName == null || it.packageName == packageName }
            .sortedByDescending { it.postTime }
            .take(limit)
            .map { item ->
                val extras = item.notification.extras
                AgentNotificationEntry(
                    packageName = item.packageName,
                    title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
                    text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
                    postTimeMillis = item.postTime,
                )
            }.toList()
    }
