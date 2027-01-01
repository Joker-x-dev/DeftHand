package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * stat_file 工具参数。
 *
 * @param path 目标路径
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class StatFileArguments(
    @SerialName("path") val path: String,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
)

/**
 * 元信息查询工具执行器。
 *
 * 返回规范路径、类型、大小、版本与修改时间，不读取文件正文；符号链接按链接本身报告，不跟随目标。
 *
 * @param files 文件工具操作层
 * @author Joker.X
 */
internal class StatFileToolHandler(
    private val files: AgentFileToolOperations,
) : AgentToolHandler<StatFileArguments>(
    name = NAME,
    argumentsSerializer = StatFileArguments.serializer(),
) {

    /**
     * 执行元信息查询。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: StatFileArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                files.statFile(
                    path = arguments.path,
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
        const val NAME = "stat_file"
    }
}
