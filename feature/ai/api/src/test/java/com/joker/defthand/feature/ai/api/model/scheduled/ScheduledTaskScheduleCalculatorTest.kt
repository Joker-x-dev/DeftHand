package com.joker.defthand.feature.ai.api.model.scheduled

import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 定时任务排期计算器测试。
 *
 * 覆盖一次性、日历周期、固定间隔、Cron、安静时段、时区与夏令时切换、漏跑裁决、校验与文案格式化。
 */
class ScheduledTaskScheduleCalculatorTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val newYork = ZoneId.of("America/New_York")

    /** 测试用文案解析：带参数时按序拼接参数，资源标识独立于 Android。 */
    private object PlainTexts : ScheduledTaskTexts {
        override fun get(id: Int, vararg args: Any): String = args.joinToString("|") { it.toString() }

        override fun quantity(id: Int, quantity: Int, vararg args: Any): String =
            args.joinToString("|") { it.toString() }
    }

    private fun ms(zone: ZoneId, year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        ZonedDateTime.of(year, month, day, hour, minute, second, 0, zone).toInstant().toEpochMilli()

    private fun task(
        schedule: ScheduledTaskSchedule,
        quiet: ScheduledTaskQuietHours = ScheduledTaskQuietHours(),
        misfirePolicy: ScheduledTaskMisfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
        windowMinutes: Int = 180,
    ) = ScheduledTask(
        id = "t",
        name = "n",
        prompt = "p",
        schedule = schedule,
        quietHours = quiet,
        misfirePolicy = misfirePolicy,
        misfireWindowMinutes = windowMinutes,
    )

    @Test
    fun onceTriggerReturnsFutureInstantAndNullAfterPassing() {
        val now = ms(shanghai, 2026, 12, 18, 9, 0)
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now + 60_000)
        assertEquals(now + 60_000, ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, now, defaultZone = shanghai))
        assertNull(ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, now + 60_000, defaultZone = shanghai))
        assertNull(
            ScheduledTaskScheduleCalculator.computeNextRunAt(
                ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE),
                now,
                defaultZone = shanghai,
            ),
        )
    }

    @Test
    fun dailyTriggerFiresTodayWhenAheadAndTomorrowWhenPassed() {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 9, minute = 0)
        assertEquals(
            ms(shanghai, 2026, 12, 18, 9, 0),
            ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, ms(shanghai, 2026, 12, 18, 8, 59), defaultZone = shanghai),
        )
        assertEquals(
            ms(shanghai, 2026, 12, 19, 9, 0),
            ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, ms(shanghai, 2026, 12, 18, 9, 0), defaultZone = shanghai),
        )
    }

    @Test
    fun weekdaysSkipWeekends() {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKDAYS, hour = 8, minute = 30)
        val next = ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, ms(shanghai, 2026, 12, 18, 8, 30), defaultZone = shanghai)
        assertEquals(ms(shanghai, 2026, 12, 21, 8, 30), next)
        val local = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(next!!), shanghai)
        assertEquals(java.time.DayOfWeek.MONDAY, local.dayOfWeek)
    }

    @Test
    fun weeklyUsesNearestSelectedWeekdayAndEmptyDaysFallBackToMonday() {
        val schedule = ScheduledTaskSchedule(
            kind = ScheduledTaskTriggerKind.WEEKLY,
            hour = 10,
            minute = 0,
            daysOfWeek = setOf(3, 5),
        )
        val next = ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, ms(shanghai, 2026, 12, 18, 11, 0), defaultZone = shanghai)
        assertEquals(ms(shanghai, 2026, 12, 23, 10, 0), next)
        val empty = schedule.copy(daysOfWeek = emptySet(), hour = 9)
        val fallback = ScheduledTaskScheduleCalculator.computeNextRunAt(empty, ms(shanghai, 2026, 12, 18, 11, 0), defaultZone = shanghai)
        assertEquals(java.time.DayOfWeek.MONDAY, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(fallback!!), shanghai).dayOfWeek)
    }

    @Test
    fun intervalStartsOneStepAfterNowAndClampsToAllowedRange() {
        val now = ms(shanghai, 2026, 12, 18, 9, 0)
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 60)
        assertEquals(now + 60 * 60_000, ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, now, defaultZone = shanghai))
        val tooSmall = schedule.copy(intervalMinutes = 1)
        assertEquals(now + 5 * 60_000, ScheduledTaskScheduleCalculator.computeNextRunAt(tooSmall, now, defaultZone = shanghai))
        val tooLarge = schedule.copy(intervalMinutes = 100_000)
        assertEquals(now + 10080 * 60_000, ScheduledTaskScheduleCalculator.computeNextRunAt(tooLarge, now, defaultZone = shanghai))
    }

    @Test
    fun intervalShiftsForwardAcrossQuietHours() {
        val quiet = ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30)
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 60)
        val now = ms(shanghai, 2026, 12, 18, 22, 30)
        val next = ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, now, quiet, shanghai)
        assertEquals(ms(shanghai, 2026, 12, 19, 7, 30), next)
    }

    @Test
    fun quietHoursWindowHandlesCrossingMidnightAndDisabledState() {
        val quiet = ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30)
        assertTrue(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 23, 0), quiet, shanghai))
        assertTrue(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 19, 7, 29), quiet, shanghai))
        assertFalse(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 19, 7, 30), quiet, shanghai))
        assertFalse(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 22, 59), quiet, shanghai))
        assertFalse(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 23, 0), quiet.copy(enabled = false), shanghai))
        assertFalse(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 23, 0), quiet.copy(endHour = 23, endMinute = 0), shanghai))
        val sameDay = ScheduledTaskQuietHours(enabled = true, startHour = 12, startMinute = 0, endHour = 14, endMinute = 0)
        assertTrue(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 13, 0), sameDay, shanghai))
        assertFalse(ScheduledTaskScheduleCalculator.isInQuietHours(ms(shanghai, 2026, 12, 18, 14, 0), sameDay, shanghai))
    }

    @Test
    fun dailyTriggerSkipsQuietHoursAndLandsOnNextAllowedOccurrence() {
        val quiet = ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30)
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 6, minute = 0)
        // 06:00 每天都落在安静时段内，没有可执行的下一次触发
        assertNull(ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, ms(shanghai, 2026, 12, 18, 8, 0), quiet, shanghai))
        val boundary = schedule.copy(hour = 7, minute = 30)
        assertEquals(
            ms(shanghai, 2026, 12, 19, 7, 30),
            ScheduledTaskScheduleCalculator.computeNextRunAt(boundary, ms(shanghai, 2026, 12, 18, 8, 0), quiet, shanghai),
        )
    }
    @Test
    fun dailyTriggerRespectsDstSpringForwardAndFallBackInNewYork() {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 2, minute = 30, timezoneId = "America/New_York")
        val beforeSpring = ms(newYork, 2026, 3, 7, 12, 0)
        val afterSpring = ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, beforeSpring, defaultZone = shanghai)
        val local = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(afterSpring!!), newYork)
        assertEquals(8, local.dayOfMonth)
        assertEquals(3, local.hour)
        assertEquals(30, local.minute)
        val beforeFall = ms(newYork, 2026, 10, 31, 12, 0)
        val fall = ScheduledTaskScheduleCalculator.computeNextRunAt(
            ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 1, minute = 30, timezoneId = "America/New_York"),
            beforeFall,
            defaultZone = shanghai,
        )
        val fallLocal = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(fall!!), newYork)
        assertEquals(11, fallLocal.monthValue)
        assertEquals(1, fallLocal.dayOfMonth)
        assertEquals(1, fallLocal.hour)
        assertEquals(30, fallLocal.minute)
        assertEquals("-04:00", fallLocal.offset.id)
    }

    @Test
    fun explicitTimezoneOverridesTheDefaultZone() {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 9, minute = 0, timezoneId = "Asia/Tokyo")
        val now = ms(shanghai, 2026, 12, 18, 8, 0)
        val next = ScheduledTaskScheduleCalculator.computeNextRunAt(schedule, now, defaultZone = shanghai)
        assertEquals(ms(ZoneId.of("Asia/Tokyo"), 2026, 12, 19, 9, 0), next)
        assertEquals(ZoneId.of("Asia/Tokyo"), ScheduledTaskScheduleCalculator.resolveZone(schedule, shanghai))
        assertEquals(shanghai, ScheduledTaskScheduleCalculator.resolveZone(schedule.copy(timezoneId = "bad zone"), shanghai))
    }

    @Test
    fun cronParsesListsRangesStepsAndMapsWeekdaySevenToSunday() {
        val parsed = ScheduledTaskScheduleCalculator.parseCron("*/15 8-10 * * 1,3,7")
        assertNotNull(parsed)
        assertEquals(setOf(0, 15, 30, 45), parsed.minutes)
        assertEquals(setOf(8, 9, 10), parsed.hours)
        assertEquals(setOf(1, 3, 0), parsed.daysOfWeek)
        assertNull(ScheduledTaskScheduleCalculator.parseCron("0 9 * *"))
        assertNull(ScheduledTaskScheduleCalculator.parseCron("60 9 * * *"))
        assertNull(ScheduledTaskScheduleCalculator.parseCron("0 24 * * *"))
        assertNull(ScheduledTaskScheduleCalculator.parseCron("0 9 * * abc"))
    }

    @Test
    fun cronNextRunHonorsStepsAndWeekdayOrDayOfMonth() {
        val now = ms(shanghai, 2026, 12, 18, 9, 1)
        val everyFifteen = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "*/15 * * * *")
        assertEquals(ms(shanghai, 2026, 12, 18, 9, 15), ScheduledTaskScheduleCalculator.computeNextRunAt(everyFifteen, now, defaultZone = shanghai))
        val weekdayNine = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 * * 1-5")
        assertEquals(ms(shanghai, 2026, 12, 21, 9, 0), ScheduledTaskScheduleCalculator.computeNextRunAt(weekdayNine, now, defaultZone = shanghai))
        val sunday = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 * * 7")
        val sundayNext = ScheduledTaskScheduleCalculator.computeNextRunAt(sunday, now, defaultZone = shanghai)
        assertEquals(java.time.DayOfWeek.SUNDAY, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(sundayNext!!), shanghai).dayOfWeek)
        val either = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 20 * 5")
        assertEquals(ms(shanghai, 2026, 12, 20, 9, 0), ScheduledTaskScheduleCalculator.computeNextRunAt(either, now, defaultZone = shanghai))
        val noMatch = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 31 2 *")
        assertNull(ScheduledTaskScheduleCalculator.computeNextRunAt(noMatch, now, defaultZone = shanghai))
    }

    @Test
    fun misfireDecidesRunNowCatchUpOrSkipByDelayWindowQuietAndPolicy() {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0)
        val scheduled = ms(shanghai, 2026, 12, 18, 22, 0)
        val texts = PlainTexts
        val normal = task(schedule)
        assertEquals(
            ScheduledTaskScheduleCalculator.MisfireDecision.RunNow,
            ScheduledTaskScheduleCalculator.evaluateMisfire(normal, scheduled, scheduled + 120_000, shanghai, texts),
        )
        assertEquals(
            ScheduledTaskScheduleCalculator.MisfireDecision.RunCatchUp,
            ScheduledTaskScheduleCalculator.evaluateMisfire(normal, scheduled, scheduled + 121_000, shanghai, texts),
        )
        assertTrue(
            ScheduledTaskScheduleCalculator.evaluateMisfire(normal, scheduled, scheduled + 181 * 60_000, shanghai, texts)
                is ScheduledTaskScheduleCalculator.MisfireDecision.Skip,
        )
        assertTrue(
            ScheduledTaskScheduleCalculator.evaluateMisfire(
                normal.copy(misfirePolicy = ScheduledTaskMisfirePolicy.SKIP),
                scheduled,
                scheduled + 180_000,
                shanghai,
                texts,
            ) is ScheduledTaskScheduleCalculator.MisfireDecision.Skip,
        )
        val quietTask = task(
            schedule,
            quiet = ScheduledTaskQuietHours(enabled = true, startHour = 21, startMinute = 0, endHour = 23, endMinute = 0),
        )
        assertTrue(
            ScheduledTaskScheduleCalculator.evaluateMisfire(quietTask, scheduled, scheduled + 60_000, shanghai, texts)
                is ScheduledTaskScheduleCalculator.MisfireDecision.Skip,
        )
        val once = task(
            ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = scheduled),
            quiet = ScheduledTaskQuietHours(enabled = true, startHour = 0, startMinute = 0, endHour = 23, endMinute = 59),
        )
        assertEquals(
            ScheduledTaskScheduleCalculator.MisfireDecision.RunNow,
            ScheduledTaskScheduleCalculator.evaluateMisfire(once, scheduled, scheduled, shanghai, texts),
        )
    }

    @Test
    fun validateReportsEachInvalidScheduleAndAcceptsValidOnes() {
        val now = ms(shanghai, 2026, 12, 18, 9, 0)
        val texts = PlainTexts
        val invalidTz = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, timezoneId = "Mars/Olympus")
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(invalidTz, now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now), now, shanghai, texts))
        assertNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now + 1000), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 24), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, minute = -1), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKLY, daysOfWeek = emptySet()), now, shanghai, texts))
        assertNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKLY, daysOfWeek = setOf(1)), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 4), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 10081), now, shanghai, texts))
        assertNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 5), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "bad"), now, shanghai, texts))
        assertNotNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 31 2 *"), now, shanghai, texts))
        assertNull(ScheduledTaskScheduleCalculator.validateSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 * * 1-5"), now, shanghai, texts))
    }

    @Test
    fun describeAndLabelsProduceStableDisplayTextAcrossKinds() {
        val texts = PlainTexts
        val daily = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 7, minute = 5)
        assertEquals("07:05", ScheduledTaskScheduleCalculator.describeSchedule(daily, texts = texts))
        assertEquals("09:00", ScheduledTaskScheduleCalculator.formatHourMinute(9, 0))
        assertEquals("09:05", ScheduledTaskScheduleCalculator.formatHourMinute(9, 5))
        assertEquals("07:05", ScheduledTaskScheduleCalculator.formatHourMinute(7, 5))
        assertEquals("1", ScheduledTaskScheduleCalculator.formatInterval(60, texts))
        assertEquals("5", ScheduledTaskScheduleCalculator.formatInterval(5, texts))
        assertEquals("1|30", ScheduledTaskScheduleCalculator.formatInterval(90, texts))
        assertEquals("1", ScheduledTaskScheduleCalculator.formatInterval(1440, texts))
        assertEquals("0 9 * * 1-5", ScheduledTaskScheduleCalculator.describeSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 * * 1-5"), texts = texts))
        // 默认文案使用 Cron 前缀加表达式
        assertTrue(ScheduledTaskScheduleCalculator.describeSchedule(ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.CRON, cronExpression = "0 9 * * 1-5")).contains("0 9 * * 1-5"))
        assertNotNull(ScheduledTaskScheduleCalculator.formatNextRunLabel(null, ms(shanghai, 2026, 12, 18, 9, 0), shanghai, texts))
        assertEquals("30|09:30", ScheduledTaskScheduleCalculator.formatNextRunLabel(ms(shanghai, 2026, 12, 18, 9, 30), ms(shanghai, 2026, 12, 18, 9, 0), shanghai, texts))
        assertEquals("07:00", ScheduledTaskScheduleCalculator.formatNextRunLabel(ms(shanghai, 2026, 12, 19, 7, 0), ms(shanghai, 2026, 12, 18, 9, 0), shanghai, texts))
    }

    @Test
    fun dateParsingAcceptsIsoLocalAndExplicitZoneText() {
        val zone = shanghai
        assertEquals(
            ms(shanghai, 2026, 12, 24, 8, 30),
            ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("2026-12-24 08:30", zone),
        )
        assertEquals(
            ms(shanghai, 2026, 12, 24, 8, 30),
            ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("2026-12-24T08:30", zone),
        )
        assertNotNull(ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("2026-12-24T08:30:00+08:00", zone))
        assertEquals(ms(shanghai, 2026, 12, 24, 8, 30), ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("2026-12-24T08:30:00+08:00", zone))
        assertNull(ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("not a date", zone))
        assertNull(ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("", zone))
    }

    @Test
    fun presetsAreCompleteAndValidAtAFixedInstant() {
        val now = ms(shanghai, 2026, 12, 18, 9, 0)
        val presets = ScheduledTaskPresets.all
        assertEquals(4, presets.size)
        assertEquals(4, presets.map { it.id }.toSet().size)
        presets.forEach { preset ->
            assertTrue(preset.id.isNotBlank())
            assertNotNull(ScheduledTaskPresets.find(preset.id))
            assertNull(ScheduledTaskScheduleCalculator.validateSchedule(preset.schedule, now, shanghai, PlainTexts), preset.id)
            assertNotNull(ScheduledTaskScheduleCalculator.computeNextRunAt(preset.schedule, now, defaultZone = shanghai), preset.id)
        }
        assertNull(ScheduledTaskPresets.find("missing"))
        assertNull(ScheduledTaskPresets.find(null))
    }

    @Test
    fun resolvedReasoningEffortTreatsBlankAndUnknownAsFollowDefault() {
        val base = ScheduledTask(id = "t", name = "n", prompt = "p")
        assertNull(base.resolvedReasoningEffort)
        assertNull(base.copy(reasoningEffort = "  ").resolvedReasoningEffort)
        assertNull(base.copy(reasoningEffort = "turbo").resolvedReasoningEffort)
        assertEquals(ReasoningEffort.HIGH, base.copy(reasoningEffort = "high").resolvedReasoningEffort)
        assertEquals(ReasoningEffort.OFF, base.copy(reasoningEffort = "off").resolvedReasoningEffort)
        assertEquals(ReasoningEffort.DEFAULT, base.copy(reasoningEffort = "default").resolvedReasoningEffort)
    }
}
