package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * top_storage_apps 工具参数。
 *
 * @param limit 返回数量上限
 * @author Joker.X
 */
@Serializable
internal data class TopStorageAppsArguments(
    val limit: Int = TopStorageAppsToolHandler.DEFAULT_LIMIT,
)

/**
 * 存储占用排行工具执行器。
 *
 * 系统磁盘统计中的包名与大小数组必须长度一致才参与统计；统计行缺失或长度不一致时
 * 返回状态不可用，不返回可能错位的占用数据。应用占用属于设备运行信息，结果标记为敏感。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class TopStorageAppsToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<TopStorageAppsArguments>(
    name = NAME,
    argumentsSerializer = TopStorageAppsArguments.serializer(),
) {

    /**
     * 查询存储占用排行。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TopStorageAppsArguments): AgentToolOutcome {
        if (arguments.limit !in MIN_LIMIT..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 " + MIN_LIMIT + " 到 " + MAX_LIMIT + " 之间。",
            )
        }
        val run = runner.execute(AgentStorageUsageContract.command, "读取应用存储占用")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val items = AgentStorageUsageContract.parse(output, arguments.limit)
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "系统未返回可解析的应用存储统计；确认特权通道与磁盘统计接口可用后重试。",
            )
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
                                put("package_name", item.packageName)
                                put("total_bytes", item.totalBytes)
                                put("app_bytes", item.appBytes)
                                put("data_bytes", item.dataBytes)
                                put("cache_bytes", item.cacheBytes)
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
        const val NAME = "top_storage_apps"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 10

        /** 最小返回数量。 */
        const val MIN_LIMIT = 1

        /** 最大返回数量。 */
        const val MAX_LIMIT = 30
    }
}
