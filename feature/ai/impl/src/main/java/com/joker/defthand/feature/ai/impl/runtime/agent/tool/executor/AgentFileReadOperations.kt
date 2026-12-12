package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_LINE_SCAN_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_LINES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MAX_READ_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.MIN_READ_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_BYTE_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_EOF
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_LINE_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.STOP_REASON_SCAN_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.invalidArgument
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.regularFile
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.requireRevision
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.utf8Length
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentFileOperationSupport.verifyUnchanged
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文件读取与元信息操作。
 *
 * 承担 stat_file 与 read_file：按字节窗口读取、按行定位、行数截断、二进制与超限拒绝，并在读取前后复核文件版本不变。
 * 结果字段由共用载荷函数统一附加公共身份信息。
 *
 * @param sandbox 文件访问沙箱
 * @param textReader 有界文本读取器
 * @author Joker.X
 */
internal class AgentFileReadOperations(
    private val sandbox: AgentFileSandbox,
    private val textReader: AgentFileTextReader,
) {

    /**
     * 查询文件或目录元信息。
     *
     * @param path 目标路径
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun statFile(
        path: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        val file = sandbox.resolve(path, cwd)
        val stat = AgentFileMetadata.stat(file)
        return buildJsonObject {
            base("stat_file", environment, identity)
            put("file", stat.toJson())
        }
    }

    /**
     * 读取一段 UTF-8 文本。
     *
     * 按字节窗口读取并支持按行定位：`start_line` 只在 `offset_bytes` 为 0 时生效，
     * 返回的 `next_offset_bytes` 是准确续读位置。二进制内容、非法 UTF-8 与超限文件分别拒绝，
     * 不把整份文件载入内存。
     *
     * @param path 目标路径
     * @param offsetBytes 起始字节位置
     * @param maxBytes 字节预算
     * @param startLine 起始行号，空值表示按字节读取
     * @param maxLines 行数上限
     * @param expectedRevision 期望版本
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun readFile(
        path: String?,
        offsetBytes: Long,
        maxBytes: Int,
        startLine: Int?,
        maxLines: Int,
        expectedRevision: String?,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        if (offsetBytes < 0) throw invalidArgument("offset_bytes 不能为负。")
        if (startLine != null && offsetBytes != 0L) {
            throw invalidArgument("start_line 与 offset_bytes 不能同时使用；按行读取时把 offset_bytes 设为 0。")
        }
        val file = sandbox.resolve(path, cwd)
        val stat = regularFile(file, "read_file")
        requireRevision(stat, expectedRevision)
        var offset = offsetBytes
        var line: Int? = if (offset == 0L) 1 else null
        if (startLine != null && startLine > 1) {
            var scanned = 0L
            while ((line ?: 0) < startLine && offset < stat.sizeBytes && scanned < MAX_LINE_SCAN_BYTES) {
                val budget = minOf(MAX_READ_BYTES.toLong(), MAX_LINE_SCAN_BYTES - scanned).toInt()
                if (budget < MIN_READ_BYTES) break
                val chunk = textReader.read(file, stat.sizeBytes, offset, budget)
                if (chunk.text.isEmpty()) break
                var consumedChars = 0
                while (consumedChars < chunk.text.length && (line ?: 0) < startLine) {
                    val newline = chunk.text.indexOf('\n', consumedChars)
                    if (newline < 0) {
                        consumedChars = chunk.text.length
                        break
                    }
                    consumedChars = newline + 1
                    line = (line ?: 0) + 1
                }
                val consumedBytes = utf8Length(chunk.text.substring(0, consumedChars))
                if (consumedBytes == 0) break
                offset += consumedBytes
                scanned += consumedBytes
            }
            if ((line ?: 0) < startLine && offset < stat.sizeBytes) {
                verifyUnchanged(file, stat)
                return scanLimitedResult(stat, environment, identity, offset)
            }
        }
        val chunk = textReader.read(file, stat.sizeBytes, offset, maxBytes.coerceIn(MIN_READ_BYTES, MAX_READ_BYTES))
        val lineBound = maxLines.coerceIn(1, MAX_LINES)
        var end = chunk.text.length
        var newlineCount = 0
        for (index in chunk.text.indices) {
            if (chunk.text[index] == '\n') {
                newlineCount++
                if (newlineCount == lineBound) {
                    end = index + 1
                    break
                }
            }
        }
        val content = chunk.text.substring(0, end)
        val consumed = utf8Length(content)
        val nextOffset = offset + consumed
        val truncated = nextOffset < stat.sizeBytes
        verifyUnchanged(file, stat)
        val newlines = content.count { character -> character == '\n' }
        val lineCount = newlines + if (content.isNotEmpty() && !content.endsWith('\n')) 1 else 0
        val stopReason = when {
            !truncated -> STOP_REASON_EOF
            end < chunk.text.length -> STOP_REASON_LINE_LIMIT
            else -> STOP_REASON_BYTE_LIMIT
        }
        return buildJsonObject {
            base("read_file", environment, identity)
            put("path", stat.path)
            put("revision", stat.revision)
            put("size_bytes", stat.sizeBytes)
            put("offset_bytes", offset)
            put("bytes_read", consumed)
            put("next_offset_bytes", nextOffset)
            put("content", content)
            put("start_line", line?.let { value -> JsonPrimitive(value) } ?: JsonNull)
            put("next_line", line?.let { value -> JsonPrimitive(value + newlines) } ?: JsonNull)
            put("line_count", lineCount)
            put("line_truncated", truncated && content.isNotEmpty() && !content.endsWith('\n'))
            put("start_line_reached", startLine == null || (line ?: 0) >= startLine)
            put("truncated", truncated)
            put("stop_reason", stopReason)
        }
    }

    /**
     * 构造行定位未达标的读取结果。
     *
     * @param stat 读取前的文件元信息
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param offset 已扫描到的字节位置
     * @return 结果字段
     * @author Joker.X
     */
    private fun scanLimitedResult(
        stat: AgentFileStat,
        environment: String,
        identity: String?,
        offset: Long,
    ): JsonObject = buildJsonObject {
        base("read_file", environment, identity)
        put("path", stat.path)
        put("revision", stat.revision)
        put("size_bytes", stat.sizeBytes)
        put("offset_bytes", offset)
        put("bytes_read", 0)
        put("next_offset_bytes", offset)
        put("content", "")
        put("start_line", JsonNull)
        put("next_line", JsonNull)
        put("line_count", 0)
        put("line_truncated", false)
        put("start_line_reached", false)
        put("truncated", true)
        put("stop_reason", STOP_REASON_SCAN_LIMIT)
    }
}
