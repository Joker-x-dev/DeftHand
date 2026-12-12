package com.joker.defthand.feature.ai.api.model

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 会话相对时间语义测试。
 *
 * 覆盖一分钟、一小时、一天、一周的边界，以及未来时间与绝对日期的时区处理。
 * 时间戳与当前时间均由用例注入，不依赖系统时钟。
 *
 * @author Joker.X
 */
class ConversationTimeLabelTest {

    /** 固定时区，保证绝对日期结果可重复。 */
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 基准时刻，取一个整点便于推算。 */
    private val now: Long = ZonedDateTime.of(2026, 11, 4, 12, 0, 0, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun justNowWithinOneMinute() {
        assertEquals(
            ConversationTimeLabel.JustNow,
            conversationTimeLabel(now - 30_000L, now, zone),
        )
    }

    @Test
    fun justNowAtExactNow() {
        assertEquals(
            ConversationTimeLabel.JustNow,
            conversationTimeLabel(now, now, zone),
        )
    }

    @Test
    fun minutesBelowOneHour() {
        assertEquals(
            ConversationTimeLabel.Minutes(59),
            conversationTimeLabel(now - 59 * 60_000L, now, zone),
        )
    }

    @Test
    fun exactlyOneHourFallsToHours() {
        assertEquals(
            ConversationTimeLabel.Hours(1),
            conversationTimeLabel(now - 60 * 60_000L, now, zone),
        )
    }

    @Test
    fun hoursBelowOneDay() {
        assertEquals(
            ConversationTimeLabel.Hours(23),
            conversationTimeLabel(now - 23 * 3_600_000L, now, zone),
        )
    }

    @Test
    fun exactlyOneDayFallsToDays() {
        assertEquals(
            ConversationTimeLabel.Days(1),
            conversationTimeLabel(now - 24 * 3_600_000L, now, zone),
        )
    }

    @Test
    fun daysBelowOneWeek() {
        assertEquals(
            ConversationTimeLabel.Days(6),
            conversationTimeLabel(now - 6 * 86_400_000L, now, zone),
        )
    }

    @Test
    fun exactlyOneWeekFallsToDate() {
        assertEquals(
            ConversationTimeLabel.Date("2026-10-28"),
            conversationTimeLabel(now - 7 * 86_400_000L, now, zone),
        )
    }

    @Test
    fun olderThanOneWeekUsesDate() {
        assertEquals(
            ConversationTimeLabel.Date("2026-09-01"),
            conversationTimeLabel(
                ZonedDateTime.of(2026, 9, 1, 8, 0, 0, 0, zone).toInstant().toEpochMilli(),
                now,
                zone,
            ),
        )
    }

    @Test
    fun futureTimeIsJustNow() {
        assertEquals(
            ConversationTimeLabel.JustNow,
            conversationTimeLabel(now + 3_600_000L, now, zone),
        )
    }
}
