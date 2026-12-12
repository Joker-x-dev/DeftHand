package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * get_logcat 工具参数。
 *
 * @param query 匹配文本
 * @param maxLines 返回行数上限
 * @param scanLines 采集行数
 * @param pid 进程号
 * @param tag 精确日志 tag
 * @param level 最低优先级
 * @param buffer 日志缓冲区
 * @param since 起始时刻
 * @author Joker.X
 */
@Serializable
internal data class GetLogcatArguments(
    val query: String = "",
    @SerialName("max_lines")
    val maxLines: Int = GetLogcatToolHandler.DEFAULT_MAX_LINES,
    @SerialName("scan_lines")
    val scanLines: Int = GetLogcatToolHandler.DEFAULT_SCAN_LINES,
    val pid: Int? = null,
    val tag: String = "",
    val level: String = GetLogcatToolHandler.DEFAULT_LEVEL,
    val buffer: String = GetLogcatToolHandler.DEFAULT_BUFFER,
    val since: String = "",
)

/**
 * 读取设备日志工具执行器。
 *
 * 参数先按固定规则校验，再由日志契约构造采集命令：进程号、行数、tag、优先级与缓冲区
 * 都只能取已校验的值。采集后按 pid、tag、最低优先级、起始时刻与匹配文本过滤，
 * 结果只描述环形缓冲区的有界样本。
 *
 * 日志包含设备与应用运行信息，结果标记为敏感且不写入日志。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class GetLogcatToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<GetLogcatArguments>(
    name = NAME,
    argumentsSerializer = GetLogcatArguments.serializer(),
) {

    /**
     * 采集并过滤日志。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: GetLogcatArguments): AgentToolOutcome {
        val request = when (
            val validation = AgentLogcatContract.validate(
                query = arguments.query.trim(),
                maxLines = arguments.maxLines,
                scanLines = arguments.scanLines,
                pid = arguments.pid,
                tag = arguments.tag.trim(),
                level = arguments.level.trim().ifEmpty { GetLogcatToolHandler.DEFAULT_LEVEL },
                buffer = arguments.buffer.trim().ifEmpty { GetLogcatToolHandler.DEFAULT_BUFFER },
                since = arguments.since.trim(),
            )
        ) {
            is AgentLogcatValidation.Invalid -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = validation.message,
            )

            is AgentLogcatValidation.Valid -> validation.request
        }
        val run = runner.execute(AgentLogcatContract.buildCommand(request), "读取设备日志")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val result = AgentLogcatContract.parse(request, (run as AgentCommandRun.Accepted).output)
        return AgentToolOutcome.success(sensitive = true) {
            put("buffer", request.buffer)
            put("pid", request.pid)
            put("tag", request.tag.ifEmpty { null })
            put("level", request.level)
            put("since", request.since?.toString())
            put("scan_limit", request.scanLines)
            put("scanned_lines", result.scannedLines)
            put("matched_lines", result.matchedLines)
            put("count", result.lines.size)
            put("lines", buildJsonArray { result.lines.forEach { line -> add(line) } })
            put("has_more", result.hasMore)
            put("scan_limited", result.scanLimited)
            put("capture_truncated", result.captureTruncated)
            put("unparsed_lines", result.unparsedLines)
            put("clipped_lines", result.clippedLines)
            put("truncated", result.truncated)
            put("complete_within_scan", result.completeWithinScan)
            put("history_complete", false)
            put("scan_start", result.scanStart?.toString())
            put("scan_end", result.scanEnd?.toString())
            put("returned_start", result.returnedStart?.toString())
            put("returned_end", result.returnedEnd?.toString())
            put("range_note", NOTE_RANGE)
        }
    }

    /** 工具名与默认取值。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_logcat"

        /** 默认返回行数。 */
        const val DEFAULT_MAX_LINES = 200

        /** 默认采集行数。 */
        const val DEFAULT_SCAN_LINES = 2_000

        /** 默认最低优先级。 */
        const val DEFAULT_LEVEL = "V"

        /** 默认日志缓冲区。 */
        const val DEFAULT_BUFFER = "default"

        /** 样本范围说明。 */
        const val NOTE_RANGE =
            "只查询日志环形缓冲区的有界样本；无匹配不代表更早记录不存在，" +
                "has_more 仅表示样本内仍有匹配未返回。"
    }
}
