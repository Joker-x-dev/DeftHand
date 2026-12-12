package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 文件检索。
 *
 * 在沙箱内的目录中按路径模式查找文件（`glob_files`）或按字面文本检索内容（`grep_files`）。
 * 遍历按名称排序的深度优先顺序进行，保证同一目录状态下结果顺序稳定；每次调用受条目数、
 * 字节数与时间预算约束，续查游标记录「已扫描文件序号 + 文件内已返回行号」并绑定查询条件签名，
 * 条件变化时返回 STALE_CURSOR；目录内容在续查期间变化时结果可能偏移，partial 表示未覆盖全部候选。
 *
 * 二进制文件、非 UTF-8 文本、符号链接与超限文件按原因跳过并计入 skipped，结果中的 partial
 * 表示本次没有覆盖全部候选，不能据此断言检索完成。
 *
 * @param sandbox 文件访问沙箱
 * @param nanoTime 时间源，用于预算判定
 * @author Joker.X
 */
internal class AgentFileSearch(
    private val sandbox: AgentFileSandbox,
    private val nanoTime: () -> Long = System::nanoTime,
) {

    /**
     * 按路径模式查找文件。
     *
     * @param path 搜索目录，空值表示工作目录
     * @param pattern 相对路径模式
     * @param limit 结果条数上限
     * @param cursor 续查游标
     * @param includeHidden 是否包含隐藏项
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun globFiles(
        path: String?,
        pattern: String,
        limit: Int,
        cursor: String?,
        includeHidden: Boolean,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        val matcher = AgentFileGlob(pattern)
        val root = searchRoot(path, cwd)
        val signature = signature("glob_files", root, pattern, null, includeHidden, true)
        val resume = cursor?.takeIf(String::isNotEmpty)?.let { value -> decodeCursor(value, signature) }
        val collected = collectFiles(root, includeHidden)
        val candidates = collected.files.filter { entry -> matcher.matches(entry.relativePath) }
        val startIndex = (resume?.index ?: 0).coerceAtMost(candidates.size)
        val pageSize = limit.coerceIn(1, MAX_RESULT_LIMIT)
        val selected = candidates.drop(startIndex).take(pageSize)
        val nextIndex = startIndex + selected.size
        val hasMore = nextIndex < candidates.size
        val matches = selected.map { entry ->
            buildJsonObject {
                put("path", entry.file.absolutePath)
                put("relative_path", entry.relativePath)
                put("size_bytes", entry.stat.sizeBytes)
            }
        }
        return buildJsonObject {
            base("glob_files", root, environment, identity)
            put("pattern", pattern)
            put("matches", JsonArray(matches))
            put("count", matches.size)
            put("truncated", hasMore)
            put("partial", hasMore || collected.truncated || collected.skipped.isNotEmpty())
            put("complete", !hasMore && !collected.truncated && collected.skipped.isEmpty())
            put("stop_reason", when {
                hasMore -> STOP_REASON_RESULT_LIMIT
                collected.truncated -> STOP_REASON_ENTRY_LIMIT
                else -> STOP_REASON_COMPLETE
            })
            put("entries_scanned", collected.visited)
            put("bytes_scanned", 0)
            put("skipped_files", collected.skipped.size)
            put("total_skipped", collected.skipped.size)
            put("skipped", skippedJson(collected.skipped))
            put("next_cursor", if (hasMore) JsonPrimitive(encodeCursor(signature, nextIndex, 0)) else JsonNull)
        }
    }

    /**
     * 按字面文本检索文件内容。
     *
     * @param path 搜索目录，空值表示工作目录
     * @param query 检索文本
     * @param glob 文件路径模式
     * @param limit 匹配条数上限
     * @param cursor 续查游标
     * @param caseSensitive 是否区分大小写
     * @param includeHidden 是否包含隐藏项
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @param cwd 工作目录
     * @return 结果字段
     * @author Joker.X
     */
    fun grepFiles(
        path: String?,
        query: String,
        glob: String,
        limit: Int,
        cursor: String?,
        caseSensitive: Boolean,
        includeHidden: Boolean,
        environment: String,
        identity: String?,
        cwd: String?,
    ): JsonObject {
        validateQuery(query)
        val matcher = AgentFileGlob(glob)
        val root = searchRoot(path, cwd)
        val signature = signature("grep_files", root, glob, query, includeHidden, caseSensitive)
        val resume = cursor?.takeIf(String::isNotEmpty)?.let { value -> decodeCursor(value, signature) }
        val collected = collectFiles(root, includeHidden)
        val candidates = collected.files.filter { entry -> matcher.matches(entry.relativePath) }
        val pageSize = limit.coerceIn(1, MAX_RESULT_LIMIT)
        val matches = mutableListOf<JsonObject>()
        val skipped = collected.skipped.toMutableList()
        var index = (resume?.index ?: 0).coerceAtMost(candidates.size)
        var skipLine = resume?.line ?: 0
        var bytesScanned = 0L
        var hasMore = false
        var stopReason = STOP_REASON_COMPLETE
        val startedAt = nanoTime()
        search@ while (index < candidates.size) {
            if (matches.size >= pageSize) {
                hasMore = true
                stopReason = STOP_REASON_RESULT_LIMIT
                break
            }
            if (bytesScanned >= MAX_GREP_BYTES) {
                hasMore = true
                stopReason = STOP_REASON_BYTE_LIMIT
                break
            }
            if (nanoTime() - startedAt >= MAX_SEARCH_NANOS) {
                hasMore = true
                stopReason = STOP_REASON_TIME_LIMIT
                break
            }
            val entry = candidates[index]
            if (entry.stat.sizeBytes > MAX_GREP_FILE_BYTES) {
                skipped += AgentSearchSkip(entry.relativePath, SKIP_FILE_TOO_LARGE)
                index++
                skipLine = 0
                continue
            }
            val lines = try {
                readLines(entry)
            } catch (failure: AgentFileToolException) {
                skipped += AgentSearchSkip(entry.relativePath, failure.code)
                index++
                skipLine = 0
                continue
            }
            bytesScanned += entry.stat.sizeBytes
            val firstLine = if (matches.isEmpty() && skipLine > 0) skipLine + 1 else 1
            for (lineNumber in firstLine..lines.size) {
                val lineText = lines[lineNumber - 1]
                if (!lineText.contains(query, ignoreCase = !caseSensitive)) continue
                val trimmed = if (lineText.length > MAX_MATCH_LINE_CHARS) lineText.take(MAX_MATCH_LINE_CHARS) else lineText
                matches += buildJsonObject {
                    put("path", entry.file.absolutePath)
                    put("relative_path", entry.relativePath)
                    put("line", lineNumber)
                    put("text", trimmed)
                    put("line_truncated", trimmed.length < lineText.length)
                }
                if (matches.size >= pageSize) {
                    hasMore = true
                    stopReason = STOP_REASON_RESULT_LIMIT
                    skipLine = lineNumber
                    break@search
                }
            }
            index++
            skipLine = 0
        }
        val complete = !hasMore && index >= candidates.size && !collected.truncated
        return buildJsonObject {
            base("grep_files", root, environment, identity)
            put("query", query)
            put("glob", glob)
            put("matches", JsonArray(matches))
            put("count", matches.size)
            put("truncated", hasMore)
            put("partial", !complete || skipped.isNotEmpty())
            put("complete", complete && skipped.isEmpty())
            put("stop_reason", stopReason)
            put("entries_scanned", collected.visited)
            put("bytes_scanned", bytesScanned)
            put("skipped_files", skipped.size)
            put("total_skipped", skipped.size)
            put("skipped", skippedJson(skipped))
            put(
                "next_cursor",
                if (hasMore) JsonPrimitive(encodeCursor(signature, index, skipLine)) else JsonNull,
            )
        }
    }

    /**
     * 读取文件内容并按行拆分。
     *
     * @param entry 候选文件
     * @return 行列表
     * @throws AgentFileToolException 内容为二进制、非 UTF-8 或读取失败时
     * @author Joker.X
     */
    private fun readLines(entry: AgentSearchEntry): List<String> {
        val bytes = try {
            entry.file.readBytes()
        } catch (_: SecurityException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_ACCESS_DENIED, "文件访问未授权。")
        } catch (failure: IOException) {
            throw AgentFileToolException(AgentToolErrorCodes.FILE_IO_ERROR, "文件读取失败。", cause = failure)
        }
        if (bytes.any { byte -> byte == 0.toByte() }) {
            throw AgentFileToolException(AgentToolErrorCodes.BINARY_FILE, "文件包含二进制内容。")
        }
        val text = try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_UTF8_TEXT, "文件不是有效 UTF-8 文本。")
        }
        if (text.isEmpty()) return emptyList()
        return text.split('\n')
    }

    /**
     * 解析搜索目录。
     *
     * @param path 目录参数
     * @param cwd 工作目录参数
     * @return 规范化目录
     * @throws AgentFileToolException 目录不存在、不是目录或越界时
     * @author Joker.X
     */
    private fun searchRoot(path: String?, cwd: String?): File {
        val root = sandbox.resolve(path, cwd)
        val stat = AgentFileMetadata.stat(root)
        if (stat.kind != AgentFileKind.DIRECTORY) {
            throw AgentFileToolException(AgentToolErrorCodes.NOT_DIRECTORY, "检索范围必须是目录。")
        }
        return root
    }

    /**
     * 按深度优先顺序收集候选文件。
     *
     * 条目按名称排序，隐藏项按参数过滤；符号链接不跟随并计入跳过原因，深度与条目预算耗尽时
     * 标记为不完整。
     *
     * @param root 搜索目录
     * @param includeHidden 是否包含隐藏项
     * @return 收集结果
     * @author Joker.X
     */
    private fun collectFiles(root: File, includeHidden: Boolean): AgentSearchCollection {
        val files = mutableListOf<AgentSearchEntry>()
        val skipped = mutableListOf<AgentSearchSkip>()
        var visited = 0
        var truncated = false

        fun walk(directory: File, relative: String, depth: Int) {
            val children = directory.listFiles() ?: run {
                skipped += AgentSearchSkip(relative, SKIP_DIRECTORY_UNREADABLE)
                return
            }
            for (child in children.sortedBy { candidate -> candidate.name }) {
                if (!includeHidden && child.name.startsWith('.')) continue
                if (visited >= MAX_ENTRIES) {
                    truncated = true
                    return
                }
                visited++
                val childRelative = if (relative.isEmpty()) child.name else relative + "/" + child.name
                val stat = try {
                    AgentFileMetadata.stat(child)
                } catch (failure: AgentFileToolException) {
                    skipped += AgentSearchSkip(childRelative, failure.code)
                    continue
                }
                when (stat.kind) {
                    AgentFileKind.DIRECTORY -> {
                        if (depth >= MAX_DEPTH) {
                            skipped += AgentSearchSkip(childRelative, SKIP_DEPTH_LIMIT)
                        } else {
                            walk(child, childRelative, depth + 1)
                        }
                    }

                    AgentFileKind.SYMLINK -> skipped += AgentSearchSkip(childRelative, SKIP_SYMLINK)
                    AgentFileKind.OTHER -> skipped += AgentSearchSkip(childRelative, SKIP_NOT_REGULAR_FILE)
                    AgentFileKind.FILE -> files += AgentSearchEntry(childRelative, child, stat)
                }
                if (truncated) return
            }
        }

        walk(root, "", 0)
        return AgentSearchCollection(files, skipped, visited, truncated)
    }

    /**
     * 校验检索词。
     *
     * @param query 检索文本
     * @author Joker.X
     */
    private fun validateQuery(query: String) {
        if (query.isEmpty() || query.length > MAX_QUERY_CHARS || query.indexOf('\n') >= 0 || query.indexOf('\r') >= 0) {
            throw AgentFileToolException(
                AgentToolErrorCodes.INVALID_QUERY,
                "检索词必须为 1 到 500 个字符的单行文本。",
            )
        }
    }

    /**
     * 计算查询条件签名。
     *
     * @param tool 工具名
     * @param root 搜索目录
     * @param pattern 路径模式
     * @param query 检索词
     * @param includeHidden 是否包含隐藏项
     * @param caseSensitive 是否区分大小写
     * @return 十六进制摘要
     * @author Joker.X
     */
    private fun signature(
        tool: String,
        root: File,
        pattern: String,
        query: String?,
        includeHidden: Boolean,
        caseSensitive: Boolean,
    ): String {
        val text = listOf(
            tool,
            root.absolutePath,
            pattern,
            query.orEmpty(),
            includeHidden.toString(),
            caseSensitive.toString(),
        ).joinToString(separator = "\u0000")
        return MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    /**
     * 编码续查游标。
     *
     * @param signature 查询条件签名
     * @param index 已扫描的候选文件序号
     * @param line 当前文件内已返回的行号
     * @return 不透明游标
     * @author Joker.X
     */
    private fun encodeCursor(signature: String, index: Int, line: Int): String {
        val payload = buildJsonObject {
            put("v", CURSOR_VERSION)
            put("signature", signature)
            put("index", index)
            put("line", line)
        }
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
        if (encoded.length > MAX_CURSOR_CHARS) {
            throw AgentFileToolException(AgentToolErrorCodes.CURSOR_LIMIT, "检索范围过深，请选择更小的目录。")
        }
        return encoded
    }

    /**
     * 解码续查游标。
     *
     * @param cursor 不透明游标
     * @param signature 当前查询条件签名
     * @return 续查位置
     * @throws AgentFileToolException 游标非法或与查询条件不一致时
     * @author Joker.X
     */
    private fun decodeCursor(cursor: String, signature: String): AgentSearchCursor {
        if (cursor.length > MAX_CURSOR_CHARS) {
            throw AgentFileToolException(AgentToolErrorCodes.CURSOR_LIMIT, "游标超过长度上限。")
        }
        val decoded = try {
            Base64.getUrlDecoder().decode(cursor)
        } catch (_: IllegalArgumentException) {
            throw staleCursor("游标无法解析；从头重新检索。")
        }
        val payload = try {
            Json.parseToJsonElement(String(decoded, Charsets.UTF_8)) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: throw staleCursor("游标无法解析；从头重新检索。")
        val version = payload["v"]?.jsonPrimitive?.intOrNull
        val storedSignature = payload["signature"]?.jsonPrimitive?.contentOrNull
        if (version != CURSOR_VERSION || storedSignature != signature) {
            throw staleCursor("查询条件已变化，游标失效；保持参数一致或从头重新检索。")
        }
        val index = payload["index"]?.jsonPrimitive?.intOrNull ?: throw staleCursor("游标缺少位置信息；从头重新检索。")
        val line = payload["line"]?.jsonPrimitive?.intOrNull ?: 0
        if (index < 0 || line < 0) throw staleCursor("游标位置非法；从头重新检索。")
        return AgentSearchCursor(index, line)
    }

    /**
     * 构造游标失效异常。
     *
     * @param message 失败说明
     * @return 游标失效异常
     * @author Joker.X
     */
    private fun staleCursor(message: String): AgentFileToolException =
        AgentFileToolException(AgentToolErrorCodes.STALE_CURSOR, message)

    /**
     * 转换跳过项为结果载荷。
     *
     * @param skipped 跳过项
     * @return 跳过项数组
     * @author Joker.X
     */
    private fun skippedJson(skipped: List<AgentSearchSkip>): JsonArray = JsonArray(
        skipped.take(MAX_REPORTED_SKIPS).map { entry ->
            buildJsonObject {
                put("relative_path", entry.relativePath)
                put("reason", entry.reason)
            }
        },
    )

    /**
     * 追加结果共用字段。
     *
     * @param tool 工具名
     * @param root 搜索目录
     * @param environment 请求环境标识
     * @param identity 请求执行身份
     * @author Joker.X
     */
    private fun JsonObjectBuilder.base(
        tool: String,
        root: File,
        environment: String,
        identity: String?,
    ) {
        put("tool", tool)
        put("environment", environment)
        put("identity", AgentFileToolEnvironment.EFFECTIVE_IDENTITY)
        put("path", root.absolutePath)
        if (!identity.isNullOrBlank() && identity != AgentFileToolEnvironment.EFFECTIVE_IDENTITY) {
            put("requested_identity", identity)
        }
    }

    private companion object {

        /** 单次结果条数上限。 */
        const val MAX_RESULT_LIMIT = 200

        /** 单次遍历的条目预算。 */
        const val MAX_ENTRIES = 4_000

        /** 目录遍历深度上限。 */
        const val MAX_DEPTH = 16

        /** 单次检索的字节预算。 */
        const val MAX_GREP_BYTES = 1024 * 1024L

        /** 单个文件参与内容检索的体积上限。 */
        const val MAX_GREP_FILE_BYTES = 512 * 1024L

        /** 单次检索的时间预算。 */
        const val MAX_SEARCH_NANOS = 5_000_000_000L

        /** 检索词字符上限。 */
        const val MAX_QUERY_CHARS = 500

        /** 单条命中行返回的字符上限。 */
        const val MAX_MATCH_LINE_CHARS = 300

        /** 游标版本。 */
        const val CURSOR_VERSION = 1

        /** 游标字符上限，与工具 Schema 一致。 */
        const val MAX_CURSOR_CHARS = 16_384

        /** 结果中报告的跳过项上限。 */
        const val MAX_REPORTED_SKIPS = 10

        /** 完成全部候选。 */
        const val STOP_REASON_COMPLETE = "complete"

        /** 因结果条数上限停止。 */
        const val STOP_REASON_RESULT_LIMIT = "result_limit"

        /** 因条目预算停止。 */
        const val STOP_REASON_ENTRY_LIMIT = "entry_limit"

        /** 因字节预算停止。 */
        const val STOP_REASON_BYTE_LIMIT = "byte_limit"

        /** 因时间预算停止。 */
        const val STOP_REASON_TIME_LIMIT = "time_limit"

        /** 符号链接不跟随。 */
        const val SKIP_SYMLINK = "SYMLINK_NOT_FOLLOWED"

        /** 目录不可读。 */
        const val SKIP_DIRECTORY_UNREADABLE = "DIRECTORY_UNREADABLE"

        /** 深度超限。 */
        const val SKIP_DEPTH_LIMIT = "DEPTH_LIMIT"

        /** 不是普通文件。 */
        const val SKIP_NOT_REGULAR_FILE = "NOT_REGULAR_FILE"

        /** 文件超过内容检索上限。 */
        const val SKIP_FILE_TOO_LARGE = "FILE_TOO_LARGE"
    }
}

/**
 * 检索命中的候选文件。
 *
 * @param relativePath 相对于搜索目录的路径
 * @param file 文件句柄
 * @param stat 文件元信息
 * @author Joker.X
 */
internal data class AgentSearchEntry(
    val relativePath: String,
    val file: File,
    val stat: AgentFileStat,
)

/**
 * 检索跳过的条目。
 *
 * @param relativePath 相对于搜索目录的路径
 * @param reason 跳过原因码
 * @author Joker.X
 */
internal data class AgentSearchSkip(
    val relativePath: String,
    val reason: String,
)

/**
 * 检索遍历结果。
 *
 * @param files 候选文件，按深度优先与名称顺序排列
 * @param skipped 跳过项
 * @param visited 已访问条目数
 * @param truncated 是否因条目预算未遍历完
 * @author Joker.X
 */
internal data class AgentSearchCollection(
    val files: List<AgentSearchEntry>,
    val skipped: List<AgentSearchSkip>,
    val visited: Int,
    val truncated: Boolean,
)

/**
 * 续查位置。
 *
 * @param index 已扫描的候选文件序号
 * @param line 当前文件内已返回的行号，0 表示从文件开头开始
 * @author Joker.X
 */
internal data class AgentSearchCursor(
    val index: Int,
    val line: Int,
)
