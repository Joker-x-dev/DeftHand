package com.joker.defthand.feature.ai.api.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 一分钟对应的毫秒数。 */
private const val MINUTE_MILLIS = 60 * 1000L

/** 一小时对应的毫秒数。 */
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS

/** 一天对应的毫秒数。 */
private const val DAY_MILLIS = 24 * HOUR_MILLIS

/** 一周对应的毫秒数。 */
private const val WEEK_MILLIS = 7 * DAY_MILLIS

/** 超过一周后的绝对日期格式。 */
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

/**
 * 会话相对时间的语义化结果。
 *
 * 纯数据表示，不含任何 Android 资源依赖，便于单元测试直接断言；
 * 展示文案在组合阶段结合项目现有相对时间字符串资源解析。
 *
 * @author Joker.X
 */
sealed interface ConversationTimeLabel {

    /**
     * 一分钟以内。
     *
     * @author Joker.X
     */
    data object JustNow : ConversationTimeLabel

    /**
     * 分钟级相对时间。
     *
     * @param value 分钟数
     * @author Joker.X
     */
    data class Minutes(val value: Int) : ConversationTimeLabel

    /**
     * 小时级相对时间。
     *
     * @param value 小时数
     * @author Joker.X
     */
    data class Hours(val value: Int) : ConversationTimeLabel

    /**
     * 天级相对时间。
     *
     * @param value 天数
     * @author Joker.X
     */
    data class Days(val value: Int) : ConversationTimeLabel

    /**
     * 超过一周后的绝对日期。
     *
     * @param text 已格式化的日期文本
     * @author Joker.X
     */
    data class Date(val text: String) : ConversationTimeLabel
}

/**
 * 计算会话更新时间的相对展示语义。
 *
 * 一分钟以内归为「刚刚」，一小时内按分钟、一天内按小时、一周内按天，更早按日期；
 * 未来时间按当前时间处理，避免时钟回拨产生负数。
 *
 * @param updatedAt 会话最后更新时间戳
 * @param now 当前时间戳，由调用方注入以便测试
 * @param zone 绝对日期使用的时区，默认取系统时区
 * @return 相对时间语义
 * @author Joker.X
 */
fun conversationTimeLabel(
    updatedAt: Long,
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): ConversationTimeLabel {
    // 时钟回拨或未来时间统一按刚刚处理。
    val elapsed = (now - updatedAt).coerceAtLeast(0L)
    return when {
        elapsed < MINUTE_MILLIS -> ConversationTimeLabel.JustNow
        elapsed < HOUR_MILLIS -> ConversationTimeLabel.Minutes((elapsed / MINUTE_MILLIS).toInt())
        elapsed < DAY_MILLIS -> ConversationTimeLabel.Hours((elapsed / HOUR_MILLIS).toInt())
        elapsed < WEEK_MILLIS -> ConversationTimeLabel.Days((elapsed / DAY_MILLIS).toInt())
        else -> ConversationTimeLabel.Date(
            DATE_FORMATTER.format(Instant.ofEpochMilli(updatedAt).atZone(zone)),
        )
    }
}
