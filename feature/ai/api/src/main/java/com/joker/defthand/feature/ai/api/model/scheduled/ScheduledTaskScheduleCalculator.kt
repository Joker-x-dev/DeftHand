package com.joker.defthand.feature.ai.api.model.scheduled

import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 定时任务排期、Cron 解析、安静时段与漏跑窗口的纯函数计算引擎。
 *
 * 所有计算显式接收 `nowMs` 与 `defaultZone`，保证在不同时区、夏令时切换与单元测试中确定性一致。
 * 文案通过 [ScheduledTaskTexts] 解析，未挂载应用上下文时回落为中文默认文案。
 */
object ScheduledTaskScheduleCalculator {
    /** 固定间隔下限分钟数。 */
    const val MIN_INTERVAL_MINUTES = 5
    /** 固定间隔上限分钟数（7 天）。 */
    const val MAX_INTERVAL_MINUTES = 7 * 24 * 60
    /** Cron 最大向前搜索天数。 */
    private const val CRON_MAX_SEARCH_DAYS = 366 * 4
    /** 系统唤醒抖动容忍上限：两分钟内的延迟按准点执行。 */
    private const val NORMAL_DELAY_TOLERANCE_MS = 2 * 60_000L
    /** 补跑窗口下限分钟数。 */
    const val MIN_MISFIRE_WINDOW_MINUTES = 5
    /** 补跑窗口上限分钟数（24 小时）。 */
    const val MAX_MISFIRE_WINDOW_MINUTES = 24 * 60

    /** 解析后的 Cron 字段集合与通配符标记。 */
    data class CronExpression(
        val minutes: Set<Int>,
        val hours: Set<Int>,
        val daysOfMonth: Set<Int>,
        val months: Set<Int>,
        val daysOfWeek: Set<Int>,
        val domWildcard: Boolean,
        val dowWildcard: Boolean,
    ) {
        /** 判断给定时区时刻是否匹配表达式（Vixie 语义：日与星期均非通配时取并集）。 */
        fun matches(time: ZonedDateTime): Boolean {
            if (time.minute !in minutes) return false
            if (time.hour !in hours) return false
            if (time.monthValue !in months) return false
            val domMatch = time.dayOfMonth in daysOfMonth
            // ISO DayOfWeek: 1=Mon..7=Sun 转换为 0=Sun, 1=Mon..6=Sat
            val cronDow = if (time.dayOfWeek == DayOfWeek.SUNDAY) 0 else time.dayOfWeek.value
            val dowMatch = cronDow in daysOfWeek
            return when {
                domWildcard && dowWildcard -> true
                domWildcard -> dowMatch
                dowWildcard -> domMatch
                else -> domMatch || dowMatch
            }
        }
    }

    /** 到期任务的漏跑决策。 */
    sealed interface MisfireDecision {
        /** 延迟在抖动容忍范围内，按准点执行。 */
        data object RunNow : MisfireDecision
        /** 处于补跑窗口内，标记为延迟补跑。 */
        data object RunCatchUp : MisfireDecision
        /** 跳过本次触发并记录原因。 */
        data class Skip(val reason: String) : MisfireDecision
    }

    /** 解析任务时区，无效或为空时回落为默认时区。 */
    fun resolveZone(schedule: ScheduledTaskSchedule, defaultZone: ZoneId = ZoneId.systemDefault()): ZoneId {
        val raw = schedule.timezoneId.trim()
        if (raw.isEmpty()) return defaultZone
        return runCatching { ZoneId.of(raw) }.getOrElse { defaultZone }
    }

    /** 计算晚于 [afterMs] 的下一次合法触发时间；无后续触发时返回 null。 */
    fun computeNextRunAt(
        schedule: ScheduledTaskSchedule,
        afterMs: Long,
        quietHours: ScheduledTaskQuietHours = ScheduledTaskQuietHours(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val zone = resolveZone(schedule, defaultZone)
        return when (schedule.kind) {
            ScheduledTaskTriggerKind.ONCE -> {
                val target = schedule.triggerAtEpochMs ?: return null
                target.takeIf { it > afterMs }
            }
            ScheduledTaskTriggerKind.DAILY -> {
                val hour = schedule.hour.coerceIn(0, 23)
                val minute = schedule.minute.coerceIn(0, 59)
                findNextCalendarOccurrence(afterMs, zone, quietHours) { date ->
                    // 以本地日期和时刻直接构造：夏令时回拨的重复时刻取首次出现，跳过的时刻顺延
                    ZonedDateTime.of(date.toLocalDate(), java.time.LocalTime.of(hour, minute), zone)
                }
            }
            ScheduledTaskTriggerKind.WEEKDAYS -> {
                val hour = schedule.hour.coerceIn(0, 23)
                val minute = schedule.minute.coerceIn(0, 59)
                findNextWeeklyOccurrence(afterMs, zone, hour, minute, WEEKDAYS, quietHours)
            }
            ScheduledTaskTriggerKind.WEEKLY -> {
                val hour = schedule.hour.coerceIn(0, 23)
                val minute = schedule.minute.coerceIn(0, 59)
                val days = schedule.daysOfWeek.filter { it in 1..7 }.toSet().ifEmpty { setOf(1) }
                findNextWeeklyOccurrence(afterMs, zone, hour, minute, days, quietHours)
            }
            ScheduledTaskTriggerKind.INTERVAL -> {
                val intervalMinutes = schedule.intervalMinutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
                val stepMs = intervalMinutes * 60_000L
                var candidate = afterMs + stepMs
                // 命中安静时段时按步长顺延，避免空转等待
                if (quietHours.enabled) {
                    var guard = 0
                    while (guard < 288 && isInQuietHours(candidate, quietHours, zone)) {
                        candidate += stepMs
                        guard++
                    }
                    if (isInQuietHours(candidate, quietHours, zone)) return null
                }
                candidate
            }
            ScheduledTaskTriggerKind.CRON -> {
                val parsed = parseCron(schedule.cronExpression) ?: return null
                findNextCronOccurrence(parsed, afterMs, zone, quietHours)
            }
        }
    }

    /** 校验排期配置是否有效，返回面向用户的错误提示，合法时返回 null。 */
    fun validateSchedule(
        schedule: ScheduledTaskSchedule,
        nowMs: Long,
        defaultZone: ZoneId = ZoneId.systemDefault(),
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): String? {
        if (schedule.timezoneId.isNotBlank() && runCatching { ZoneId.of(schedule.timezoneId.trim()) }.isFailure) {
            return texts.get(AiApiRes.string.ai_scheduled_error_invalid_timezone, schedule.timezoneId)
        }
        return when (schedule.kind) {
            ScheduledTaskTriggerKind.ONCE -> {
                val target = schedule.triggerAtEpochMs
                when {
                    target == null -> texts.get(AiApiRes.string.ai_scheduled_error_once_time_required)
                    target <= nowMs -> texts.get(AiApiRes.string.ai_scheduled_error_once_time_in_past)
                    else -> null
                }
            }
            ScheduledTaskTriggerKind.DAILY,
            ScheduledTaskTriggerKind.WEEKDAYS -> {
                if (schedule.hour !in 0..23 || schedule.minute !in 0..59) {
                    texts.get(AiApiRes.string.ai_scheduled_error_time_out_of_range)
                } else null
            }
            ScheduledTaskTriggerKind.WEEKLY -> {
                when {
                    schedule.hour !in 0..23 || schedule.minute !in 0..59 ->
                        texts.get(AiApiRes.string.ai_scheduled_error_time_out_of_range)
                    schedule.daysOfWeek.none { it in 1..7 } ->
                        texts.get(AiApiRes.string.ai_scheduled_error_weekly_days_required)
                    else -> null
                }
            }
            ScheduledTaskTriggerKind.INTERVAL -> {
                if (schedule.intervalMinutes !in MIN_INTERVAL_MINUTES..MAX_INTERVAL_MINUTES) {
                    texts.get(AiApiRes.string.ai_scheduled_error_interval_out_of_range, MIN_INTERVAL_MINUTES)
                } else null
            }
            ScheduledTaskTriggerKind.CRON -> {
                val parsed = parseCron(schedule.cronExpression)
                when {
                    parsed == null -> texts.get(AiApiRes.string.ai_scheduled_error_cron_invalid)
                    findNextCronOccurrence(parsed, nowMs, resolveZone(schedule, defaultZone)) == null ->
                        texts.get(AiApiRes.string.ai_scheduled_error_cron_no_future_run)
                    else -> null
                }
            }
        }
    }

    /** 判断到期任务是准点运行、窗口内补跑还是跳过。 */
    fun evaluateMisfire(
        task: ScheduledTask,
        scheduledForAt: Long,
        nowMs: Long,
        defaultZone: ZoneId = ZoneId.systemDefault(),
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): MisfireDecision {
        val zone = resolveZone(task.schedule, defaultZone)
        if (task.schedule.kind != ScheduledTaskTriggerKind.ONCE &&
            isInQuietHours(nowMs, task.quietHours, zone)
        ) {
            return MisfireDecision.Skip(texts.get(AiApiRes.string.ai_scheduled_skip_quiet_hours))
        }
        val delayMs = (nowMs - scheduledForAt).coerceAtLeast(0L)
        if (delayMs <= NORMAL_DELAY_TOLERANCE_MS) return MisfireDecision.RunNow
        return when (task.misfirePolicy) {
            ScheduledTaskMisfirePolicy.SKIP -> MisfireDecision.Skip(
                texts.get(AiApiRes.string.ai_scheduled_skip_misfire_policy),
            )
            ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW -> {
                val windowMs = task.misfireWindowMinutes
                    .coerceIn(MIN_MISFIRE_WINDOW_MINUTES, MAX_MISFIRE_WINDOW_MINUTES) * 60_000L
                if (delayMs <= windowMs) {
                    MisfireDecision.RunCatchUp
                } else {
                    MisfireDecision.Skip(texts.get(AiApiRes.string.ai_scheduled_skip_misfire_window_expired))
                }
            }
        }
    }

    /** 判断给定时刻是否落在安静时段内；起止分钟相同视为未启用。 */
    fun isInQuietHours(
        epochMs: Long,
        quietHours: ScheduledTaskQuietHours,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (!quietHours.enabled) return false
        val start = quietHours.startHour.coerceIn(0, 23) * 60 + quietHours.startMinute.coerceIn(0, 59)
        val end = quietHours.endHour.coerceIn(0, 23) * 60 + quietHours.endMinute.coerceIn(0, 59)
        if (start == end) return false
        val local = Instant.ofEpochMilli(epochMs).atZone(zone)
        val current = local.hour * 60 + local.minute
        return if (start < end) {
            current in start until end
        } else {
            // 跨午夜窗口（如 23:00 至 07:30）由两段区间构成
            current >= start || current < end
        }
    }

    /** 解析标准 5 字段 Cron 表达式：minute hour day-of-month month day-of-week。 */
    fun parseCron(expression: String): CronExpression? {
        val fields = expression.trim().split(Regex("\\s+"))
        if (fields.size != 5) return null
        val minutes = parseField(fields[0], 0, 59) ?: return null
        val hours = parseField(fields[1], 0, 23) ?: return null
        val dom = parseField(fields[2], 1, 31) ?: return null
        val months = parseField(fields[3], 1, 12) ?: return null
        val dowRaw = parseField(fields[4], 0, 7) ?: return null
        // 7 与 0 同义，统一映射为周日
        val dow = dowRaw.mapTo(linkedSetOf()) { if (it == 7) 0 else it }
        return CronExpression(
            minutes = minutes,
            hours = hours,
            daysOfMonth = dom,
            months = months,
            daysOfWeek = dow,
            domWildcard = fields[2] == "*",
            dowWildcard = fields[4] == "*",
        )
    }

    /** 生成简洁的排期摘要，供卡片、确认话术和通知展示。 */
    fun describeSchedule(
        schedule: ScheduledTaskSchedule,
        defaultZone: ZoneId = ZoneId.systemDefault(),
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): String {
        val timeText = formatHourMinute(schedule.hour, schedule.minute)
        return when (schedule.kind) {
            ScheduledTaskTriggerKind.ONCE -> {
                val target = schedule.triggerAtEpochMs
                if (target == null) {
                    texts.get(AiApiRes.string.ai_scheduled_schedule_once_unset)
                } else {
                    val zdt = Instant.ofEpochMilli(target).atZone(resolveZone(schedule, defaultZone))
                    formatMonthDayTime(zdt, texts)
                }
            }
            ScheduledTaskTriggerKind.DAILY -> texts.get(AiApiRes.string.ai_scheduled_schedule_daily, timeText)
            ScheduledTaskTriggerKind.WEEKDAYS -> texts.get(AiApiRes.string.ai_scheduled_schedule_weekdays, timeText)
            ScheduledTaskTriggerKind.WEEKLY -> {
                val days = schedule.daysOfWeek.filter { it in 1..7 }.sorted()
                when {
                    days.size == 7 -> texts.get(AiApiRes.string.ai_scheduled_schedule_daily, timeText)
                    days == listOf(1, 2, 3, 4, 5) ->
                        texts.get(AiApiRes.string.ai_scheduled_schedule_weekdays, timeText)
                    days == listOf(6, 7) -> texts.get(AiApiRes.string.ai_scheduled_schedule_weekends, timeText)
                    days.isEmpty() -> texts.get(AiApiRes.string.ai_scheduled_schedule_weekly_generic, timeText)
                    else -> {
                        val separator = texts.get(AiApiRes.string.ai_scheduled_day_list_separator)
                        val dayList = days.joinToString(separator) { shortDayName(it, texts) }
                        texts.get(AiApiRes.string.ai_scheduled_schedule_weekly_days, dayList, timeText)
                    }
                }
            }
            ScheduledTaskTriggerKind.INTERVAL -> formatInterval(schedule.intervalMinutes, texts)
            ScheduledTaskTriggerKind.CRON -> {
                val expr = schedule.cronExpression.trim().ifBlank {
                    texts.get(AiApiRes.string.ai_scheduled_cron_unset)
                }
                texts.get(AiApiRes.string.ai_scheduled_schedule_cron, expr)
            }
        }
    }

    /** 将下一次执行时间格式化为相对与绝对组合文本，如「今天 22:00」「明天 08:00」。 */
    fun formatNextRunLabel(
        nextRunAt: Long?,
        nowMs: Long,
        defaultZone: ZoneId = ZoneId.systemDefault(),
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): String {
        if (nextRunAt == null) return texts.get(AiApiRes.string.ai_scheduled_next_run_unscheduled)
        val diffMs = nextRunAt - nowMs
        if (diffMs <= 60_000L) return texts.get(AiApiRes.string.ai_scheduled_next_run_soon)
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(defaultZone)
        val targetZdt = Instant.ofEpochMilli(nextRunAt).atZone(defaultZone)
        val hhmm = targetZdt.format(HH_MM_FORMATTER)
        val dayDiff = ChronoUnit.DAYS.between(nowZdt.toLocalDate(), targetZdt.toLocalDate())
        return when (dayDiff) {
            0L -> {
                val minutes = diffMs / 60_000L
                if (minutes < 60L) {
                    texts.quantity(AiApiRes.plurals.ai_scheduled_next_run_in_minutes, minutes.toInt(), minutes, hhmm)
                } else {
                    texts.get(AiApiRes.string.ai_scheduled_next_run_today, hhmm)
                }
            }
            1L -> texts.get(AiApiRes.string.ai_scheduled_next_run_tomorrow, hhmm)
            2L -> texts.get(AiApiRes.string.ai_scheduled_next_run_day_after_tomorrow, hhmm)
            else -> formatMonthDayTime(targetZdt, texts)
        }
    }

    /** 将小时与分钟格式化为 HH:mm。 */
    fun formatHourMinute(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    /** 将间隔分钟数格式化为可读文本。 */
    fun formatInterval(minutes: Int, texts: ScheduledTaskTexts = ScheduledTaskTexts.default()): String {
        val clamped = minutes.coerceAtLeast(1)
        return when {
            clamped % (24 * 60) == 0 -> {
                val days = clamped / (24 * 60)
                texts.quantity(AiApiRes.plurals.ai_scheduled_interval_days, days, days)
            }
            clamped % 60 == 0 -> {
                val hours = clamped / 60
                texts.quantity(AiApiRes.plurals.ai_scheduled_interval_hours, hours, hours)
            }
            clamped > 60 -> {
                texts.get(AiApiRes.string.ai_scheduled_interval_hours_minutes, clamped / 60, clamped % 60)
            }
            else -> texts.quantity(AiApiRes.plurals.ai_scheduled_interval_minutes, clamped, clamped)
        }
    }

    private fun shortDayName(isoDay: Int, texts: ScheduledTaskTexts): String = when (isoDay) {
        1 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_mon)
        2 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_tue)
        3 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_wed)
        4 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_thu)
        5 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_fri)
        6 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_sat)
        7 -> texts.get(AiApiRes.string.ai_scheduled_weekday_short_sun)
        else -> ""
    }

    private fun formatMonthDayTime(zdt: ZonedDateTime, texts: ScheduledTaskTexts): String =
        texts.get(
            AiApiRes.string.ai_scheduled_date_time_short,
            zdt.monthValue,
            zdt.dayOfMonth,
            zdt.format(HH_MM_FORMATTER),
        )

    private fun findNextCalendarOccurrence(
        afterMs: Long,
        zone: ZoneId,
        quietHours: ScheduledTaskQuietHours,
        projector: (ZonedDateTime) -> ZonedDateTime,
    ): Long? {
        val base = Instant.ofEpochMilli(afterMs).atZone(zone)
        for (offsetDays in 0..366) {
            val candidate = projector(base.plusDays(offsetDays.toLong()))
            val epochMs = candidate.toInstant().toEpochMilli()
            if (epochMs > afterMs && !isInQuietHours(epochMs, quietHours, zone)) {
                return epochMs
            }
        }
        return null
    }

    private fun findNextWeeklyOccurrence(
        afterMs: Long,
        zone: ZoneId,
        hour: Int,
        minute: Int,
        daysOfWeek: Set<Int>,
        quietHours: ScheduledTaskQuietHours,
    ): Long? {
        val base = Instant.ofEpochMilli(afterMs).atZone(zone)
        for (offsetDays in 0..366) {
            val day = base.plusDays(offsetDays.toLong())
            if (day.dayOfWeek.value !in daysOfWeek) continue
            // 以本地日期与时刻直接构造：夏令时回拨的重复时刻取首次出现，跳过的时刻顺延
            val candidate = ZonedDateTime.of(day.toLocalDate(), java.time.LocalTime.of(hour, minute), zone)
            val epochMs = candidate.toInstant().toEpochMilli()
            if (epochMs > afterMs && !isInQuietHours(epochMs, quietHours, zone)) {
                return epochMs
            }
        }
        return null
    }

    private fun findNextCronOccurrence(
        cron: CronExpression,
        afterMs: Long,
        zone: ZoneId,
        quietHours: ScheduledTaskQuietHours = ScheduledTaskQuietHours(),
    ): Long? {
        var cursor = Instant.ofEpochMilli(afterMs)
            .atZone(zone)
            .truncatedTo(ChronoUnit.MINUTES)
            .plusMinutes(1)
        val limit = cursor.plusDays(CRON_MAX_SEARCH_DAYS.toLong())
        while (cursor.isBefore(limit)) {
            if (cursor.monthValue !in cron.months) {
                cursor = cursor.withDayOfMonth(1).withHour(0).withMinute(0).plusMonths(1)
                continue
            }
            val domMatch = cursor.dayOfMonth in cron.daysOfMonth
            val cronDow = if (cursor.dayOfWeek == DayOfWeek.SUNDAY) 0 else cursor.dayOfWeek.value
            val dowMatch = cronDow in cron.daysOfWeek
            val dayMatches = when {
                cron.domWildcard && cron.dowWildcard -> true
                cron.domWildcard -> dowMatch
                cron.dowWildcard -> domMatch
                else -> domMatch || dowMatch
            }
            if (!dayMatches) {
                cursor = cursor.withHour(0).withMinute(0).plusDays(1)
                continue
            }
            if (cursor.hour !in cron.hours) {
                cursor = cursor.withMinute(0).plusHours(1)
                continue
            }
            if (cursor.minute !in cron.minutes) {
                cursor = cursor.plusMinutes(1)
                continue
            }
            val epochMs = cursor.toInstant().toEpochMilli()
            if (epochMs > afterMs && !isInQuietHours(epochMs, quietHours, zone)) {
                return epochMs
            }
            cursor = cursor.plusMinutes(1)
        }
        return null
    }

    private fun parseField(raw: String, min: Int, max: Int): Set<Int>? {
        if (raw.isBlank()) return null
        val result = linkedSetOf<Int>()
        for (part in raw.split(',')) {
            if (part.isBlank()) return null
            val stepPieces = part.split('/')
            if (stepPieces.size > 2) return null
            val step = if (stepPieces.size == 2) {
                stepPieces[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            } else 1
            val rangePart = stepPieces[0]
            val (start, end) = when {
                rangePart == "*" -> min to max
                '-' in rangePart -> {
                    val bounds = rangePart.split('-')
                    if (bounds.size != 2) return null
                    val s = bounds[0].toIntOrNull() ?: return null
                    val e = bounds[1].toIntOrNull() ?: return null
                    if (s !in min..max || e !in min..max || s > e) return null
                    s to e
                }
                else -> {
                    val single = rangePart.toIntOrNull() ?: return null
                    if (single !in min..max) return null
                    if (stepPieces.size == 2) single to max else single to single
                }
            }
            var value = start
            while (value <= end) {
                result.add(value)
                value += step
            }
        }
        return result.takeIf { it.isNotEmpty() }
    }

    private val HH_MM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    /** 将 ISO-8601 或本地 `yyyy-MM-dd HH:mm` 解析为 epochMs，供模型工具使用。 */
    fun parseIsoOrLocalDateTime(raw: String, defaultZone: ZoneId = ZoneId.systemDefault()): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()?.let { return it }
        runCatching { ZonedDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
        val normalized = text.replace(' ', 'T')
        runCatching {
            LocalDateTime.parse(normalized).atZone(defaultZone).toInstant().toEpochMilli()
        }.getOrNull()?.let { return it }
        return null
    }

    /** 工作日集合：周一至周五。 */
    private val WEEKDAYS = setOf(1, 2, 3, 4, 5)
}
