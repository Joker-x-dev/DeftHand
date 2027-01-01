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
 * `source=usage_events`，不把它当成系统精确统计。
 *
 * 结果属于个人使用数据，标记为敏感。
 *
 * @param source 使用事件来源
 * @author Joker.X
 */
internal class AppUsageSummaryToolHandler(
    private val source: AgentUsageSource,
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
        val records = when (val read = source.read(sinceMillis)) {
            AgentUsageRead.Denied -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.APP_USAGE_ACCESS_REQUIRED,
                message = "请在系统设置中为 DeftHand 开启使用情况访问权。",
            ) { put("required_capability", "usage_access") }
            AgentUsageRead.Unavailable -> return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "系统暂时无法提供使用记录，请解锁设备后重试。",
            )
            is AgentUsageRead.Granted -> read.events
        }
        val entries = AgentUsageEventParser.summarize(records, sinceMillis, limit)
        if (entries.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "使用情况事件流中没有可用记录；请放宽统计范围。",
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

    /** 工具名与查询范围。 */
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
 * 使用系统前后台事件配对统计，不持久化原始记录。
 *
 * @author Joker.X
 */
internal object AgentUsageEventParser {

    /** 数据来源标记。 */
    const val SOURCE = "usage_events"

    /** 记录一次前台恢复的重叠保护上限，超过视为缺少配对事件。 */
    private const val MAX_OPEN_SESSION_MILLIS = 4 * 3_600_000L

    /**
     * 按前台恢复与离开事件累加应用前台时长。
     *
     * @param output 按时间排列的使用事件
     * @param sinceMillis 统计起点
     * @param limit 最多返回数量
     * @return 按前台时长倒序的应用列表
     * @author Joker.X
     */
    fun summarize(output: List<AgentUsageEvent>, sinceMillis: Long, limit: Int): List<AgentUsageEntry> {
        val started = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        output.forEach { event ->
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
     * @param output 按时间排列的使用事件
     * @param sinceMillis 统计起点
     * @param packageFilter 可选包名过滤
     * @param limit 最多返回数量
     * @return 按时间倒序的应用活动列表
     * @author Joker.X
     */
    fun latestResumes(
        output: List<AgentUsageEvent>,
        sinceMillis: Long,
        packageFilter: String?,
        limit: Int,
    ): List<AgentUsageEvent> = output
        .filter { event -> event.type == "ACTIVITY_RESUMED" }
        .filter { event -> event.timeMillis >= sinceMillis }
        .filter { event -> packageFilter == null || event.packageName == packageFilter }
        .groupBy { event -> event.packageName }
        .map { (packageName, list) -> AgentUsageEvent(packageName, list.maxOf { it.timeMillis }, "ACTIVITY_RESUMED") }
        .sortedByDescending { event -> event.timeMillis }
        .take(limit)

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
