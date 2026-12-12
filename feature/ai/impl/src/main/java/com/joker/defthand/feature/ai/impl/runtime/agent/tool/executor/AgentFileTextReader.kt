package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文本分块读取结果。
 *
 * [bytesConsumed] 只统计完整解码并输出成文本的字符所占字节，字节游标因此不会停在半个 UTF-8 字符中间；
 * [eof] 表示本次读取已到文件末尾，且没有剩余未解码字节。
 *
 * @param text 解码后的文本
 * @param bytesConsumed 已消费的字节数
 * @param eof 是否到达文件末尾
 * @author Joker.X
 */
internal data class AgentFileTextChunk(
    val text: String,
    val bytesConsumed: Int,
    val eof: Boolean,
)

/**
 * 有界 UTF-8 文本读取器。
 *
 * 按字节窗口读取并按需解码：窗口内出现二进制字节时拒绝读取，解码失败按非 UTF-8 文本拒绝，
 * 单个字符跨越窗口边界时保留未消费字节交给下一次读取。读取器不整份加载文件，读文件与
 * 精确替换的体积上限由调用方按工具契约控制。
 *
 * 字节游标按实际输出文本的 UTF-8 字节数推进，避免解码器内部暂存半个字符时游标落后导致重复读取。
 *
 * @author Joker.X
 */
internal class AgentFileTextReader(
    private val decoderFactory: () -> CharsetDecoder = {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    },
) {

    /**
     * 读取一段文本。
     *
     * @param file 目标文件
     * @param sizeBytes 文件总字节数
     * @param offset 起始字节位置
     * @param maxBytes 本次读取的字节上限
     * @return 分块读取结果
     * @throws AgentFileToolException 内容含二进制字节、不是有效 UTF-8、字节位置落在字符中间或文件已变化时
     * @author Joker.X
     */
    fun read(
        file: File,
        sizeBytes: Long,
        offset: Long,
        maxBytes: Int,
    ): AgentFileTextChunk {
        require(offset >= 0) { "字节位置不能为负" }
        val limit = maxBytes.coerceIn(1, MAX_TEXT_CHUNK_BYTES)
        val remaining = (sizeBytes - offset).coerceAtLeast(0L)
        val bytes = readWindow(file, offset, minOf(limit.toLong(), remaining).toInt())
        if (bytes.any { byte -> byte == BINARY_BYTE }) {
            throw AgentFileToolException(
                AgentToolErrorCodes.BINARY_FILE,
                "文件包含二进制内容，不能按文本读取；图片请使用 read_image。",
            )
        }
        if (bytes.isEmpty()) {
            if (offset < sizeBytes) {
                throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件在读取期间已变化，请重新读取。")
            }
            return AgentFileTextChunk(text = "", bytesConsumed = 0, eof = true)
        }
        val eof = offset + bytes.size >= sizeBytes
        val input = ByteBuffer.wrap(bytes)
        val output = CharBuffer.allocate(maxBytes.coerceIn(2, MAX_TEXT_CHUNK_BYTES))
        val decoder = decoderFactory()
        var result = decoder.decode(input, output, eof)
        if (eof && result.isUnderflow) {
            result = decoder.flush(output)
        }
        if (result.isError) {
            throw AgentFileToolException(
                AgentToolErrorCodes.NOT_UTF8_TEXT,
                "内容不是有效 UTF-8 文本，或字节位置落在字符中间；使用上次返回的 next_offset_bytes 续读。",
            )
        }
        output.flip()
        val text = output.toString()
        val consumedBytes = text.toByteArray(Charsets.UTF_8).size
        if (consumedBytes == 0) {
            throw AgentFileToolException(
                AgentToolErrorCodes.READ_LIMIT_TOO_SMALL,
                "字节上限不足以解码一个完整字符；将 max_bytes 提高到至少 4 字节。",
            )
        }
        return AgentFileTextChunk(
            text = text,
            bytesConsumed = consumedBytes,
            eof = eof && consumedBytes == bytes.size,
        )
    }

    /**
     * 读取一个字节窗口。
     *
     * @param file 目标文件
     * @param offset 起始字节位置
     * @param length 读取长度
     * @return 实际读取的字节
     * @throws AgentFileToolException 文件不可读或读取失败时
     * @author Joker.X
     */
    private fun readWindow(file: File, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        return try {
            RandomAccessFile(file, "r").use { input ->
                input.seek(offset)
                val buffer = ByteArray(length)
                var count = 0
                while (count < length) {
                    val read = input.read(buffer, count, length - count)
                    if (read < 0) break
                    count += read
                }
                if (count == length) buffer else buffer.copyOf(count)
            }
        } catch (_: SecurityException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权：" + file.name)
        } catch (failure: java.io.IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件读取失败：" + file.name, cause = failure)
        }
    }

    private companion object {

        /** 单次解码窗口的最大字节数，与读文件工具的字节预算一致。 */
        const val MAX_TEXT_CHUNK_BYTES = 16_000

        /** 二进制判定使用的空字节。 */
        const val BINARY_BYTE: Byte = 0
    }
}
