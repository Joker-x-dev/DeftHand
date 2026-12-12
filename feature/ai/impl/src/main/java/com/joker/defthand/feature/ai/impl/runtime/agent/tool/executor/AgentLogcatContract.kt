package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.max
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 日志查询参数。
 *
 * @param query 匹配文本，为空表示不过滤
 * @param maxLines 返回行数上限
 * @param scanLines 采集的最近日志行数
 * @param pid 只匹配该进程，null 表示不限
 * @param tag 精确日志 tag，空串表示不限
 * @param level 最低优先级
 * @param buffer 日志缓冲区
 * @param since 起始时刻，null 表示不限
 * @author Joker.X
 */
internal data class AgentLogcatRequest(
    val query: String,
    val maxLines: Int,
    val scanLines: Int,
    val pid: Int?,
    val tag: String,
    val level: String,
    val buffer: String,
    val since: Instant?,
)

/**
 * 日志查询结果。
 *
 * @param request 查询参数
 * @param scannedLines 解析成功的采集行数
 * @param matchedLines 满足过滤条件的行数
 * @param lines 实际返回的日志行
 * @param hasMore 采集样本内仍有匹配未返回
 * @param scanLimited 采集达到行数上限
 * @param captureTruncated 采集输出被字节上限截断
 * @param unparsedLines 无法解析的采集行数
 * @param clippedLines 单行超长被截断的行数
 * @param scanStart 采集样本起始时刻
 * @param scanEnd 采集样本结束时刻
 * @param returnedStart 返回行起始时刻
 * @param returnedEnd 返回行结束时刻
 * @author Joker.X
 */
internal data class AgentLogcatResult(
    val request: AgentLogcatRequest,
    val scannedLines: Int,
    val matchedLines: Int,
    val lines: List<String>,
    val hasMore: Boolean,
    val scanLimited: Boolean,
    val captureTruncated: Boolean,
    val unparsedLines: Int,
    val clippedLines: Int,
    val scanStart: Instant?,
    val scanEnd: Instant?,
    val returnedStart: Instant?,
    val returnedEnd: Instant?,
) {

    /** 是否有任何形式的截断或未解析内容。 */
    val truncated: Boolean
        get() = captureTruncated || scanLimited || hasMore || clippedLines > 0 || unparsedLines > 0

    /** 采集样本内结果是否完整。 */
    val completeWithinScan: Boolean
        get() = !captureTruncated && !hasMore && clippedLines == 0 && unparsedLines == 0
}

/**
 * 日志查询校验结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentLogcatValidation {

    /**
     * 参数合法。
     *
     * @param request 查询参数
     * @author Joker.X
     */
    data class Valid(val request: AgentLogcatRequest) : AgentLogcatValidation

    /**
     * 参数非法。
     *
     * @param message 拒绝原因
     * @author Joker.X
     */
    data class Invalid(val message: String) : AgentLogcatValidation
}

/**
 * 日志查询参数校验、命令构造与结果解析。
 *
 * 采集命令的每个参数都由本对象生成：进程号与行数来自已校验的整数，tag 必须先满足
 * 标识符正则，缓冲区与优先级来自枚举，匹配文本只作为 logcat 的过滤参数传入，
 * 不进入 shell 文本。因此日志查询既不接受任意命令，也不会因为过滤文本改变命令结构。
 *
 * 结果只描述环形缓冲区内的有界样本：无匹配不代表更早记录不存在，
 * history_complete 恒为 false，避免模型把样本当成全量历史。
 *
 * @author Joker.X
 */
internal object AgentLogcatContract {

    /** 逐行解析用的时间戳格式版本。 */
    const val FORMAT = "epoch"

    /** 单行最大字符数。 */
    const val MAX_LINE_CHARS = 4_000

    /** 返回文本总字符上限。 */
    const val MAX_RESULT_CHARS = 32_000

    /** 允许的最低优先级取值。 */
    val LEVELS = listOf("V", "D", "I", "W", "E", "F", "A")

    /** 允许的日志缓冲区。 */
    val BUFFERS = setOf("main", "system", "crash", "events", "radio", "all", "default")

    /** 日志 tag 允许的字符集合。 */
    private val TAG_PATTERN = Regex("^[A-Za-z0-9_.-]{1,100}$")

    /** epoch 行格式。 */
    private val EPOCH_LINE = Regex(
        "^\\s*(\\d+)\\.(\\d+)\\s+(\\d+)\\s+\\d+\\s+([VDIWEFA])\\s+([^:]+):\\s?.*$",
    )

    /**
     * 校验参数并构造查询。
     *
     * @param query 匹配文本
     * @param maxLines 返回行数上限
     * @param scanLines 采集行数
     * @param pid 进程号
     * @param tag 日志 tag
     * @param level 最低优先级
     * @param buffer 日志缓冲区
     * @param since 起始时刻文本
     * @return 校验结果
     * @author Joker.X
     */
    fun validate(
        query: String,
        maxLines: Int,
        scanLines: Int,
        pid: Int?,
        tag: String,
        level: String,
        buffer: String,
        since: String,
    ): AgentLogcatValidation {
        if (maxLines !in 1..500) return AgentLogcatValidation.Invalid("max_lines 必须在 1 到 500 之间")
        if (scanLines !in 1..10_000) {
            return AgentLogcatValidation.Invalid("scan_lines 必须在 1 到 10000 之间")
        }
        if (pid != null && pid <= 0) return AgentLogcatValidation.Invalid("pid 必须为正整数")
        if (tag.isNotEmpty() && !TAG_PATTERN.matches(tag)) {
            return AgentLogcatValidation.Invalid("tag 只能包含字母、数字、下划线、点或连字符，最长 100 个字符")
        }
        if (level !in LEVELS) return AgentLogcatValidation.Invalid("level 取值无效")
        if (buffer !in BUFFERS) return AgentLogcatValidation.Invalid("buffer 取值无效")
        if (query.length > 200) return AgentLogcatValidation.Invalid("query 最长 200 个字符")
        if (since.length > 64) return AgentLogcatValidation.Invalid("since 最长 64 个字符")
        val sinceInstant = if (since.isEmpty()) null else {
            parseInstant(since)
                ?: return AgentLogcatValidation.Invalid(
                    "since 必须是带时区的 ISO 8601 时间，例如 2026-10-05T08:00:00Z",
                )
        }
        return AgentLogcatValidation.Valid(
            AgentLogcatRequest(
                query = query,
                maxLines = maxLines,
                scanLines = scanLines,
                pid = pid,
                tag = tag,
                level = level,
                buffer = buffer,
                since = sinceInstant,
            ),
        )
    }

    /**
     * 构造日志采集命令。
     *
     * @param request 查询参数
     * @return 特权命令
     * @author Joker.X
     */
    fun buildCommand(request: AgentLogcatRequest): AgentPrivilegeCommand.Program {
        val arguments = mutableListOf("-d", "-v", FORMAT, "-t", request.scanLines.toString())
        arguments += listOf("-b", request.buffer)
        request.pid?.let { pid -> arguments += "--pid=" + pid }
        arguments += if (request.tag.isEmpty()) "*:" + request.level else request.tag + ":" + request.level
        if (request.tag.isNotEmpty()) arguments += "*:S"
        return AgentPrivilegeCommand.program(
            executable = "/system/bin/logcat",
            arguments = arguments,
            maxOutputBytes = 1024 * 1024,
        )
    }

    /**
     * 解析日志输出。
     *
     * @param request 查询参数
     * @param output 命令输出
     * @return 查询结果
     * @author Joker.X
     */
    fun parse(request: AgentLogcatRequest, output: AgentPrivilegeOutput): AgentLogcatResult {
        val rawLines = output.stdout.lineSequence()
            .filter { line -> line.isNotBlank() && !line.startsWith("---------") }
            .toList()
        val parsed = rawLines.mapNotNull(::parseLine)
        val levelIndex = LEVELS.indexOf(request.level)
        val matches = parsed.filter { line ->
            (request.pid == null || line.pid == request.pid) &&
                (request.tag.isEmpty() || line.tag == request.tag) &&
                LEVELS.indexOf(line.level) >= levelIndex &&
                (request.since == null || !line.instant.isBefore(request.since)) &&
                (request.query.isEmpty() || line.raw.contains(request.query, ignoreCase = true))
        }
        var characters = 0
        var clippedLines = 0
        val selected = ArrayList<LogcatLine>()
        for (line in matches.asReversed()) {
            if (selected.size >= request.maxLines) break
            val visible = line.raw.take(MAX_LINE_CHARS)
            if (characters + visible.length > MAX_RESULT_CHARS) break
            if (visible.length < line.raw.length) clippedLines++
            selected += line.copy(raw = visible)
            characters += visible.length
        }
        selected.reverse()
        return AgentLogcatResult(
            request = request,
            scannedLines = parsed.size,
            matchedLines = matches.size,
            lines = selected.map(LogcatLine::raw),
            hasMore = selected.size < matches.size,
            scanLimited = rawLines.size >= request.scanLines,
            captureTruncated = output.truncated,
            unparsedLines = max(0, rawLines.size - parsed.size),
            clippedLines = clippedLines,
            scanStart = parsed.firstOrNull()?.instant,
            scanEnd = parsed.lastOrNull()?.instant,
            returnedStart = selected.firstOrNull()?.instant,
            returnedEnd = selected.lastOrNull()?.instant,
        )
    }

    /**
     * 解析一行 epoch 格式日志。
     *
     * @param raw 原始行
     * @return 解析结果，格式不符时为 null
     * @author Joker.X
     */
    private fun parseLine(raw: String): LogcatLine? {
        val groups = EPOCH_LINE.matchEntire(raw)?.groupValues ?: return null
        val seconds = groups[1].toLongOrNull() ?: return null
        val nanos = groups[2].take(9).padEnd(9, '0').toLongOrNull() ?: return null
        val instant = runCatching { Instant.ofEpochSecond(seconds, nanos) }.getOrNull() ?: return null
        val pid = groups[3].toIntOrNull() ?: return null
        return LogcatLine(
            raw = raw,
            instant = instant,
            pid = pid,
            level = groups[4],
            tag = groups[5].trim(),
        )
    }

    /**
     * 解析带时区的 ISO 8601 时间。
     *
     * @param text 时间文本
     * @return 时刻，无法解析时为 null
     * @author Joker.X
     */
    fun parseInstant(text: String): Instant? {
        val offsetTime = runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
        return offsetTime ?: runCatching { Instant.parse(text) }.getOrNull()
    }

    /**
     * 采集行。
     *
     * @param raw 原始行
     * @param instant 时间戳
     * @param pid 进程号
     * @param level 优先级
     * @param tag 日志 tag
     * @author Joker.X
     */
    private data class LogcatLine(
        val raw: String,
        val instant: Instant,
        val pid: Int,
        val level: String,
        val tag: String,
    )
}
