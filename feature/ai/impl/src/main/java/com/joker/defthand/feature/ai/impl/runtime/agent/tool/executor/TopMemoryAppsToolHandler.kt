package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * top_memory_apps 工具参数。
 *
 * @param limit 返回数量上限
 * @author Joker.X
 */
@Serializable
internal data class TopMemoryAppsArguments(
    val limit: Int = TopMemoryAppsToolHandler.DEFAULT_LIMIT,
)

/**
 * 内存占用排行工具执行器。
 *
 * 进程列表按常驻内存倒序裁剪后返回；空列表说明系统没有给出可解析的进程信息，
 * 返回状态不可用而不是空结果。进程名属于设备运行信息，结果标记为敏感。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class TopMemoryAppsToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<TopMemoryAppsArguments>(
    name = NAME,
    argumentsSerializer = TopMemoryAppsArguments.serializer(),
) {

    /**
     * 查询内存占用排行。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TopMemoryAppsArguments): AgentToolOutcome {
        if (arguments.limit !in MIN_LIMIT..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 " + MIN_LIMIT + " 到 " + MAX_LIMIT + " 之间。",
            )
        }
        val run = runner.execute(AgentProcessUsageContract.command, "读取进程内存占用")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val items = AgentProcessUsageContract.parse(output, arguments.limit)
        if (items.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "系统未返回可解析的进程信息；确认特权通道与进程查看接口可用后重试。",
            )
        }
        return AgentToolOutcome.success(sensitive = true) {
            put("limit", arguments.limit)
            put("count", items.size)
            put("truncated", output.truncated)
            put(
                "items",
                buildJsonArray {
                    items.forEach { item ->
                        add(
                            buildJsonObject {
                                put("pid", item.pid)
                                put("process", item.process)
                                put("rss_bytes", item.rssBytes)
                            },
                        )
                    }
                },
            )
        }
    }

    /** 工具名与取值边界。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "top_memory_apps"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 10

        /** 最小返回数量。 */
        const val MIN_LIMIT = 1

        /** 最大返回数量。 */
        const val MAX_LIMIT = 30
    }
}
