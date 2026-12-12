package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 文件工具操作的共用支撑。
 *
 * 集中承载与工具 Schema 对齐的字节上限、普通文件与版本校验、UTF-8 编解码和内容摘要，
 * 供读取、写入、替换与目录列举四类操作复用同一份边界规则。
 *
 * @author Joker.X
 */
internal object AgentFileOperationSupport {

    /** 单次读取的字节上限。 */
    const val MAX_READ_BYTES = 16_000

    /** 字节上限的最小可用值。 */
    const val MIN_READ_BYTES = 4

    /** 按行定位时的最大扫描字节数。 */
    const val MAX_LINE_SCAN_BYTES = 256 * 1024L

    /** 结果行数上限。 */
    const val MAX_LINES = 2_000

    /** 精确替换与覆盖写入的单文件上限。 */
    const val MAX_EDIT_BYTES = 512 * 1024L

    /** 单次写入的字符上限，与工具 Schema 一致。 */
    const val MAX_WRITE_CHARS = 524_288

    /** 目录单页条目上限。 */
    const val MAX_DIRECTORY_PAGE = 200

    /** 目录枚举位置上限。 */
    const val MAX_DIRECTORY_POSITION = 1_000_000

    /** 目录输出字符预算。 */
    const val MAX_DIRECTORY_JSON_CHARS = 16_000

    /** 暂存文件前缀。 */
    const val TEMP_FILE_PREFIX = ".agent-write-"

    /** 暂存文件后缀。 */
    const val TEMP_FILE_SUFFIX = ".tmp"

    /** 追加写入方式。 */
    const val WRITE_MODE_APPEND = "append"

    /** 覆盖写入方式。 */
    const val WRITE_MODE_OVERWRITE = "overwrite"

    /** 读取到文件末尾。 */
    const val STOP_REASON_EOF = "eof"

    /** 因行数上限停止。 */
    const val STOP_REASON_LINE_LIMIT = "line_limit"

    /** 因字节预算停止。 */
    const val STOP_REASON_BYTE_LIMIT = "byte_limit"

    /** 因行定位扫描预算停止。 */
    const val STOP_REASON_SCAN_LIMIT = "scan_limit"

    /** 因条目数上限停止。 */
    const val STOP_REASON_ENTRY_LIMIT = "entry_limit"

    /** 因输出字符预算停止。 */
    const val STOP_REASON_OUTPUT_LIMIT = "output_limit"

    /**
     * 读取整份文件，体积受编辑上限约束。
     *
     * @param file 目标文件
     * @param sizeBytes 预期字节数
     * @return 文件内容
     * @author Joker.X
     */
    internal fun readAllBytes(file: File, sizeBytes: Long): ByteArray {
        if (sizeBytes > MAX_EDIT_BYTES) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_TOO_LARGE, "文件超过当前工具处理上限。")
        }
        val bytes = try {
            file.readBytes()
        } catch (_: SecurityException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件读取失败。", cause = failure)
        }
        if (bytes.size > MAX_EDIT_BYTES) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_TOO_LARGE, "文件超过当前工具处理上限。")
        }
        return bytes
    }

    /**
     * 严格解码 UTF-8 文本。
     *
     * @param bytes 文件内容
     * @return 解码后的文本
     * @author Joker.X
     */
    internal fun decodeStrictText(bytes: ByteArray): String {
        if (bytes.any { byte -> byte == 0.toByte() }) {
            throw AgentFileToolException(AgentToolErrorCodes.BINARY_FILE, "文件包含二进制内容，不能按文本编辑。")
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_UTF8_TEXT, "文件不是有效 UTF-8 文本，未做修改。")
        }
    }

    /**
     * 编码待写入文本。
     *
     * @param content 文本内容
     * @return UTF-8 字节
     * @author Joker.X
     */
    internal fun encodeContent(content: String): ByteArray {
        if (content.length > MAX_WRITE_CHARS) {
            throw AgentFileToolException(AgentToolErrorCodes.CONTENT_TOO_LARGE, "单次写入文本超过 512 KiB 上限。")
        }
        if (!Charsets.UTF_8.newEncoder().canEncode(content)) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_UTF8_TEXT, "文本包含无效 Unicode 字符。")
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_EDIT_BYTES) {
            throw AgentFileToolException(AgentToolErrorCodes.CONTENT_TOO_LARGE, "单次写入内容超过 512 KiB 上限。")
        }
        return bytes
    }

    /**
     * 计算字符串的 UTF-8 字节数。
     *
     * @param content 文本
     * @return 字节数
     * @author Joker.X
     */
    internal fun utf8Length(content: String): Int = content.toByteArray(Charsets.UTF_8).size

    /**
     * 计算内容摘要。
     *
     * @param bytes 内容
     * @return 十六进制摘要
     * @author Joker.X
     */
    internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }

    /**
     * 解析普通文件并校验版本。
     *
     * @param file 目标路径
     * @param tool 工具名，用于失败说明
     * @return 文件元信息
     * @author Joker.X
     */
    internal fun regularFile(file: File, tool: String): AgentFileStat {
        val stat = AgentFileMetadata.stat(file)
        if (stat.kind != AgentFileKind.FILE) {
            throw AgentFileToolException(
                AgentToolErrorCodes.NOT_REGULAR_FILE,
                tool + " 只处理普通文件；目录请使用 list_directory。",
            )
        }
        return stat
    }

    /**
     * 校验期望版本。
     *
     * @param stat 当前元信息
     * @param expectedRevision 期望版本
     * @author Joker.X
     */
    internal fun requireRevision(stat: AgentFileStat, expectedRevision: String?) {
        if (expectedRevision != null && stat.revision != expectedRevision) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件已变化，请重新读取。")
        }
    }

    /**
     * 校验操作期间文件未变化。
     *
     * @param file 目标路径
     * @param stat 操作前的元信息
     * @author Joker.X
     */
    internal fun verifyUnchanged(file: File, stat: AgentFileStat) {
        if (AgentFileMetadata.revision(file) != stat.revision) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_CHANGED, "文件在操作期间已变化，请重试。")
        }
    }

    /**
     * 读取元信息，目标不存在时返回 null。
     *
     * @param file 目标路径
     * @return 元信息，目标不存在时为 null
     * @author Joker.X
     */
    internal fun statOrNull(file: File): AgentFileStat? = try {
        AgentFileMetadata.stat(file)
    } catch (failure: AgentFileToolException) {
        if (failure.code == AgentToolErrorCodes.FILE_NOT_FOUND) null else throw failure
    }

    /**
     * 构造参数错误。
     *
     * @param message 失败说明
     * @return 参数错误异常
     * @author Joker.X
     */
    internal fun invalidArgument(message: String): AgentFileToolException =
        AgentFileToolException(AgentToolErrorCodes.INVALID_ARGUMENTS, message)
}
