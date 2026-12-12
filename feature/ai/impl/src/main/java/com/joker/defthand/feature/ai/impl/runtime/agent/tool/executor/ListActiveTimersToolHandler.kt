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
 * list_active_timers 工具参数。
 *
 * @param limit 最多返回数量
 * @author Joker.X
 */
@Serializable
internal data class ListActiveTimersArguments(
    @SerialName("limit") val limit: Int = ListActiveTimersToolHandler.DEFAULT_LIMIT,
)

/**
 * 读取系统计时器工具执行器。
 *
 * 读取系统时钟应用中正在运行或暂停的计时器；时钟应用不暴露数据时返回数据不可用，
 * 系统拒绝查询时返回权限拒绝。标签属于个人内容，结果标记为敏感，不写入日志。
 *
 * @param clock 系统时钟应用读写能力
 * @author Joker.X
 */
internal class ListActiveTimersToolHandler(
    private val clock: AgentClockController,
) : AgentToolHandler<ListActiveTimersArguments>(
    name = NAME,
    argumentsSerializer = ListActiveTimersArguments.serializer(),
) {

    /**
     * 执行计时器读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ListActiveTimersArguments): AgentToolOutcome {
        if (arguments.limit !in 1..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 1 到 " + MAX_LIMIT + " 之间。",
            )
        }
        return when (val read = withContext(Dispatchers.IO) { clock.readTimers() }) {
            AgentTimerRead.PermissionDenied -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_DATA_PERMISSION_DENIED,
                message = "系统拒绝读取时钟应用中的计时器数据；确认时钟应用与查询权限后重试。",
            )

            AgentTimerRead.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLOCK_DATA_UNAVAILABLE,
                message = "无法读取时钟应用中的计时器数据；该时钟应用可能不暴露数据接口。",
            )

            is AgentTimerRead.Data -> {
                val entries = read.entries.take(arguments.limit)
                AgentToolOutcome.success(sensitive = true) {
                    put("count", entries.size)
                    put("total", read.entries.size)
                    put(
                        "timers",
                        buildJsonArray {
                            entries.forEach { timer ->
                                add(
                                    buildJsonObject {
                                        put("id", timer.id)
                                        put("remaining_seconds", timer.remainingSeconds)
                                        put("paused", timer.paused)
                                        put("label", timer.label)
                                    },
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    /** 工具名与返回数量约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "list_active_timers"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 返回数量上限。 */
        const val MAX_LIMIT = 50
    }
}
