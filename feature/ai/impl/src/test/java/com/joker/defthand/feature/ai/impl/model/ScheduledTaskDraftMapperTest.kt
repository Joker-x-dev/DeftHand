package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 定时任务草稿映射测试。
 *
 * 覆盖任务回填、排期校验错误、字段裁剪与原任务状态保留，以及一次性触发时间按时区往返。
 */
class ScheduledTaskDraftMapperTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val now = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, shanghai).toInstant().toEpochMilli()

    private val texts = ScheduledTaskTexts.default()

    private val messages = ScheduledTaskDraftMessages(
        nameRequired = "name-required",
        promptRequired = "prompt-required",
        timeInvalid = "time-invalid",
        daysRequired = "days-required",
        onceTimeInvalid = "once-invalid",
        intervalInvalid = "interval-invalid",
        timeoutInvalid = "timeout-invalid",
        misfireWindowInvalid = "misfire-window-invalid",
        quietTimeInvalid = "quiet-time-invalid",
        reasoningInvalid = "reasoning-invalid",
    )

    private fun base() = ScheduledTask(
        id = "task-1",
        name = "旧名称",
        prompt = "旧指令",
        enabled = true,
        schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 9, minute = 0),
        deliveryMode = com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode.ON_CHANGE,
        sessionMode = ScheduledTaskSessionMode.DEDICATED,
        dedicatedConversationKey = "conv-1",
        memo = "cursor=7",
        createdAt = 12345L,
        nextRunAt = now + 3600_000,
        lastSummary = "last",
        consecutiveFailures = 2,
        capabilities = ScheduledTaskCapabilities(guiTools = true),
    )

    private fun validDraft() = ScheduledTaskDraft(
        name = "  新名称  ",
        prompt = "  新指令  ",
        triggerKind = ScheduledTaskTriggerKind.WEEKLY,
        hour = "07",
        minute = "30",
        daysOfWeek = setOf(1, 3, 5),
        timezoneId = "Asia/Shanghai",
        timeoutSeconds = "120",
        capabilities = ScheduledTaskCapabilities(browserTools = false),
    )

    @Test
    fun onceBackfillAndSaveUseTaskTimezoneInsteadOfDeviceTimezone() {
        // 东京 2026-12-24 08:30 对应的时刻
        val epoch = java.time.ZonedDateTime.of(2026, 12, 24, 8, 30, 0, 0, tokyo).toInstant().toEpochMilli()
        val task = base().copy(
            schedule = ScheduledTaskSchedule(
                kind = ScheduledTaskTriggerKind.ONCE,
                triggerAtEpochMs = epoch,
                timezoneId = "Asia/Tokyo",
            ),
        )
        val draft = ScheduledTaskDraftMapper.fromTask(task, shanghai)
        assertEquals("2026-12-24 08:30", draft.onceAt)
        val result = ScheduledTaskDraftMapper.toTask(draft, task, now, shanghai, texts, messages)
        assertTrue(result is ScheduledTaskDraftResult.Valid, result.toString())
        val saved = (result as ScheduledTaskDraftResult.Valid).task
        assertEquals(epoch, saved.schedule.triggerAtEpochMs)
        assertEquals("Asia/Tokyo", saved.schedule.timezoneId)
        // 同一文本按设备时区解析会得到不同时刻，任务时区解析保证往返一致
        assertEquals("2026-12-24 08:30", draft.onceAt)
        assertEquals(
            epoch,
            ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime("2026-12-24T08:30:00+09:00", shanghai),
        )
    }

    @Test
    fun onceParseFallsBackToDeviceZoneWhenTimezoneInvalidOrEmpty() {
        val draft = validDraft().copy(
            triggerKind = ScheduledTaskTriggerKind.ONCE,
            onceAt = "2026-12-24 08:30",
            timezoneId = "",
        )
        val result = ScheduledTaskDraftMapper.toTask(draft, base(), now, shanghai, texts, messages)
        assertTrue(result is ScheduledTaskDraftResult.Valid)
        val saved = (result as ScheduledTaskDraftResult.Valid).task
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 24, 8, 30, 0, 0, shanghai).toInstant().toEpochMilli(),
            saved.schedule.triggerAtEpochMs,
        )
        assertEquals("", saved.schedule.timezoneId)
        // 非法时区不会覆盖为设备时区通过校验，而是由排期校验返回错误
        val invalid = ScheduledTaskDraftMapper.toTask(draft.copy(timezoneId = "Mars/Base"), base(), now, shanghai, texts, messages)
        assertTrue(invalid is ScheduledTaskDraftResult.Invalid)
    }

    @Test
    fun validDraftMapsRecurringScheduleAndPreservesBaseState() {
        val base = base().copy(
            memo = "cursor=7",
            createdAt = 12345L,
            enabled = true,
            nextRunAt = now + 3600_000,
            lastSummary = "last",
            consecutiveFailures = 2,
        )
        // 编辑器以原任务回填草稿后修改名称、指令、排期与能力，其余表单选项保持原值
        val draft = ScheduledTaskDraftMapper.fromTask(base, shanghai).copy(
            name = "  新名称  ",
            prompt = "  新指令  ",
            triggerKind = ScheduledTaskTriggerKind.WEEKLY,
            hour = "07",
            minute = "30",
            daysOfWeek = setOf(1, 3, 5),
            timezoneId = "Asia/Shanghai",
            timeoutSeconds = "120",
            capabilities = ScheduledTaskCapabilities(browserTools = false),
        )
        val result = ScheduledTaskDraftMapper.toTask(draft, base, now, shanghai, texts, messages)
        assertTrue(result is ScheduledTaskDraftResult.Valid, result.toString())
        val task = (result as ScheduledTaskDraftResult.Valid).task
        assertEquals("task-1", task.id)
        assertEquals("新名称", task.name)
        assertEquals("新指令", task.prompt)
        assertEquals(ScheduledTaskTriggerKind.WEEKLY, task.schedule.kind)
        assertEquals(7, task.schedule.hour)
        assertEquals(30, task.schedule.minute)
        assertEquals(setOf(1, 3, 5), task.schedule.daysOfWeek)
        assertEquals("Asia/Shanghai", task.schedule.timezoneId)
        assertEquals(120, task.timeoutSeconds)
        assertEquals(ScheduledTaskCapabilities(browserTools = false), task.capabilities)
        // 未在编辑表单修改的配置与运行状态沿用原任务
        assertEquals(base.deliveryMode, task.deliveryMode)
        assertEquals(base.sessionMode, task.sessionMode)
        assertEquals("conv-1", base.dedicatedConversationKey)
        assertEquals("cursor=7", task.memo)
        assertEquals(12345L, task.createdAt)
        assertEquals(base.nextRunAt, task.nextRunAt)
        assertEquals(base.lastSummary, task.lastSummary)
        assertEquals(base.consecutiveFailures, task.consecutiveFailures)
        assertEquals(base.misfireWindowMinutes, task.misfireWindowMinutes)
        assertEquals("conv-1", task.dedicatedConversationKey)
    }

    @Test
    fun invalidDraftFieldsReturnSpecificMessages() {
        fun error(draft: ScheduledTaskDraft): String =
            (ScheduledTaskDraftMapper.toTask(draft, base(), now, shanghai, texts, messages) as ScheduledTaskDraftResult.Invalid).message
        assertEquals("name-required", error(validDraft().copy(name = "   ")))
        assertEquals("prompt-required", error(validDraft().copy(prompt = "")))
        assertEquals("timeout-invalid", error(validDraft().copy(timeoutSeconds = "29")))
        assertEquals("timeout-invalid", error(validDraft().copy(timeoutSeconds = "1801")))
        assertEquals("timeout-invalid", error(validDraft().copy(timeoutSeconds = "abc")))
        assertEquals("time-invalid", error(validDraft().copy(hour = "24")))
        assertEquals("time-invalid", error(validDraft().copy(minute = "60")))
        assertEquals("time-invalid", error(validDraft().copy(minute = "x")))
        assertEquals("days-required", error(validDraft().copy(daysOfWeek = emptySet())))
        assertEquals("once-invalid", error(validDraft().copy(triggerKind = ScheduledTaskTriggerKind.ONCE, onceAt = "bad")))
        assertEquals("interval-invalid", error(validDraft().copy(triggerKind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = "x")))
        // 排期范围错误来自排期计算器，返回可直接展示的文案
        val intervalError = ScheduledTaskDraftMapper.toTask(
            validDraft().copy(triggerKind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = "4"),
            base(), now, shanghai, texts, messages,
        )
        assertTrue(intervalError is ScheduledTaskDraftResult.Invalid)
        assertTrue(intervalError.message.isNotBlank())
        val quietError = error(validDraft().copy(quietEnabled = true, quietStart = "25:00"))
        assertEquals("quiet-time-invalid", quietError)
        val quietEndError = error(validDraft().copy(quietEnabled = true, quietEnd = "bad"))
        assertEquals("quiet-time-invalid", quietEndError)
        val misfireError = error(validDraft().copy(misfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW, misfireWindowMinutes = "4"))
        assertEquals("misfire-window-invalid", misfireError)
        val reasoningError = error(validDraft().copy(reasoningEffort = "turbo"))
        assertEquals("reasoning-invalid", reasoningError)
    }

    @Test
    fun quietHoursAndMisfirePolicyMapFromDraft() {
        val draft = validDraft().copy(
            quietEnabled = true,
            quietStart = "23:00",
            quietEnd = "07:30",
            misfirePolicy = ScheduledTaskMisfirePolicy.SKIP,
            misfireWindowMinutes = "abc",
        )
        // 跳过策略不使用补跑窗口，无需解析窗口文本
        val result = ScheduledTaskDraftMapper.toTask(draft, base(), now, shanghai, texts, messages)
        assertTrue(result is ScheduledTaskDraftResult.Valid, result.toString())
        val task = (result as ScheduledTaskDraftResult.Valid).task
        assertEquals(ScheduledTaskQuietHours(enabled = true, startHour = 23, startMinute = 0, endHour = 7, endMinute = 30), task.quietHours)
        assertEquals(ScheduledTaskMisfirePolicy.SKIP, task.misfirePolicy)
        val disabledQuiet = ScheduledTaskDraftMapper.toTask(
            draft.copy(quietEnabled = false, quietStart = "bad"),
            base(), now, shanghai, texts, messages,
        )
        assertTrue(disabledQuiet is ScheduledTaskDraftResult.Valid)
        assertEquals(ScheduledTaskQuietHours(), (disabledQuiet as ScheduledTaskDraftResult.Valid).task.quietHours)
    }

    @Test
    fun previewNextRunIgnoresNonTimingFieldsButRejectsInvalidSchedule() {
        val preview = ScheduledTaskDraftMapper.previewNextRun(
            ScheduledTaskDraft(
                triggerKind = ScheduledTaskTriggerKind.DAILY, hour = "10", minute = "15",
                timeoutSeconds = "", reasoningEffort = "invalid", misfireWindowMinutes = "",
            ),
            now, shanghai, texts, messages,
        )
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 18, 10, 15, 0, 0, shanghai).toInstant().toEpochMilli(),
            preview,
        )
        val invalid = ScheduledTaskDraftMapper.previewNextRun(
            ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.CRON, cronExpression = "bad"),
            now, shanghai, texts, messages,
        )
        assertNull(invalid)
        val missingOnce = ScheduledTaskDraftMapper.previewNextRun(
            ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.ONCE, onceAt = ""),
            now, shanghai, texts, messages,
        )
        assertNull(missingOnce)
        val precision = ScheduledTaskDraftMapper.previewNextRun(
            ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.ONCE, onceAt = "2026-12-24 08:30"),
            now, shanghai, texts, messages,
        )
        assertNotNull(precision)
        val invalidQuiet = ScheduledTaskDraft(
            triggerKind = ScheduledTaskTriggerKind.DAILY,
            hour = "10", minute = "15", quietEnabled = true, quietStart = "25:00",
        )
        assertNull(ScheduledTaskDraftMapper.previewNextRun(invalidQuiet, now, shanghai, texts, messages))
        assertEquals(
            preview,
            ScheduledTaskDraftMapper.previewNextRun(invalidQuiet.copy(quietEnabled = false), now, shanghai, texts, messages),
        )
    }

    @Test
    fun clockFormattingAndParsingHandleBoundaries() {
        assertEquals("00:00", ScheduledTaskDraftMapper.formatMinutes(0))
        assertEquals("23:59", ScheduledTaskDraftMapper.formatMinutes(23 * 60 + 59))
        assertEquals("07:05", ScheduledTaskDraftMapper.formatMinutes(7 * 60 + 5))
        assertEquals(0 to 0, ScheduledTaskDraftMapper.parseClock("00:00"))
        assertEquals(23 to 59, ScheduledTaskDraftMapper.parseClock(" 23:59 "))
        assertNull(ScheduledTaskDraftMapper.parseClock("24:00"))
        assertNull(ScheduledTaskDraftMapper.parseClock("12:60"))
        assertNull(ScheduledTaskDraftMapper.parseClock("12"))
        assertNull(ScheduledTaskDraftMapper.parseClock("ab:cd"))
    }

    @Test
    fun fromTaskRoundTripKeepsAllEditableFields() {
        val original = base().copy(
            name = "名称",
            prompt = "指令",
            schedule = ScheduledTaskSchedule(
                kind = ScheduledTaskTriggerKind.CRON,
                cronExpression = "0 9 * * 1-5",
                timezoneId = "Asia/Tokyo",
            ),
            quietHours = ScheduledTaskQuietHours(enabled = true, startHour = 22, startMinute = 15, endHour = 6, endMinute = 45),
            showRunningNotification = true,
            modelId = "provider-1",
            reasoningEffort = "high",
            timeoutSeconds = 600,
            misfirePolicy = ScheduledTaskMisfirePolicy.SKIP,
            misfireWindowMinutes = 60,
        )
        val draft = ScheduledTaskDraftMapper.fromTask(original, shanghai)
        val result = ScheduledTaskDraftMapper.toTask(draft, original, now, shanghai, texts, messages)
        assertTrue(result is ScheduledTaskDraftResult.Valid, result.toString())
        val restored = (result as ScheduledTaskDraftResult.Valid).task
        assertEquals(original.name, restored.name)
        assertEquals(original.prompt, restored.prompt)
        assertEquals(original.schedule, restored.schedule)
        assertEquals(original.quietHours, restored.quietHours)
        assertEquals(original.showRunningNotification, restored.showRunningNotification)
        assertEquals(original.modelId, restored.modelId)
        assertEquals(original.reasoningEffort, restored.reasoningEffort)
        assertEquals(original.timeoutSeconds, restored.timeoutSeconds)
        assertEquals(original.misfirePolicy, restored.misfirePolicy)
        assertEquals("22:15", draft.quietStart)
        assertEquals("06:45", draft.quietEnd)
        assertEquals("high", draft.reasoningEffort)
        assertEquals("provider-1", draft.modelId)
        assertFalse(draft.name.isBlank())
    }
}
