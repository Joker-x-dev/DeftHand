package com.joker.defthand.feature.ai.impl.model

import android.content.Context
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskPreset
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 定时任务编辑草稿。
 *
 * 表单字段以可编辑文本保存，保存前统一解析并校验为领域任务；固定选项使用枚举或受控值。
 */
data class ScheduledTaskDraft(
    val name: String = "",
    val prompt: String = "",
    val triggerKind: ScheduledTaskTriggerKind = ScheduledTaskTriggerKind.DAILY,
    val onceAt: String = "",
    val hour: String = "09",
    val minute: String = "00",
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5),
    val intervalMinutes: String = "60",
    val cronExpression: String = "",
    val timezoneId: String = "",
    val deliveryMode: ScheduledTaskDeliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
    val sessionMode: ScheduledTaskSessionMode = ScheduledTaskSessionMode.ISOLATED,
    val showRunningNotification: Boolean = false,
    val modelId: String = "",
    val reasoningEffort: String = "",
    val timeoutSeconds: String = ScheduledTask.DEFAULT_TIMEOUT_SECONDS.toString(),
    val misfirePolicy: ScheduledTaskMisfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
    val misfireWindowMinutes: String = ScheduledTask.DEFAULT_MISFIRE_WINDOW_MINUTES.toString(),
    val quietEnabled: Boolean = false,
    val quietStart: String = "23:00",
    val quietEnd: String = "07:30",
    val capabilities: ScheduledTaskCapabilities = ScheduledTaskCapabilities(),
)

/** 草稿构建结果。 */
sealed interface ScheduledTaskDraftResult {
    /** 校验通过并可保存的任务。 */
    data class Valid(val task: ScheduledTask) : ScheduledTaskDraftResult

    /** 校验失败原因，直接展示给用户。 */
    data class Invalid(val message: String) : ScheduledTaskDraftResult
}

/**
 * 草稿与领域任务之间的转换。
 *
 * 文本输入解析失败时返回可展示的错误信息；通过校验后沿用原任务标识、记事本、统计与归档会话键，
 * 只覆盖用户可编辑的配置字段。
 */
object ScheduledTaskDraftMapper {

    /**
     * 从已有任务回填草稿。
     *
     * @param task 已保存的任务
     * @param zone 设备时区，任务未指定时区时作为回填时区
     * @return 与任务配置一致的编辑草稿
     */
    fun fromTask(task: ScheduledTask, zone: ZoneId = ZoneId.systemDefault()): ScheduledTaskDraft {
        val schedule = task.schedule
        // 一次性触发时间按任务自身时区回填与解析，避免跨时区编辑时改变实际触发时刻
        val scheduleZone = ScheduledTaskScheduleCalculator.resolveZone(schedule, zone)
        val onceAt = schedule.triggerAtEpochMs?.let { epoch ->
            java.time.Instant.ofEpochMilli(epoch).atZone(scheduleZone).format(ONCE_FORMAT)
        }.orEmpty()
        val quiet = task.quietHours
        return ScheduledTaskDraft(
            name = task.name,
            prompt = task.prompt,
            triggerKind = schedule.kind,
            onceAt = onceAt,
            hour = schedule.hour.coerceIn(0, 23).toString().padStart(2, '0'),
            minute = schedule.minute.coerceIn(0, 59).toString().padStart(2, '0'),
            daysOfWeek = schedule.daysOfWeek,
            intervalMinutes = schedule.intervalMinutes.toString(),
            cronExpression = schedule.cronExpression,
            timezoneId = schedule.timezoneId,
            deliveryMode = task.deliveryMode,
            sessionMode = task.sessionMode,
            showRunningNotification = task.showRunningNotification,
            modelId = task.modelId.orEmpty(),
            reasoningEffort = task.reasoningEffort.orEmpty(),
            timeoutSeconds = task.timeoutSeconds.toString(),
            misfirePolicy = task.misfirePolicy,
            misfireWindowMinutes = task.misfireWindowMinutes.toString(),
            quietEnabled = quiet.enabled,
            quietStart = formatMinutes(quiet.startHour * 60 + quiet.startMinute),
            quietEnd = formatMinutes(quiet.endHour * 60 + quiet.endMinute),
            capabilities = task.capabilities,
        )
    }

    /**
     * 按预设模板生成新建草稿，模板固定排期、交付、会话与能力范围。
     *
     * @param preset 内置模板
     * @param context 读取模板名称与指令的资源上下文
     * @return 已预填模板配置的新建草稿
     */
    fun fromPreset(preset: ScheduledTaskPreset, context: Context): ScheduledTaskDraft {
        val schedule = preset.schedule
        val quiet = ScheduledTaskQuietHours()
        return ScheduledTaskDraft(
            name = context.getString(preset.defaultNameRes),
            prompt = context.getString(preset.promptRes),
            triggerKind = schedule.kind,
            hour = schedule.hour.toString().padStart(2, '0'),
            minute = schedule.minute.toString().padStart(2, '0'),
            daysOfWeek = schedule.daysOfWeek,
            intervalMinutes = schedule.intervalMinutes.toString(),
            cronExpression = schedule.cronExpression,
            timezoneId = schedule.timezoneId,
            deliveryMode = preset.deliveryMode,
            sessionMode = preset.sessionMode,
            capabilities = preset.capabilities,
            quietEnabled = quiet.enabled,
        )
    }

    /**
     * 校验草稿并转换为可保存的任务。
     *
     * 名称、指令与超时范围在客户端收敛；排期时间、星期、时区与 Cron 由排期计算器按当前时刻校验。
     *
     * @param draft 编辑草稿
     * @param base 原任务，新建时为空任务
     * @param nowMs 当前时刻
     * @param zone 设备时区
     * @param texts 文案解析入口
     * @param messages 校验错误文案资源映射
     * @return 校验通过的任务或可展示的失败原因
     */
    fun toTask(
        draft: ScheduledTaskDraft,
        base: ScheduledTask,
        nowMs: Long,
        zone: ZoneId,
        texts: ScheduledTaskTexts,
        messages: ScheduledTaskDraftMessages,
    ): ScheduledTaskDraftResult {
        val parsed = parseScheduledTaskDraft(draft, messages, texts, nowMs, zone)
        parsed.errors.values.firstOrNull()?.let { return ScheduledTaskDraftResult.Invalid(it) }
        val timing = requireNotNull(parsed.timing)
        return ScheduledTaskDraftResult.Valid(
            base.copy(
                name = draft.name.trim().take(ScheduledTask.MAX_NAME_CHARS),
                prompt = draft.prompt.trim().take(ScheduledTask.MAX_PROMPT_CHARS),
                schedule = timing.schedule,
                deliveryMode = draft.deliveryMode,
                sessionMode = draft.sessionMode,
                showRunningNotification = draft.showRunningNotification,
                modelId = draft.modelId.trim().takeIf { it.isNotEmpty() },
                reasoningEffort = parsed.reasoning?.wireValue,
                capabilities = draft.capabilities,
                timeoutSeconds = requireNotNull(parsed.timeout),
                misfirePolicy = draft.misfirePolicy,
                misfireWindowMinutes = parsed.window ?: base.misfireWindowMinutes.coerceIn(5, 1440),
                quietHours = timing.quiet,
            ),
        )
    }

    /**
     * 判断草稿是否可计算出下一次触发时间，供编辑器实时预览。
     *
     * @param draft 编辑草稿
     * @param nowMs 当前时刻
     * @param zone 设备时区
     * @param texts 文案解析入口
     * @param messages 校验错误文案资源映射
     * @return 下一次触发的本地时刻，排期无效时为空
     */
    fun previewNextRun(
        draft: ScheduledTaskDraft,
        nowMs: Long,
        zone: ZoneId,
        texts: ScheduledTaskTexts,
        messages: ScheduledTaskDraftMessages,
    ): Long? {
        val timing = parseScheduledTiming(draft, messages, texts, nowMs, zone) ?: return null
        return ScheduledTaskScheduleCalculator.computeNextRunAt(
            schedule = timing.schedule,
            afterMs = nowMs,
            quietHours = timing.quiet,
            defaultZone = zone,
        )
    }

    /**
     * 把分钟数格式化为 HH:mm。
     *
     * @param minutes 自午夜起经过的分钟数
     * @return 两位小时与分钟的 24 小时制文本
     */
    fun formatMinutes(minutes: Int): String =
        String.format(java.util.Locale.US, "%02d:%02d", (minutes / 60) % 24, minutes % 60)

    /**
     * 解析 HH:mm 文本，范围非法时返回 null。
     *
     * @param text 待解析的 24 小时制时间文本
     * @return 小时与分钟二元组，格式或取值非法时为空
     */
    fun parseClock(text: String): Pair<Int, Int>? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    /** 一次性触发时间的展示与输入格式。 */
    private val ONCE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
}

/**
 * 草稿校验文案，由界面层从资源解析后传入。
 *
 * @property nameRequired 名称为空时的提示
 * @property promptRequired 指令为空时的提示
 * @property timeInvalid 时分格式无效时的提示
 * @property daysRequired 未选择重复星期时的提示
 * @property onceTimeInvalid 一次性触发时间无法解析时的提示
 * @property intervalInvalid 固定间隔无法解析时的提示
 * @property timeoutInvalid 超时超出允许范围时的提示
 * @property misfireWindowInvalid 补跑窗口超出允许范围时的提示
 * @property quietTimeInvalid 安静时段起止时间无效时的提示
 * @property reasoningInvalid 思考强度覆盖值无效时的提示
 */
data class ScheduledTaskDraftMessages(
    val nameRequired: String,
    val promptRequired: String,
    val timeInvalid: String,
    val daysRequired: String,
    val onceTimeInvalid: String,
    val intervalInvalid: String,
    val timeoutInvalid: String,
    val misfireWindowInvalid: String,
    val quietTimeInvalid: String,
    val reasoningInvalid: String,
)

/** 解析界面展示所需的草稿校验文案。 */
fun scheduledTaskDraftMessages(context: Context): ScheduledTaskDraftMessages = ScheduledTaskDraftMessages(
    nameRequired = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_name_required),
    promptRequired = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_prompt_required),
    timeInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_time),
    daysRequired = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_days),
    onceTimeInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_once_hint),
    intervalInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_interval_hint),
    timeoutInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_timeout),
    misfireWindowInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_misfire_window),
    quietTimeInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_validation_quiet_time),
    reasoningInvalid = context.getString(com.joker.defthand.feature.ai.impl.R.string.ai_scheduled_ui_operation_failed),
)
