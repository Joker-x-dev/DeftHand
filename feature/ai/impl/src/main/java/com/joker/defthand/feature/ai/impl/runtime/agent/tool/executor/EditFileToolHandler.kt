package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * edit_file 工具参数。
 *
 * `old_text` 必须与文件内容完全一致且默认唯一命中：多处命中时不写入并回报命中数量，
 * `replace_all=true` 才替换全部命中，空 `new_text` 表示删除命中片段。
 *
 * @param path 目标路径
 * @param oldText 旧文本
 * @param newText 新文本
 * @param replaceAll 是否替换全部命中
 * @param expectedRevision 期望版本
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @param cwd 工作目录
 * @author Joker.X
 */
@Serializable
internal data class EditFileArguments(
    @SerialName("path") val path: String,
    @SerialName("old_text") val oldText: String,
    @SerialName("new_text") val newText: String,
    @SerialName("replace_all") val replaceAll: Boolean = false,
    @SerialName("expected_revision") val expectedRevision: String? = null,
    @SerialName("environment") val environment: String = AgentFileToolEnvironment.ANDROID,
    @SerialName("identity") val identity: String? = null,
    @SerialName("cwd") val cwd: String? = null,
)

/**
 * 精确替换工具执行器。
 *
 * 只支持不超过 512 KiB 的 UTF-8 文本文件；替换前以读取版本的 SHA-256 摘要复核文件未被外部改动，
 * 命中数量随失败结果回填，便于模型补充上下文。
 *
 * @param files 文件工具操作层
 * @author Joker.X
 */
internal class EditFileToolHandler(
    private val files: AgentFileToolOperations,
) : AgentToolHandler<EditFileArguments>(
    name = NAME,
    argumentsSerializer = EditFileArguments.serializer(),
) {

    /**
     * 执行精确替换。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EditFileArguments): AgentToolOutcome {
        AgentFileToolEnvironment.failureFor(arguments.environment, arguments.identity)?.let { failure -> return failure }
        return withContext(Dispatchers.IO) {
            AgentFileToolFailures.outcomeOf {
                files.editFile(
                    path = arguments.path,
                    oldText = arguments.oldText,
                    newText = arguments.newText,
                    replaceAll = arguments.replaceAll,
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
        const val NAME = "edit_file"
    }
}
