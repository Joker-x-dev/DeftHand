package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 最近应用活动查询参数。
 *
 * @param packageName 可选精确包名
 * @param maxAgeHours 回溯小时数，默认 24
 * @param limit 最多返回数量，默认 20
 * @author Joker.X
 */
@Serializable
internal data class RecentAppActivityArguments(
    @SerialName("package_name")
    val packageName: String? = null,
    @SerialName("max_age_hours")
    val maxAgeHours: Int? = null,
    val limit: Int? = null,
)

/**
 * 最近应用活动工具执行器。
 *
 * 从使用情况事件流中读取最近一次前台恢复时间，按时间倒序返回应用与时刻。
 * 结果属于个人使用数据，标记为敏感。
 *
 * @param source 使用事件来源
 * @author Joker.X
 */
internal class RecentAppActivityToolHandler(
    private val source: AgentUsageSource,
) : AgentToolHandler<RecentAppActivityArguments>(
    name = NAME,
    argumentsSerializer = RecentAppActivityArguments.serializer(),
) {

    /**
     * 读取最近应用活动。
     *
     * @param arguments 工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: RecentAppActivityArguments): AgentToolOutcome {
        val maxAgeHours = (arguments.maxAgeHours ?: DEFAULT_MAX_AGE_HOURS)
            .coerceIn(MIN_MAX_AGE_HOURS, MAX_MAX_AGE_HOURS)
        val limit = (arguments.limit ?: DEFAULT_LIMIT).coerceIn(1, MAX_LIMIT)
        val sinceMillis = System.currentTimeMillis() - maxAgeHours * AppUsageSummaryToolHandler.MILLIS_PER_HOUR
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
        val events = AgentUsageEventParser.latestResumes(
            output = records,
            sinceMillis = sinceMillis,
            packageFilter = arguments.packageName,
            limit = limit,
        )
        if (events.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.STATE_UNAVAILABLE,
                message = "使用情况事件流中没有最近的应用活动；请放宽回溯时长。",
            ) { put("count", 0) }
        }
        return AgentToolOutcome.success(sensitive = true) {
            put("count", events.size)
            put("window_hours", maxAgeHours)
            put(
                "activities",
                buildJsonArray {
                    events.forEach { event ->
                        add(buildJsonObject {
                            put("package_name", event.packageName)
                            put("last_active_at", event.timeMillis)
                            put(
                                "last_active_iso",
                                DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(
                                    Instant.ofEpochMilli(event.timeMillis)
                                        .atZone(ZoneId.systemDefault())
                                        .toOffsetDateTime(),
                                ),
                            )
                        })
                    }
                },
            )
        }
    }

    /** 工具名与查询范围。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "recent_app_activity"

        /** 默认回溯小时数。 */
        const val DEFAULT_MAX_AGE_HOURS = 24

        /** 最小回溯小时数。 */
        const val MIN_MAX_AGE_HOURS = 1

        /** 最大回溯小时数。 */
        const val MAX_MAX_AGE_HOURS = 168

        /** 默认返回数量。 */
        const val DEFAULT_LIMIT = 20

        /** 最大返回数量。 */
        const val MAX_LIMIT = 50

    }
}
