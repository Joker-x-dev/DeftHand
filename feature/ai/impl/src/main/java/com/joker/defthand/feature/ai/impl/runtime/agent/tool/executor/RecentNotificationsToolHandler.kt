package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 通知栏读取参数。
 *
 * @param packageName 可选精确应用包名
 * @param limit 最多返回数量，默认 10
 * @author Joker.X
 */
@Serializable
internal data class RecentNotificationsArguments(
    @SerialName("package_name")
    val packageName: String? = null,
    val limit: Int? = null,
)

/**
 * 最近通知读取工具执行器。
 *
 * 经 [AgentNotificationRepository] 读取通知栏快照。通知标题与正文属于个人内容，
 * 结果标记为敏感，不写入持久会话。
 *
 * @param repository 通知来源
 * @author Joker.X
 */
internal class RecentNotificationsToolHandler(
    private val repository: AgentNotificationRepository,
) : AgentToolHandler<RecentNotificationsArguments>(
    name = NAME,
    argumentsSerializer = RecentNotificationsArguments.serializer(),
) {

    /**
     * 读取当前通知栏通知。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: RecentNotificationsArguments): AgentToolOutcome {
        val limit = (arguments.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        return when (val read = repository.currentNotifications(arguments.packageName, limit)) {
            is AgentNotificationRead.Granted -> AgentToolOutcome.success(sensitive = true) {
                put("count", read.notifications.size)
                put("source", read.source)
                put(
                    "notifications",
                    buildJsonArray {
                        read.notifications.forEach { entry ->
                            add(buildJsonObject(entry))
                        }
                    },
                )
                if (read.notifications.isEmpty()) put("note", NOTE_EMPTY)
            }

            AgentNotificationRead.Disconnected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "已获通知使用权，通知监听服务尚未连接。请稍后重试。",
            )
            AgentNotificationRead.Denied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.NOTIFICATION_ACCESS_REQUIRED,
                message = "请在系统设置中为 DeftHand 开启通知使用权。",
            ) {
                put("required_capability", "notification_listener")
            }
        }
    }

    /** 工具名与默认值。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "recent_notifications"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 10

        /** 最大返回数量。 */
        const val MAX_LIMIT = 20

        /** 空结果说明。 */
        private const val NOTE_EMPTY = "通知栏当前为空。"
    }
}

/**
 * 单条通知摘要。
 *
 * @param packageName 来源应用包名
 * @param title 通知标题
 * @param text 通知正文
 * @param postTimeMillis 发送时刻，无法解析时为 null
 * @author Joker.X
 */
internal data class AgentNotificationEntry(
    val packageName: String,
    val title: String,
    val text: String,
    val postTimeMillis: Long?,
)

/**
 * 通知读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentNotificationRead {

    /**
     * 读取成功。
     *
     * @param notifications 通知列表
     * @param source 数据来源标记
     * @author Joker.X
     */
    data class Granted(
        val notifications: List<AgentNotificationEntry>,
        val source: String,
    ) : AgentNotificationRead

    /** 缺少通知访问权。 */
    data object Denied : AgentNotificationRead

    /** 已获授权，系统尚未绑定监听器。 */
    data object Disconnected : AgentNotificationRead
}

/**
 * 通知来源契约。
 *
 * 执行器只依赖本接口，单元测试使用假实现；生产实现见
 * [ListenerAgentNotificationRepository]。
 *
 * @author Joker.X
 */
internal interface AgentNotificationRepository {

    /**
     * 读取当前通知栏通知。
     *
     * @param packageName 可选的包名过滤
     * @param limit 最多返回数量
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun currentNotifications(packageName: String?, limit: Int): AgentNotificationRead
}

/**
 * 把通知条目写入 JSON 对象的辅助方法。
 *
 * @param entry 通知条目
 * @return 构建块
 * @author Joker.X
 */
internal fun buildJsonObject(entry: AgentNotificationEntry): kotlinx.serialization.json.JsonObject =
    kotlinx.serialization.json.buildJsonObject {
        put("package_name", entry.packageName)
        put("title", entry.title)
        put("text", entry.text)
        put("post_time", entry.postTimeMillis)
    }
