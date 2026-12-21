package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.ZoneId

/**
 * 定时任务编辑器字段标识，顺序与正文展示顺序一致。
 */
internal enum class ScheduledTaskEditorField {
    /** 任务名称。 */
    Name,
    /** 任务指令。 */
    Prompt,
    /** 触发类型。 */
    Trigger,
    /** 一次性触发时间。 */
    OnceAt,
    /** 每日、工作日或每周的时分。 */
    Time,
    /** 每周重复星期。 */
    Days,
    /** 固定间隔分钟数。 */
    Interval,
    /** Cron 表达式。 */
    Cron,
    /** 任务时区。 */
    Timezone,
    /** 思考强度覆盖。 */
    Reasoning,
    /** 超时秒数。 */
    Timeout,
    /** 补跑窗口分钟数。 */
    MisfireWindow,
    /** 安静时段起止时间。 */
    QuietTimes,
}

/**
 * 校验定时任务草稿并按页面顺序返回全部字段错误。
 *
 * 校验只做内存计算，隐藏字段不参与；同一条件同时驱动字段显隐与错误收集。
 * @param draft 当前编辑草稿
 * @param messages 字段校验文案
 * @param texts 排期校验文案解析入口
 * @param nowMs 当前时刻
 * @param zone 设备时区
 * @return 按展示顺序排列的字段错误映射
 */
internal fun validateScheduledTaskDraft(
    draft: ScheduledTaskDraft,
    messages: ScheduledTaskDraftMessages,
    texts: ScheduledTaskTexts,
    nowMs: Long,
    zone: ZoneId,
): Map<ScheduledTaskEditorField, String> = parseScheduledTaskDraft(
    draft, messages, texts, nowMs, zone,
).errors

/**
 * 排期与静默区间共用同一时区和校验入口。
 * @property schedule 触发规则
 * @property quiet 静默区间
 */
internal data class ParsedTiming(val schedule: ScheduledTaskSchedule, val quiet: ScheduledTaskQuietHours)

/**
 * 解析影响触发时刻的字段。
 * @param draft 编辑草稿
 * @param messages 错误文案
 * @param texts 排期文案
 * @param nowMs 当前时间戳
 * @param zone 默认时区
 * @param errors 接收排期错误
 * @return 有效排期，校验失败时为空
 */
internal fun parseScheduledTiming(
    draft: ScheduledTaskDraft,
    messages: ScheduledTaskDraftMessages,
    texts: ScheduledTaskTexts,
    nowMs: Long,
    zone: ZoneId,
    errors: MutableMap<ScheduledTaskEditorField, String> = linkedMapOf(),
): ParsedTiming? {
    val timezone = draft.timezoneId.trim()
    val timezoneValid = timezone.isEmpty() || runCatching { ZoneId.of(timezone) }.isSuccess
    if (!timezoneValid) {
        errors[ScheduledTaskEditorField.Timezone] = texts.get(
            AiApiRes.string.ai_scheduled_error_invalid_timezone,
            timezone,
        )
    }
    val scheduleTimezone = if (timezoneValid) timezone else ""
    var parsed: ScheduledTaskSchedule? = null
    when (draft.triggerKind) {
        ScheduledTaskTriggerKind.ONCE -> {
            val scheduleZone = if (scheduleTimezone.isEmpty()) zone else ZoneId.of(scheduleTimezone)
            val epoch = ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime(draft.onceAt.trim(), scheduleZone)
            if (epoch == null) {
                errors[ScheduledTaskEditorField.OnceAt] = messages.onceTimeInvalid
            } else {
                parsed = ScheduledTaskSchedule(
                    kind = ScheduledTaskTriggerKind.ONCE,
                    triggerAtEpochMs = epoch,
                    timezoneId = scheduleTimezone,
                )
            }
        }
        ScheduledTaskTriggerKind.DAILY,
        ScheduledTaskTriggerKind.WEEKDAYS,
        ScheduledTaskTriggerKind.WEEKLY -> {
            val hour = draft.hour.trim().toIntOrNull()
            val minute = draft.minute.trim().toIntOrNull()
            val timeValid = hour != null && minute != null && hour in 0..23 && minute in 0..59
            if (!timeValid) errors[ScheduledTaskEditorField.Time] = messages.timeInvalid
            val weekly = draft.triggerKind == ScheduledTaskTriggerKind.WEEKLY
            if (weekly && draft.daysOfWeek.isEmpty()) errors[ScheduledTaskEditorField.Days] = messages.daysRequired
            if (timeValid && (!weekly || draft.daysOfWeek.isNotEmpty())) {
                parsed = ScheduledTaskSchedule(
                    kind = draft.triggerKind,
                    hour = hour,
                    minute = minute,
                    daysOfWeek = draft.daysOfWeek,
                    timezoneId = scheduleTimezone,
                )
            }
        }
        ScheduledTaskTriggerKind.INTERVAL -> {
            val interval = draft.intervalMinutes.trim().toIntOrNull()
            if (interval == null) {
                errors[ScheduledTaskEditorField.Interval] = messages.intervalInvalid
            } else {
                parsed = ScheduledTaskSchedule(
                    kind = ScheduledTaskTriggerKind.INTERVAL,
                    intervalMinutes = interval,
                    timezoneId = scheduleTimezone,
                )
            }
        }
        ScheduledTaskTriggerKind.CRON -> {
            parsed = ScheduledTaskSchedule(
                kind = ScheduledTaskTriggerKind.CRON,
                cronExpression = draft.cronExpression.trim(),
                timezoneId = scheduleTimezone,
            )
        }
    }
    parsed?.let { schedule ->
        ScheduledTaskScheduleCalculator.validateSchedule(schedule, nowMs, zone, texts)?.let { error ->
            val field = when (schedule.kind) {
                ScheduledTaskTriggerKind.ONCE -> ScheduledTaskEditorField.OnceAt
                ScheduledTaskTriggerKind.INTERVAL -> ScheduledTaskEditorField.Interval
                ScheduledTaskTriggerKind.CRON -> ScheduledTaskEditorField.Cron
                else -> ScheduledTaskEditorField.Trigger
            }
            errors[field] = error
        }
    }
    val quiet = if (draft.quietEnabled) {
        val start = ScheduledTaskDraftMapper.parseClock(draft.quietStart)
        val end = ScheduledTaskDraftMapper.parseClock(draft.quietEnd)
        if (start == null || end == null) {
            errors[ScheduledTaskEditorField.QuietTimes] = messages.quietTimeInvalid
            return null
        }
        ScheduledTaskQuietHours(
            enabled = true,
            startHour = start.first,
            startMinute = start.second,
            endHour = end.first,
            endMinute = end.second,
        )
    } else {
        ScheduledTaskQuietHours()
    }
    if (errors.isNotEmpty()) return null
    return ParsedTiming(requireNotNull(parsed), quiet)
}

/**
 * 编辑器校验与持久化共享的解析结果。
 * @property timing 有效排期
 * @property timeout 超时秒数
 * @property window 补偿分钟数，跳过补偿时为空
 * @property reasoning 思考强度
 * @property errors 按展示顺序排列的错误
 */
internal data class ParsedScheduledDraft(
    val timing: ParsedTiming?,
    val timeout: Int?,
    val window: Int?,
    val reasoning: ReasoningEffort?,
    val errors: Map<ScheduledTaskEditorField, String>,
)

/**
 * 解析全部可见字段，隐藏字段保留原任务值。
 * @param draft 编辑草稿
 * @param messages 错误文案
 * @param texts 排期文案
 * @param nowMs 当前时间戳
 * @param zone 默认时区
 * @return 类型化字段及全部错误
 */
internal fun parseScheduledTaskDraft(
    draft: ScheduledTaskDraft,
    messages: ScheduledTaskDraftMessages,
    texts: ScheduledTaskTexts,
    nowMs: Long,
    zone: ZoneId,
): ParsedScheduledDraft {
    val errors = linkedMapOf<ScheduledTaskEditorField, String>()
    val timing = parseScheduledTiming(draft, messages, texts, nowMs, zone, errors)
    if (draft.name.trim().isEmpty()) errors[ScheduledTaskEditorField.Name] = messages.nameRequired
    if (draft.prompt.trim().isEmpty()) errors[ScheduledTaskEditorField.Prompt] = messages.promptRequired
    val timeout = draft.timeoutSeconds.trim().toIntOrNull()
        ?.takeIf { it in ScheduledTask.MIN_TIMEOUT_SECONDS..ScheduledTask.MAX_TIMEOUT_SECONDS }
    if (timeout == null) errors[ScheduledTaskEditorField.Timeout] = messages.timeoutInvalid

    val window = if (draft.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) {
        draft.misfireWindowMinutes.trim().toIntOrNull()?.takeIf { it in 5..1440 }.also {
            if (it == null) errors[ScheduledTaskEditorField.MisfireWindow] = messages.misfireWindowInvalid
        }
    } else null
    val reasoning = draft.reasoningEffort.trim().takeIf { it.isNotEmpty() }?.let { raw ->
        ReasoningEffort.fromWireValue(raw).also {
            if (it == null) errors[ScheduledTaskEditorField.Reasoning] = messages.reasoningInvalid
        }
    }
    val ordered = errors.entries.sortedBy { it.key.ordinal }.associateTo(linkedMapOf()) { it.key to it.value }
    return ParsedScheduledDraft(timing, timeout, window, reasoning, ordered)
}
