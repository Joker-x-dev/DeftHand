package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * list_alarms 工具参数。
 *
 * 字段与工具目录 Schema 对应：`enabled_only` 默认 true，`query` 最多 200 字，
 * `hour` 与 `minute` 为可选精确筛选，`offset` 与 `limit` 控制分页。
 *
 * @param enabledOnly 是否只返回已启用闹钟
 * @param query 标签关键词
 * @param hour 指定小时
 * @param minute 指定分钟
 * @param offset 分页起点
 * @param limit 最多返回数量
 * @author Joker.X
 */
@Serializable
internal data class ListAlarmsArguments(
    @SerialName("enabled_only") val enabledOnly: Boolean = true,
    @SerialName("query") val query: String? = null,
    @SerialName("hour") val hour: Int? = null,
    @SerialName("minute") val minute: Int? = null,
    @SerialName("offset") val offset: Int = 0,
    @SerialName("limit") val limit: Int = ListAlarmsToolHandler.DEFAULT_LIMIT,
)

/**
 * 读取系统闹钟工具执行器。
 *
 * 读取系统时钟应用中的闹钟，按启用状态、标签与时间筛选后分页返回；时钟应用不暴露数据时
 * 返回数据不可用，系统拒绝查询时返回权限拒绝。标签属于个人内容，结果标记为敏感，
 * 不写入日志。
 *
 * @param clock 系统时钟应用读写能力
 * @author Joker.X
 */
internal class ListAlarmsToolHandler(
    private val clock: AgentClockController,
) : AgentToolHandler<ListAlarmsArguments>(
    name = NAME,
    argumentsSerializer = ListAlarmsArguments.serializer(),
) {

    /**
     * 执行闹钟读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ListAlarmsArguments): AgentToolOutcome {
        if (arguments.offset !in 0..MAX_OFFSET) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "offset 必须在 0 到 " + MAX_OFFSET + " 之间。",
            )
        }
        if (arguments.limit !in 1..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 1 到 " + MAX_LIMIT + " 之间。",
            )
        }
        if (arguments.hour != null && arguments.hour !in 0..MAX_HOUR) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "hour 必须在 0 到 23 之间。",
            )
        }
        if (arguments.minute != null && arguments.minute !in 0..MAX_MINUTE) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "minute 必须在 0 到 59 之间。",
            )
        }
        val query = arguments.query?.trim()?.takeIf { value -> value.isNotEmpty() }
        if (query != null && query.length > MAX_QUERY_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "query 最多 " + MAX_QUERY_LENGTH + " 个字符。",
            )
        }
        return when (val read = withContext(Dispatchers.IO) { clock.readAlarms() }) {
            AgentAlarmRead.PermissionDenied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_DATA_PERMISSION_DENIED,
                message = "系统拒绝读取时钟应用中的闹钟数据；确认时钟应用与查询权限后重试。",
            )

            AgentAlarmRead.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_DATA_UNAVAILABLE,
                message = "无法读取时钟应用中的闹钟数据；该时钟应用可能不暴露数据接口。",
            )

            is AgentAlarmRead.Data -> present(read, arguments, query)
        }
    }

    /**
     * 构造筛选与分页后的成功载荷。
     *
     * @param read 读取结果
     * @param arguments 工具参数
     * @param query 规范化后的标签关键词
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun present(
        read: AgentAlarmRead.Data,
        arguments: ListAlarmsArguments,
        query: String?,
    ): AgentToolOutcome {
        val filtered = read.entries.filter { alarm ->
            (!arguments.enabledOnly || alarm.enabled) &&
                (query == null || alarm.label.contains(query, ignoreCase = true)) &&
                (arguments.hour == null || alarm.hour == arguments.hour) &&
                (arguments.minute == null || alarm.minute == arguments.minute)
        }
        val page = filtered.drop(arguments.offset).take(arguments.limit)
        return AgentToolOutcome.success(sensitive = true) {
            put("count", page.size)
            put("total", filtered.size)
            put("offset", arguments.offset)
            put("has_more", arguments.offset + page.size < filtered.size)
            put(
                "next_offset",
                if (arguments.offset + page.size < filtered.size) {
                    arguments.offset + page.size
                } else {
                    null
                },
            )
            put(
                "alarms",
                buildJsonArray {
                    page.forEach { alarm ->
                        add(
                            buildJsonObject {
                                put("id", alarm.id)
                                put("hour", alarm.hour)
                                put("minute", alarm.minute)
                                put(
                                    "repeat_days",
                                    buildJsonArray {
                                        alarm.repeatDays.forEach { day -> add(day.schemaValue) }
                                    },
                                )
                                put("enabled", alarm.enabled)
                                put("label", alarm.label)
                                put("vibrate", alarm.vibrate)
                            },
                        )
                    }
                },
            )
        }
    }

    /** 工具名与筛选约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "list_alarms"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 返回数量上限。 */
        const val MAX_LIMIT = 50

        /** 分页起点上限。 */
        const val MAX_OFFSET = 10_000

        /** 最大小时数。 */
        const val MAX_HOUR = 23

        /** 最大分钟数。 */
        const val MAX_MINUTE = 59

        /** 关键词长度上限。 */
        const val MAX_QUERY_LENGTH = 200
    }
}
