package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 当前上下文查询工具执行器。
 *
 * 返回设备本地时间、时区、星期与最近一次系统位置。位置只读取已有结果，不主动唤醒定位；
 * 缺少定位权限或定位关闭时给出明确状态，不返回伪造坐标。时间与位置同属个人上下文，
 * 结果标记为敏感。
 *
 * @param facts 设备能力读取接口
 * @author Joker.X
 */
internal class GetCurrentContextToolHandler(
    private val facts: AgentDeviceFacts,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 读取当前上下文。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val localTime = ZonedDateTime.now().truncatedTo(ChronoUnit.SECONDS)
        return AgentToolOutcome.success(sensitive = true) {
            put("datetime", localTime.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            put("timezone", localTime.zone.id)
            put("weekday", localTime.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE))
            put("epoch_millis", localTime.toInstant().toEpochMilli())
            put("location", facts.latestLocation().toJson())
        }
    }

    /**
     * 构造位置 JSON。
     *
     * @return 位置描述
     * @author Joker.X
     */
    private fun AgentLocationSample.toJson() = buildJsonObject {
        when (val sample = this@toJson) {
            is AgentLocationSample.Available -> {
                put("status", STATUS_AVAILABLE)
                put("latitude", roundCoordinate(sample.latitude))
                put("longitude", roundCoordinate(sample.longitude))
                put("accuracy_m", sample.accuracyMeters?.roundToInt())
                put("age_s", sample.ageMillis / 1_000L)
            }

            is AgentLocationSample.Unavailable -> put("status", sample.status)
        }
    }

    /**
     * 按 5 位小数取整坐标。
     *
     * @param value 坐标
     * @return 取整后的坐标
     * @author Joker.X
     */
    private fun roundCoordinate(value: Double): Double = round(value * COORDINATE_SCALE) / COORDINATE_SCALE

    /** 工具名与坐标精度。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_current_context"

        /** 位置可用的状态值。 */
        const val STATUS_AVAILABLE = "available"

        /** 坐标取整倍数。 */
        private const val COORDINATE_SCALE = 100_000.0
    }
}
