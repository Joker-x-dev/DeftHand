package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * grep_files 工具参数。
 *
 * `query` 是字面文本而不是正则表达式；`glob` 限定参与检索的文件，默认匹配全部文件；
 * 续查时原样回传 `cursor` 并保持检索词、模式与大小写设置不变。
 *
 * @param path 搜索目录
 * @param query 检索文本
 * @param glob 文件路径模式
 * @param limit 匹配条数上限
 * @param cursor 续查游标
 * @param caseSensitive 是否区分大小写
 * @param includeHidden 是否包含隐藏项
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class GrepFilesArguments(
    @SerialName("path") val path: String? = null,
    @SerialName("query") val query: String,
    @SerialName("glob") val glob: String = DEFAULT_GLOB,
    @SerialName("limit") val limit: Int = DEFAULT_LIMIT,
    @SerialName("cursor") val cursor: String? = null,
    @SerialName("case_sensitive") val caseSensitive: Boolean = true,
    @SerialName("include_hidden") val includeHidden: Boolean = false,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
) {

    /** Schema 默认值。 */
    internal companion object {

        /** 默认文件模式。 */
        const val DEFAULT_GLOB = "**/*"

        /** 默认匹配条数。 */
        const val DEFAULT_LIMIT = 50
    }
}

/**
 * 内容检索工具执行器。
 *
 * 按条目数、字节数与时间预算分段扫描 UTF-8 文本，返回路径、行号与命中行；二进制、非 UTF-8、
 * 超限文件与符号链接按原因跳过，结果中的 `partial` 与 `skipped` 说明检索范围不完整。
 *
 * @param search 文件检索实现
 * @author Joker.X
 */
internal class GrepFilesToolHandler(
    private val search: AgentFileSearch,
) : AgentToolHandler<GrepFilesArguments>(
    name = NAME,
    argumentsSerializer = GrepFilesArguments.serializer(),
) {

    /**
     * 执行内容检索。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GrepFilesArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                search.grepFiles(
                    path = arguments.path,
                    query = arguments.query,
                    glob = arguments.glob,
                    limit = arguments.limit,
                    cursor = arguments.cursor,
                    caseSensitive = arguments.caseSensitive,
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
        const val NAME = "grep_files"
    }
}
