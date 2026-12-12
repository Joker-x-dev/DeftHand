package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileAtomicWriter.writeBytes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_EDIT_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.decodeStrictText
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.encodeContent
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.readAllBytes
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.regularFile
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.requireRevision
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.sha256
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文件精确替换操作。
 *
 * 承担 edit_file：默认要求 old_text 唯一匹配，未命中与多处匹配都不写入并回报命中数量；
 * 写入前以读取版本的摘要复核文件未被外部改动，避免覆盖并发修改。
 *
 * @param sandbox 文件访问沙箱
 * @author Joker.X
 */
internal class AgentFileEditOperations(
    private val sandbox: AgentFileSandbox,
) {

    /**
     * 在文件中精确替换文本。
     *
     * 默认要求 `old_text` 唯一匹配：未命中与多处匹配都不写入，并回报命中数量；
     * `replace_all=true` 时替换全部命中。写入前以读取版本的摘要复核文件未被外部改动，
     * 避免覆盖并发修改。
     *
     * @param path 目标路径
     * @param oldText 旧文本
     * @param newText 新文本
     * @param replaceAll 是否替换全部命中
     * @param expectedRevision 期望版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun editFile(
        path: String?,
        oldText: String,
        newText: String,
        replaceAll: Boolean,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        if (oldText.isEmpty()) {
            throw AgentFileToolException(AgentToolErrorCodes.EMPTY_MATCH, "old_text 不能为空；创建文件请使用 write_file。")
        }
        encodeContent(oldText)
        val newBytes = encodeContent(newText)
        val file = sandbox.resolve(path, cwd)
        val stat = regularFile(file, "edit_file")
        requireRevision(stat, expectedRevision)
        if (stat.sizeBytes > MAX_EDIT_BYTES) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_TOO_LARGE, "精确替换只支持不超过 512 KiB 的文本文件。")
        }
        val originalBytes = readAllBytes(file, stat.sizeBytes)
        val original = decodeStrictText(originalBytes)
        val matchCount = countOccurrences(original, oldText)
        val matchExtra = JsonObject(mapOf("match_count" to JsonPrimitive(matchCount)))
        if (matchCount == 0) {
            throw AgentFileToolException(
                code = AgentToolErrorCodes.MATCH_NOT_FOUND,
                message = "未找到 old_text，文件未修改；重新读取文件后使用原文片段。",
                extra = matchExtra,
            )
        }
        if (!replaceAll && matchCount > 1) {
            throw AgentFileToolException(
                code = AgentToolErrorCodes.AMBIGUOUS_MATCH,
                message = "old_text 命中 " + matchCount + " 处，文件未修改；补充上下文使匹配唯一，或明确 replace_all=true。",
                extra = matchExtra,
            )
        }
        val updated = original.replace(oldText, newText)
        val updatedBytes = encodeContent(updated)
        val atomic = writeBytes(
            target = file,
            bytes = updatedBytes,
            append = false,
            expectedRevision = stat.revision,
            expectedSha256 = sha256(originalBytes),
        )
        val updatedStat = AgentFileMetadata.stat(file)
        return buildJsonObject {
            base("edit_file", environment, identity)
            put("path", updatedStat.path)
            put("revision", updatedStat.revision)
            put("replacements", matchCount)
            put("bytes_written", updatedBytes.size)
            put("size_bytes", updatedStat.sizeBytes)
            put("atomic", atomic)
        }
    }

    /**
     * 统计不重叠命中次数。
     *
     * @param text 被检索文本
     * @param target 检索片段
     * @return 命中次数
     * @author Joker.X
     */
    private fun countOccurrences(text: String, target: String): Int {
        var count = 0
        var position = 0
        while (true) {
            val found = text.indexOf(target, position)
            if (found < 0) return count
            count++
            position = found + target.length
        }
    }
}
