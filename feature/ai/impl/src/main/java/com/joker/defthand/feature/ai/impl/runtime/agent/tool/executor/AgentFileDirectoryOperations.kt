package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_DIRECTORY_JSON_CHARS
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_DIRECTORY_PAGE
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_DIRECTORY_POSITION
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_ENTRY_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_EOF
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_OUTPUT_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.invalidArgument
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.statOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.child

/**
 * 目录列举操作。
 *
 * 承担 list_directory：条目按名称排序后分页返回，next_offset 是稳定的原始枚举位置，
 * 隐藏项在取页后过滤；目录在枚举期间变化时游标失效。
 *
 * @param sandbox 文件访问沙箱
 * @author Joker.X
 */
internal class AgentFileDirectoryOperations(
    private val sandbox: AgentFileSandbox,
) {

    /**
     * 分页列举目录直接子项。
     *
     * 条目按名称排序后从 `offset` 开始取页，隐藏项在取页后过滤；`next_offset` 是稳定的原始枚举位置，
     * 续页保持同一路径与 `expected_revision`。目录在枚举期间变化时游标失效。
     *
     * @param path 目录路径，空值表示工作目录
     * @param showHidden 是否列出隐藏项
     * @param limit 单页条目数
     * @param offset 原始枚举位置
     * @param expectedRevision 期望目录版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun listDirectory(
        path: String?,
        showHidden: Boolean,
        limit: Int,
        offset: Int,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        if (offset < 0) throw invalidArgument("offset 不能为负。")
        if (offset > MAX_DIRECTORY_POSITION) {
            throw invalidArgument("目录枚举位置超过上限；缩小目录范围后重新列举。")
        }
        val directory = sandbox.resolve(path, cwd)
        val stat = AgentFileMetadata.stat(directory)
        if (stat.kind != AgentFileKind.DIRECTORY) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_DIRECTORY, "list_directory 只列举目录；文件请使用 stat_file。")
        }
        if (expectedRevision != null && stat.revision != expectedRevision) {
            throw AgentFileToolException(AgentToolErrorCodes.STALE_CURSOR, "目录已变化，请从头重新列举。")
        }
        val children = directory.listFiles()
            ?: throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "无法读取目录内容。")
        val sorted = children.sortedBy { child -> child.name }
        val pageSize = limit.coerceIn(1, MAX_DIRECTORY_PAGE)
        val entries = mutableListOf<JsonObject>()
        var position = offset
        var outputChars = 0
        var outputLimited = false
        while (position < sorted.size && entries.size < pageSize) {
            val child = sorted[position]
            position++
            if (!showHidden && child.name.startsWith('.')) continue
            val childStat = statOrNull(child) ?: continue
            val entry = childStat.toJson()
            val cost = entry.toString().length + if (entries.isEmpty()) 0 else 1
            if (entries.isNotEmpty() && outputChars + cost > MAX_DIRECTORY_JSON_CHARS) {
                outputLimited = true
                break
            }
            entries += entry
            outputChars += cost
        }
        val hasMore = position < sorted.size
        if (AgentFileMetadata.revision(directory) != stat.revision) {
            throw AgentFileToolException(AgentToolErrorCodes.STALE_CURSOR, "枚举期间目录已变化，请重新列举。")
        }
        val stopReason = when {
            !hasMore -> STOP_REASON_EOF
            outputLimited -> STOP_REASON_OUTPUT_LIMIT
            else -> STOP_REASON_ENTRY_LIMIT
        }
        return buildJsonObject {
            base("list_directory", environment, identity)
            put("path", stat.path)
            put("revision", stat.revision)
            put("entries", JsonArray(entries))
            put("offset", offset)
            put("next_offset", position)
            put("has_more", hasMore)
            put("truncated", hasMore)
            put("stop_reason", stopReason)
        }
    }
}
