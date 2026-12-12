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
 * search_apps 工具参数。
 *
 * 字段与工具目录 Schema 对应：`query` 必填，`include_system` 默认排除系统应用，
 * `limit` 默认 10、范围 1 到 20。
 *
 * @param query 应用名或包名片段
 * @param includeSystem 是否包含系统应用
 * @param limit 最多返回数量
 * @author Joker.X
 */
@Serializable
internal data class SearchAppsArguments(
    @SerialName("query") val query: String,
    @SerialName("include_system") val includeSystem: Boolean = false,
    @SerialName("limit") val limit: Int = SearchAppsToolHandler.DEFAULT_LIMIT,
)

/**
 * 应用检索工具执行器。
 *
 * 按关键词同时匹配应用名与包名，返回包名、显示名与是否为系统应用；匹配总数用于提示结果是否
 * 被截断。应用枚举失败返回状态不可用，未匹配到应用视为正常空结果，不报失败。
 *
 * @param controller 应用检索与启动能力
 * @author Joker.X
 */
internal class SearchAppsToolHandler(
    private val controller: AgentAppController,
) : AgentToolHandler<SearchAppsArguments>(
    name = NAME,
    argumentsSerializer = SearchAppsArguments.serializer(),
) {

    /**
     * 执行应用检索。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SearchAppsArguments): AgentToolOutcome {
        val query = arguments.query.trim()
        if (query.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "query 不能为空；提供应用名或包名片段。",
            )
        }
        if (query.length > MAX_QUERY_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "query 超过 " + MAX_QUERY_LENGTH + " 个字符。",
            )
        }
        if (arguments.limit !in 1..MAX_LIMIT) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "limit 必须在 1 到 " + MAX_LIMIT + " 之间。",
            )
        }
        val search = withContext(Dispatchers.IO) {
            controller.search(query, arguments.includeSystem, arguments.limit)
        }
        return when (search) {
            AgentAppSearch.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "无法枚举已安装应用；确认应用列表权限后重试。",
            )

            is AgentAppSearch.Results -> AgentToolOutcome.success {
                put("query", query)
                put("include_system", arguments.includeSystem)
                put("count", search.entries.size)
                put("total_matches", search.matched)
                put("truncated", search.matched > search.entries.size)
                put(
                    "apps",
                    buildJsonArray {
                        search.entries.forEach { app ->
                            add(
                                buildJsonObject {
                                    put("package_name", app.packageName)
                                    put("label", app.label)
                                    put("system_app", app.systemApp)
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    /** 工具名与检索约束。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "search_apps"

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 10

        /** 单次返回数量上限。 */
        const val MAX_LIMIT = 20

        /** 关键词长度上限。 */
        const val MAX_QUERY_LENGTH = 200
    }
}
