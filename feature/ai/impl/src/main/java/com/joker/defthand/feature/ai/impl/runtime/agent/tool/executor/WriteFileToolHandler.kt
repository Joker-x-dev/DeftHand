package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * write_file 工具参数。
 *
 * `append=false` 完整覆盖文件，`append=true` 在文件尾部追加，两种语义严格区分；
 * `expected_revision` 用于阻止覆盖已变化的文件，父目录不存在时在沙箱内创建。
 *
 * @param path 目标路径
 * @param content 文件内容或追加内容
 * @param append 是否追加
 * @param expectedRevision 期望版本
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class WriteFileArguments(
    @SerialName("path") val path: String,
    @SerialName("content") val content: String,
    @SerialName("append") val append: Boolean = false,
    @SerialName("expected_revision") val expectedRevision: String? = null,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
)

/**
 * 写入文本工具执行器。
 *
 * 覆盖写入通过同目录暂存文件原子替换，追加写入直接追加；写入体积受 512 KiB 上限约束，
 * 路径经沙箱校验后才创建父目录。
 *
 * @param files 文件工具操作层
 * @author Joker.X
 */
internal class WriteFileToolHandler(
    private val files: AgentFileToolOperations,
) : AgentToolHandler<WriteFileArguments>(
    name = NAME,
    argumentsSerializer = WriteFileArguments.serializer(),
) {

    /**
     * 执行文本写入。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WriteFileArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                files.writeFile(
                    path = arguments.path,
                    content = arguments.content,
                    append = arguments.append,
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
        const val NAME = "write_file"
    }
}
