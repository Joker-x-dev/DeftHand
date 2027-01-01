package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * list_directory 工具参数。
 *
 * `path` 省略时列举工作目录；条目按名称排序后分页，隐藏项在取页后过滤，
 * 续页保持同一路径、`next_offset` 与 `expected_revision`。
 *
 * @param path 目录路径
 * @param showHidden 是否列出隐藏项
 * @param limit 单页条目数
 * @param offset 原始枚举位置
 * @param expectedRevision 期望目录版本
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class ListDirectoryArguments(
    @SerialName("path") val path: String? = null,
    @SerialName("show_hidden") val showHidden: Boolean = false,
    @SerialName("limit") val limit: Int = DEFAULT_LIMIT,
    @SerialName("offset") val offset: Int = 0,
    @SerialName("expected_revision") val expectedRevision: String? = null,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
) {

    /** Schema 默认值。 */
    internal companion object {

        /** 默认单页条目数。 */
        const val DEFAULT_LIMIT = 80
    }
}

/**
 * 目录列举工具执行器。
 *
 * 分页列出直接子项并返回 `next_offset`；目录在枚举期间变化时返回游标失效，
 * 需要从头重新列举。
 *
 * @param files 文件工具操作层
 * @author Joker.X
 */
internal class ListDirectoryToolHandler(
    private val files: AgentFileToolOperations,
) : AgentToolHandler<ListDirectoryArguments>(
    name = NAME,
    argumentsSerializer = ListDirectoryArguments.serializer(),
) {

    /**
     * 执行目录列举。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ListDirectoryArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                files.listDirectory(
                    path = arguments.path,
                    showHidden = arguments.showHidden,
                    limit = arguments.limit,
                    offset = arguments.offset,
                    expectedRevision = arguments.expectedRevision,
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
        const val NAME = "list_directory"
    }
}
