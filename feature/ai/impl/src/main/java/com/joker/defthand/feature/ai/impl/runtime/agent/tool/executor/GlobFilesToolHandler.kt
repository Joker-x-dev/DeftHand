package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * glob_files 工具参数。
 *
 * `path` 省略时从工作目录开始搜索；`pattern` 支持 `*`、`?` 与 `**`，默认跳过隐藏目录且不跟随目录链接；
 * 续查时原样回传 `cursor` 并保持其他条件不变。
 *
 * @param path 搜索目录
 * @param pattern 相对路径模式
 * @param limit 结果条数上限
 * @param cursor 续查游标
 * @param includeHidden 是否包含隐藏项
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class GlobFilesArguments(
    @SerialName("path") val path: String? = null,
    @SerialName("pattern") val pattern: String,
    @SerialName("limit") val limit: Int = DEFAULT_LIMIT,
    @SerialName("cursor") val cursor: String? = null,
    @SerialName("include_hidden") val includeHidden: Boolean = false,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
) {

    /** Schema 默认值。 */
    internal companion object {

        /** 默认结果条数。 */
        const val DEFAULT_LIMIT = 80
    }
}

/**
 * 路径模式查找工具执行器。
 *
 * 在沙箱目录内按名称顺序深度优先遍历，返回有界结果与续查游标；`partial=true` 表示本次没有覆盖全部候选，
 * 不能据此断言不存在其他文件。
 *
 * @param search 文件检索实现
 * @author Joker.X
 */
internal class GlobFilesToolHandler(
    private val search: AgentFileSearch,
) : AgentToolHandler<GlobFilesArguments>(
    name = NAME,
    argumentsSerializer = GlobFilesArguments.serializer(),
) {

    /**
     * 执行路径模式查找。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GlobFilesArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                search.globFiles(
                    path = arguments.path,
                    pattern = arguments.pattern,
                    limit = arguments.limit,
                    cursor = arguments.cursor,
                    includeHidden = arguments.includeHidden,
                    environment = arguments.environment,
                    identity = arguments.identity,
                    cwd = arguments.cwd,
                )
            }
        }
    }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "glob_files"
    }
}
