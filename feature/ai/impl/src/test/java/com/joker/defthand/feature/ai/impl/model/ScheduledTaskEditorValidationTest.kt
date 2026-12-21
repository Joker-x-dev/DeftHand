package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 定时任务编辑器字段校验测试。
 *
 * 覆盖全部可见字段的错误收集、隐藏字段跳过和首错定位下标。
 */
class ScheduledTaskEditorValidationTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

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

    @Test
    fun collectsAllVisibleFieldErrorsInDisplayOrder() {
        val errors = validate(
            ScheduledTaskDraft(
                name = "",
                prompt = "",
                triggerKind = ScheduledTaskTriggerKind.WEEKLY,
                hour = "99",
                minute = "00",
                daysOfWeek = emptySet(),
                timezoneId = "Mars/Base",
                timeoutSeconds = "0",
                misfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
                misfireWindowMinutes = "1",
                quietEnabled = true,
                quietStart = "25:00",
                quietEnd = "07:00",
                reasoningEffort = "bogus",
            ),
        )
        assertEquals(
            listOf(
                ScheduledTaskEditorField.Name,
                ScheduledTaskEditorField.Prompt,
                ScheduledTaskEditorField.Time,
                ScheduledTaskEditorField.Days,
                ScheduledTaskEditorField.Timezone,
                ScheduledTaskEditorField.Reasoning,
                ScheduledTaskEditorField.Timeout,
                ScheduledTaskEditorField.MisfireWindow,
                ScheduledTaskEditorField.QuietTimes,
            ),
            errors.keys.toList(),
        )
        assertEquals("name-required", errors[ScheduledTaskEditorField.Name])
        assertEquals("time-invalid", errors[ScheduledTaskEditorField.Time])
        assertEquals("days-required", errors[ScheduledTaskEditorField.Days])
        assertEquals("timeout-invalid", errors[ScheduledTaskEditorField.Timeout])
        assertEquals("misfire-window-invalid", errors[ScheduledTaskEditorField.MisfireWindow])
        assertEquals("quiet-time-invalid", errors[ScheduledTaskEditorField.QuietTimes])
        assertEquals("reasoning-invalid", errors[ScheduledTaskEditorField.Reasoning])
    }

    @Test
    fun validatesSelectedTriggerOnly() {
        val once = validate(ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.ONCE, onceAt = ""))
        assertTrue(once.containsKey(ScheduledTaskEditorField.OnceAt))
        assertFalse(once.containsKey(ScheduledTaskEditorField.Time))

        val interval = validate(ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = "0"))
        assertTrue(interval.containsKey(ScheduledTaskEditorField.Interval))

        val cron = validate(ScheduledTaskDraft(triggerKind = ScheduledTaskTriggerKind.CRON, cronExpression = "bad"))
        assertTrue(cron.containsKey(ScheduledTaskEditorField.Cron))

        val daily = validate(
            ScheduledTaskDraft(
                name = "每日摘要",
                prompt = "总结今天的日程",
                triggerKind = ScheduledTaskTriggerKind.DAILY,
                hour = "09",
                minute = "30",
            ),
        )
        assertTrue(daily.isEmpty())
    }

    @Test
    fun hiddenConditionalFieldsAreNotValidated() {
        val errors = validate(
            ScheduledTaskDraft(
                quietEnabled = false,
                quietStart = "25:00",
                quietEnd = "99:99",
                misfirePolicy = ScheduledTaskMisfirePolicy.SKIP,
                misfireWindowMinutes = "0",
            ),
        )
        assertFalse(errors.containsKey(ScheduledTaskEditorField.QuietTimes))
        assertFalse(errors.containsKey(ScheduledTaskEditorField.MisfireWindow))
    }

    /** 失效模型回显、切换默认与模型恢复。 */
    @Test
    fun keepsMissingModelDistinctFromDefault() {
        val options = listOf(ScheduledTaskModelOption("", "默认"))
        val missing = options.withCurrentModel("old", "不可用")
        assertEquals(listOf("", "old"), missing.map { it.id })
        assertEquals("不可用", missing.last().label)
        assertEquals(options, options.withCurrentModel("", "不可用"))
        assertEquals(missing, missing.withCurrentModel("old", "不可用"))
    }

    /** 条件行参与正文定位，隐藏时不占用下标。 */
    @Test
    fun errorIndexTracksConditionalItems() {
        for (weekly in listOf(false, true)) {
            val rows = AppFormItems<ScheduledTaskEditorField>().apply {
                row("heading") {}
                if (weekly) row("days", ScheduledTaskEditorField.Days) {}
                row("timezone", ScheduledTaskEditorField.Timezone) {}
            }
            assertEquals(if (weekly) 2 else 1, rows.indexOf(ScheduledTaskEditorField.Timezone))
            assertEquals(if (weekly) 1 else null, rows.indexOf(ScheduledTaskEditorField.Days))
        }
    }

    private fun validate(draft: ScheduledTaskDraft): Map<ScheduledTaskEditorField, String> =
        validateScheduledTaskDraft(
            draft = draft,
            messages = messages,
            texts = ScheduledTaskTexts.default(),
            nowMs = now,
            zone = zone,
        )
}
