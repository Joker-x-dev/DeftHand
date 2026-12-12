package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 应用使用统计参数。
 *
 * @param maxAgeHours 统计小时数，默认 24
 * @param limit 最多返回数量，默认 20
 * @author Joker.X
 */
@Serializable
internal data class AppUsageSummaryArguments(
    @SerialName("max_age_hours")
    val maxAgeHours: Int? = null,
    val limit: Int? = null,
)

/**
 * 应用使用统计工具执行器。
 *
 * 读取使用情况事件流，按「前台恢复 → 前台暂停/停止」配对累加每个应用的前台时长。
 * 事件流只记录状态变化，因此结果是近似值：结果显式标注 `approximate=true` 与
 * `source=dumpsys_events`，不把它当成系统精确统计。
 *
 * 结果属于个人使用数据，标记为敏感。
 *
 * @param runner 特权命令执行接口
 * @author Joker.X
 */
internal class AppUsageSummaryToolHandler(
    private val runner: AgentPrivilegeCommandRunner,
) : AgentToolHandler<AppUsageSummaryArguments>(
    name = NAME,
    argumentsSerializer = AppUsageSummaryArguments.serializer(),
) {

    /**
     * 汇总应用前台时长。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: AppUsageSummaryArguments): AgentToolOutcome {
        val maxAgeHours = (arguments.maxAgeHours ?: DEFAULT_MAX_AGE_HOURS)
            .coerceIn(MIN_MAX_AGE_HOURS, MAX_MAX_AGE_HOURS)
        val limit = (arguments.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val sinceMillis = System.currentTimeMillis() - maxAgeHours * MILLIS_PER_HOUR
        val run = runner.execute(DUMP_USAGE_STATS, "读取使用情况")
        if (run is AgentCommandRun.Rejected) return run.outcome
        val output = (run as AgentCommandRun.Accepted).output
        val entries = AgentUsageEventParser.summarize(output.stdout, sinceMillis, limit)
        if (entries.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "使用情况事件流中没有可用记录；确认特权通道已连接后重试。",
            ) { put("count", 0) }
        }
        return AgentToolOutcome.success(sensitive = true) {
            put("count", entries.size)
            put("window_hours", maxAgeHours)
            put("approximate", true)
            put("source", AgentUsageEventParser.SOURCE)
            put(
                "summary",
                buildJsonArray {
                    entries.forEach { entry ->
                        add(buildJsonObject {
                            put("package_name", entry.packageName)
                            put("foreground_ms", entry.foregroundMillis)
                            put("foreground_minutes", entry.foregroundMillis / 60_000.0)
                        })
                    }
                },
            )
        }
    }

    /** 工具名与命令。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "app_usage_summary"

        /** 默认统计小时数。 */
        const val DEFAULT_MAX_AGE_HOURS = 24

        /** 最小统计小时数。 */
        const val MIN_MAX_AGE_HOURS = 1

        /** 最大统计小时数。 */
        const val MAX_MAX_AGE_HOURS = 168

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 最大返回数量。 */
        const val MAX_LIMIT = 50

        /** 每小时毫秒数。 */
        internal const val MILLIS_PER_HOUR = 3_600_000L

        /** 使用情况转储命令。 */
        private val DUMP_USAGE_STATS: AgentPrivilegeCommand.Program = AgentPrivilegeCommand.program(
            executable = "/system/bin/dumpsys",
            arguments = listOf("usagestats"),
            maxOutputBytes = 4 * 1024 * 1024,
        )
    }
}

/**
 * 单条应用使用统计。
 *
 * @param packageName 包名
 * @param foregroundMillis 前台时长毫秒数
 * @author Joker.X
 */
internal data class AgentUsageEntry(
    val packageName: String,
    val foregroundMillis: Long,
)

/**
 * 使用情况事件流解析。
 *
 * 事件行形如 `time="2026-11-18 08:20:43" type=ACTIVITY_RESUMED package=com.x`；
 * 解析只关心前台恢复与前台离开两类事件，其它类型直接忽略。
 *
 * @author Joker.X
 */
internal object AgentUsageEventParser {

    /** 数据来源标记。 */
    const val SOURCE = "dumpsys_events"

    /** 事件时间字段。 */
    private val TIME_FIELD = Regex("\\btime=\"(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2})\"")

    /** 事件类型字段。 */
    private val TYPE_FIELD = Regex("\\btype=(\\w+)")

    /** 包名字段。 */
    private val PACKAGE_FIELD = Regex("\\bpackage=(\\S+)")

    /** 记录一次前台恢复的重叠保护上限，超过视为缺少配对事件。 */
    private const val MAX_OPEN_SESSION_MILLIS = 4 * 3_600_000L

    /**
     * 按前台恢复与离开事件累加应用前台时长。
     *
     * @param output 转储输出
     * @param sinceMillis 统计起点
     * @param limit 最多返回数量
     * @return 按前台时长倒序的应用列表
     * @author Joker.X
     */
    fun summarize(output: String, sinceMillis: Long, limit: Int): List<AgentUsageEntry> {
        val started = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        events(output).forEach { event ->
            if (event.timeMillis < sinceMillis) return@forEach
            when (event.type) {
                "ACTIVITY_RESUMED" -> started[event.packageName] = event.timeMillis
                "ACTIVITY_PAUSED", "ACTIVITY_STOPPED" -> {
                    val begin = started.remove(event.packageName) ?: return@forEach
                    val elapsed = (event.timeMillis - begin).coerceIn(0L, MAX_OPEN_SESSION_MILLIS)
                    totals[event.packageName] = (totals[event.packageName] ?: 0L) + elapsed
                }
            }
        }
        return totals.entries
            .filter { entry -> entry.value > 0L }
            .sortedByDescending { entry -> entry.value }
            .take(limit)
            .map { entry -> AgentUsageEntry(entry.key, entry.value) }
    }

    /**
     * 读取最近一次前台恢复时间。
     *
     * @param output 转储输出
     * @param sinceMillis 统计起点
     * @param packageFilter 可选包名过滤
     * @param limit 最多返回数量
     * @return 按时间倒序的应用活动列表
     * @author Joker.X
     */
    fun latestResumes(
        output: String,
        sinceMillis: Long,
        packageFilter: String?,
        limit: Int,
    ): List<AgentUsageEvent> = events(output)
        .filter { event -> event.type == "ACTIVITY_RESUMED" }
        .filter { event -> event.timeMillis >= sinceMillis }
        .filter { event -> packageFilter == null || event.packageName == packageFilter }
        .groupBy { event -> event.packageName }
        .map { (packageName, list) -> AgentUsageEvent(packageName, list.maxOf { it.timeMillis }, "ACTIVITY_RESUMED") }
        .sortedByDescending { event -> event.timeMillis }
        .take(limit)

    /**
     * 解析事件行。
     *
     * @param output 转储输出
     * @return 事件列表，无法解析的行被跳过
     * @author Joker.X
     */
    private fun events(output: String): List<AgentUsageEvent> = output.lineSequence()
        .mapNotNull { line -> parseEvent(line.trim()) }
        .toList()

    /**
     * 解析单行事件。
     *
     * @param line 事件行
     * @return 事件，字段不全时返回 null
     * @author Joker.X
     */
    private fun parseEvent(line: String): AgentUsageEvent? {
        val time = TIME_FIELD.find(line)?.groupValues?.get(1) ?: return null
        val type = TYPE_FIELD.find(line)?.groupValues?.get(1) ?: return null
        val packageName = PACKAGE_FIELD.find(line)?.groupValues?.get(1) ?: return null
        val millis = runCatching {
            java.time.LocalDateTime.parse(
                time,
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            ).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        return AgentUsageEvent(packageName = packageName, timeMillis = millis, type = type)
    }
}

/**
 * 单条使用情况事件。
 *
 * @param packageName 包名
 * @param timeMillis 事件发生时刻
 * @param type 事件类型
 * @author Joker.X
 */
internal data class AgentUsageEvent(
    val packageName: String,
    val timeMillis: Long,
    val type: String,
)
