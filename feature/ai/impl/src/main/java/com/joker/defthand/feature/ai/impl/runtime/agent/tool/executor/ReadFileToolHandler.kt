package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * read_file 工具参数。
 *
 * 字段与工具目录 Schema 一一对应：`path` 必填；按字节续读用 `offset_bytes`，
 * 按行定位用 `start_line`，两者不能同时生效；`max_bytes` 与 `max_lines` 分别约束字节与行数。
 * `environment`、`identity` 与 `cwd` 与终端工具对齐，文件工具只支持 Android 宿主环境。
 *
 * @param path 目标路径
 * @param offsetBytes 起始字节位置
 * @param maxBytes 字节预算
 * @param startLine 起始行号
 * @param maxLines 行数上限
 * @param expectedRevision 期望版本
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class ReadFileArguments(
    @SerialName("path") val path: String,
    @SerialName("offset_bytes") val offsetBytes: Long = 0,
    @SerialName("max_bytes") val maxBytes: Int = DEFAULT_MAX_BYTES,
    @SerialName("start_line") val startLine: Int? = null,
    @SerialName("max_lines") val maxLines: Int = DEFAULT_MAX_LINES,
    @SerialName("expected_revision") val expectedRevision: String? = null,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
) {

    /** Schema 默认值与上限。 */
    internal companion object {

        /** 默认字节预算。 */
        const val DEFAULT_MAX_BYTES = 16_000

        /** 默认行数上限。 */
        const val DEFAULT_MAX_LINES = 200
    }
}

/**
 * 读取文本工具执行器。
 *
 * 按字节预算分块读取 UTF-8 文本，支持按行定位与版本校验；二进制内容、非法编码与越界路径
 * 分别返回独立原因码。读取在 IO 线程执行，文件内容不写入日志。
 *
 * @param files 文件工具操作层
 * @author Joker.X
 */
internal class ReadFileToolHandler(
    private val files: AgentFileToolOperations,
) : AgentToolHandler<ReadFileArguments>(
    name = NAME,
    argumentsSerializer = ReadFileArguments.serializer(),
) {

    /**
     * 执行文本读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ReadFileArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                files.readFile(
                    path = arguments.path,
                    offsetBytes = arguments.offsetBytes,
                    maxBytes = arguments.maxBytes,
                    startLine = arguments.startLine,
                    maxLines = arguments.maxLines,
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
        const val NAME = "read_file"
    }
}
