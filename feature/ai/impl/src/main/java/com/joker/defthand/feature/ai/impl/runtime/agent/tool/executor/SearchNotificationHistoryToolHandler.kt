package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 通知历史检索参数。
 *
 * @param query 可选标题或正文关键词
 * @param packageName 可选精确包名
 * @param maxAgeHours 回溯小时数，默认 24
 * @param limit 最多返回数量，默认 20
 * @author Joker.X
 */
@Serializable
internal data class SearchNotificationHistoryArguments(
    val query: String? = null,
    @SerialName("package_name")
    val packageName: String? = null,
    @SerialName("max_age_hours")
    val maxAgeHours: Int? = null,
    val limit: Int? = null,
)

/**
 * 通知历史检索工具执行器。
 *
 * 监听器不保存历史通知，
 * 因此检索范围是通知栏快照，并在结果中用 `history_limited=true` 明确标注这一限制，
 * 不把快照当成 7 天历史。
 *
 * 结果属于个人内容，标记为敏感。
 *
 * @param repository 通知来源
 * @author Joker.X
 */
internal class SearchNotificationHistoryToolHandler(
    private val repository: AgentNotificationRepository,
) : AgentToolHandler<SearchNotificationHistoryArguments>(
    name = NAME,
    argumentsSerializer = SearchNotificationHistoryArguments.serializer(),
) {

    /**
     * 检索通知。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SearchNotificationHistoryArguments): AgentToolOutcome {
        val limit = (arguments.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val maxAgeHours = (arguments.maxAgeHours ?: DEFAULT_MAX_AGE_HOURS)
            .coerceIn(MIN_MAX_AGE_HOURS, MAX_MAX_AGE_HOURS)
        // 快照条数有限，先按上限取回再在内存中过滤时间与关键词。
        return when (val read = repository.currentNotifications(arguments.packageName, MAX_LIMIT)) {
            is AgentNotificationRead.Granted -> {
                val since = System.currentTimeMillis() - maxAgeHours * MILLIS_PER_HOUR
                val matched = read.notifications.filter { entry ->
                    entry.postTimeMillis == null || entry.postTimeMillis >= since
                }.filter { entry ->
                    arguments.query.isNullOrBlank() ||
                        entry.title.contains(arguments.query, ignoreCase = true) ||
                        entry.text.contains(arguments.query, ignoreCase = true)
                }.take(limit)
                AgentToolOutcome.success(sensitive = true) {
                    put("count", matched.size)
                    put("query", arguments.query)
                    put("window_hours", maxAgeHours)
                    put("history_limited", true)
                    put("source", read.source)
                    put(
                        "entries",
                        buildJsonArray {
                            matched.forEach { entry -> add(buildJsonObject(entry)) }
                        },
                    )
                    put("note", NOTE_HISTORY_LIMITED)
                }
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
        const val NAME = "search_notification_history"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 最大返回数量。 */
        const val MAX_LIMIT = 50

        /** 默认回溯小时数。 */
        const val DEFAULT_MAX_AGE_HOURS = 24

        /** 最小回溯小时数。 */
        const val MIN_MAX_AGE_HOURS = 1

        /** 最大回溯小时数。 */
        const val MAX_MAX_AGE_HOURS = 168

        /** 每小时毫秒数。 */
        private const val MILLIS_PER_HOUR = 3_600_000L

        /** 历史受限说明。 */
        const val NOTE_HISTORY_LIMITED =
            "通知监听服务尚未接入，当前只检索通知栏快照，不是完整的 7 天历史。"
    }
}
