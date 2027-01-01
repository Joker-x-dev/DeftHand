package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * memory_get 工具参数。
 *
 * 不传 `query` 时按 `start_line` 分页读取；传 `query` 时在完整记忆文本中做不区分大小写检索，
 * `max_chars` 同时约束返回字符数。
 *
 * @param query 检索文本
 * @param section 可选记忆分区
 * @param startLine 分页读取起始行号
 * @param maxChars 返回字符上限
 * @author Joker.X
 */
@Serializable
internal data class MemoryGetArguments(
    @SerialName("query") val query: String? = null,
    @SerialName("start_line") val startLine: Int = 1,
    @SerialName("max_chars") val maxChars: Int = AgentMemoryRepository.DEFAULT_READ_CHARS,
    @SerialName("section") val section: MemorySection? = null,
)

/**
 * 读取记忆工具执行器。
 *
 * 返回当前作用域的有界片段与版本：分页时是带行号的连续片段，检索时是命中行及其上下文。
 * 结果包含 `revision`，后续写入必须携带该版本；记忆内容属于用户数据，不写入日志。
 *
 * @param memory 记忆仓库
 * @author Joker.X
 */
internal class MemoryGetToolHandler(
    private val memory: AgentMemoryRepository,
) : AgentToolHandler<MemoryGetArguments>(
    name = NAME,
    argumentsSerializer = MemoryGetArguments.serializer(),
) {

    /**
     * 执行记忆读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: MemoryGetArguments): AgentToolOutcome = withContext(Dispatchers.IO) {
        when (val result = memory.read(arguments.query, arguments.startLine, arguments.maxChars, arguments.section)) {
            is AgentMemoryReadResult.Success -> {
                val page = result.page
                val snapshot = page.snapshot
                val scope = memory.currentScope()
                AgentToolOutcome.success {
                    put("scope", scope.kind)
                    arguments.section?.let { put("section", it.id) }
                    put("scope_name", scope.label)
                    put("mode", if (arguments.query.isNullOrBlank()) MODE_PAGE else MODE_SEARCH)
                    put("revision", snapshot.revision)
                    put("byte_size", snapshot.byteSize)
                    put("line_count", snapshot.lineCount)
                    put("content", page.content)
                    put("start_line", page.startLine?.let { value -> JsonPrimitive(value) } ?: JsonNull)
                    put("end_line", page.endLine?.let { value -> JsonPrimitive(value) } ?: JsonNull)
                    put("matched_lines", page.matchedLines)
                    put("has_more", page.hasMore)
                    put("truncated", page.hasMore)
                }
            }

            is AgentMemoryReadResult.Failure -> AgentToolOutcome.failure(result.code, result.message)
        }
    }

    /** 工具名与读取模式。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "memory_get"

        /** 按行分页模式。 */
        const val MODE_PAGE = "page"

        /** 检索模式。 */
        const val MODE_SEARCH = "search"
    }
}
