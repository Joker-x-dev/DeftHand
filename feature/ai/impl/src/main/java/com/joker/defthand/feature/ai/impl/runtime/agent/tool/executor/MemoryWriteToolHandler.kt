package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * memory_write 工具参数。
 *
 * `mode=replace_range` 用闭区间行号替换段落，`content` 为空表示删除这些行；
 * `mode=append` 追加独立段落；`mode=clear` 清空当前作用域。`revision` 必须是最近一次
 * `memory_get` 或 `memory_write` 返回的精确版本。
 *
 * @param mode 写入方式
 * @param revision 版本前置条件
 * @param section 可选记忆分区
 * @param startLine 替换范围首行
 * @param endLine 替换范围末行
 * @param content 替换或追加内容
 * @author Joker.X
 */
@Serializable
internal data class MemoryWriteArguments(
    @SerialName("mode") val mode: MemoryWriteMode,
    @SerialName("revision") val revision: String,
    @SerialName("start_line") val startLine: Int? = null,
    @SerialName("end_line") val endLine: Int? = null,
    @SerialName("content") val content: String? = null,
    @SerialName("section") val section: MemorySection? = null,
)

/**
 * 记忆写入方式。
 *
 * 取值与工具 Schema 的枚举一致，解码失败按参数错误返回，不进入写入流程。
 *
 * @author Joker.X
 */
@Serializable
internal enum class MemoryWriteMode {

    /** 替换闭区间行。 */
    @SerialName("replace_range")
    REPLACE_RANGE,

    /** 追加独立段落。 */
    @SerialName("append")
    APPEND,

    /** 清空全部记忆。 */
    @SerialName("clear")
    CLEAR,
}

/**
 * 写入记忆工具执行器。
 *
 * 写入是原子局部更新：版本不一致时不写入并回传当前版本与规模，便于模型重新读取后重试。
 * 单次内容、作用域总量与作用域数量都有上限，防止记忆无限膨胀。
 *
 * @param memory 记忆仓库
 * @author Joker.X
 */
internal class MemoryWriteToolHandler(
    private val memory: AgentMemoryRepository,
) : AgentToolHandler<MemoryWriteArguments>(
    name = NAME,
    argumentsSerializer = MemoryWriteArguments.serializer(),
) {

    /**
     * 执行记忆写入。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: MemoryWriteArguments): AgentToolOutcome = withContext(Dispatchers.IO) {
        val mutation = when (arguments.mode) {
            MemoryWriteMode.REPLACE_RANGE -> {
                val startLine = arguments.startLine
                val endLine = arguments.endLine
                if (startLine == null || endLine == null) {
                    return@withContext AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                        message = "mode=replace_range 需要 start_line 与 end_line；重新读取记忆确认行号。",
                    )
                }
                AgentMemoryMutation.ReplaceRange(
                    revision = arguments.revision,
                    startLine = startLine,
                    endLine = endLine,
                    content = arguments.content.orEmpty(),
                    section = arguments.section,
                )
            }

            MemoryWriteMode.APPEND -> {
                val content = arguments.content
                if (content == null) {
                    return@withContext AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                        message = "mode=append 需要 content。",
                    )
                }
                AgentMemoryMutation.Append(revision = arguments.revision, content = content, section = arguments.section)
            }

            MemoryWriteMode.CLEAR -> {
                if (arguments.section != null) {
                    return@withContext AgentToolOutcome.failure(
                        AgentToolErrorCodes.INVALID_ARGUMENTS, "分区删除请使用 replace_range，不允许清空整份记忆。",
                    )
                }
                AgentMemoryMutation.Clear(revision = arguments.revision)
            }
        }
        when (val result = memory.write(mutation)) {
            is AgentMemoryWriteResult.Success -> {
                val snapshot = result.snapshot
                val scope = memory.currentScope()
                AgentToolOutcome.success {
                    put("scope", scope.kind)
                    put("scope_name", scope.label)
                    put("revision", snapshot.revision)
                    put("byte_size", snapshot.byteSize)
                    put("line_count", snapshot.lineCount)
                    put("mode", modeName(arguments.mode))
                }
            }

            is AgentMemoryWriteResult.Conflict -> {
                val snapshot = result.snapshot
                AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.MEMORY_REVISION_CONFLICT,
                    message = "记忆版本与最近一次读取不一致，本次未写入；重新调用 memory_get 后使用最新 revision。",
                ) {
                    put("revision", snapshot.revision)
                    put("byte_size", snapshot.byteSize)
                    put("line_count", snapshot.lineCount)
                }
            }

            is AgentMemoryWriteResult.Failure -> AgentToolOutcome.failure(result.code, result.message)
        }
    }

    /** 工具名与写入方式标记。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "memory_write"

        /**
         * 写入方式的结果标记。
         *
         * @param mode 写入方式
         * @return 与 Schema 枚举一致的字符串
         * @author Joker.X
         */
        private fun modeName(mode: MemoryWriteMode): String = when (mode) {
            MemoryWriteMode.REPLACE_RANGE -> "replace_range"
            MemoryWriteMode.APPEND -> "append"
            MemoryWriteMode.CLEAR -> "clear"
        }
    }
}
