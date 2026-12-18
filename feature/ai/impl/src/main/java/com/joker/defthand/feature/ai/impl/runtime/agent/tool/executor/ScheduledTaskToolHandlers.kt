package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskManualTriggerResult
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskReportedOutcome
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunReportRegistry
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskToolCatalog
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * scheduled_tasks 工具参数。
 *
 * 查看、创建、修改、删除与立即试跑共用同一份参数声明，未提供的字段保持默认语义。
 */
@Serializable
internal data class ScheduledTasksArguments(
    val action: String = "",
    @SerialName("task_id") val taskId: String = "",
    val name: String = "",
    val prompt: String = "",
    @SerialName("trigger_kind") val triggerKind: String = "",
    val hour: Int? = null,
    val minute: Int? = null,
    @SerialName("days_of_week") val daysOfWeek: List<Int> = emptyList(),
    @SerialName("interval_minutes") val intervalMinutes: Int? = null,
    @SerialName("delay_minutes") val delayMinutes: Int? = null,
    @SerialName("trigger_at") val triggerAt: String = "",
    val cron: String = "",
    @SerialName("delivery_mode") val deliveryMode: String = "",
    @SerialName("show_running_notification") val showRunningNotification: Boolean? = null,
    @SerialName("session_mode") val sessionMode: String = "",
    val enabled: Boolean? = null,
    @SerialName("allow_gui") val allowGui: Boolean? = null,
    @SerialName("timeout_seconds") val timeoutSeconds: Int? = null,
)

/**
 * 定时任务管理工具处理器。
 *
 * 常规对话通过该工具查看、创建、修改、删除或立即试跑定时任务；
 * 任务的排期参数统一经排期计算器校验与归一化后落库，并由仓库重算下次触发时间与系统闹钟。
 */
internal class ScheduledTasksToolHandler(
    private val repository: ScheduledTaskRepository,
    private val runner: ScheduledTaskRunner,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val defaultZone: () -> ZoneId = { ZoneId.systemDefault() },
) : AgentToolHandler<ScheduledTasksArguments>(
    name = ScheduledTaskToolCatalog.TOOL_MANAGE,
    argumentsSerializer = ScheduledTasksArguments.serializer(),
) {

    public override suspend fun invoke(arguments: ScheduledTasksArguments): AgentToolOutcome {
        val now = nowMs()
        val zone = defaultZone()
        return when (arguments.action) {
            "list" -> list(now, zone)
            "create" -> create(arguments, now, zone)
            "update" -> update(arguments, now, zone)
            "delete" -> delete(arguments, now)
            "run_now" -> runNow(arguments)
            else -> AgentToolOutcome.failure("INVALID_ARGUMENTS", "action 仅支持 list、create、update、delete、run_now")
        }
    }

    private suspend fun list(now: Long, zone: ZoneId): AgentToolOutcome {
        val tasks = repository.allTasks()
        val activeIds = runner.activeTaskIds.value
        return AgentToolOutcome.success {
            putJsonArray("tasks") {
                tasks.forEach { task ->
                    add(
                        buildJsonObject {
                            put("id", task.id)
                            put("name", task.name)
                            put("enabled", task.enabled)
                            put("trigger_kind", task.schedule.kind.wireValue)
                            put("schedule", ScheduledTaskScheduleCalculator.describeSchedule(task.schedule, zone))
                            put("next_run_at", task.nextRunAt?.toString() ?: "")
                            put(
                                "next_run",
                                ScheduledTaskScheduleCalculator.formatNextRunLabel(task.nextRunAt, now, zone),
                            )
                            put("delivery_mode", task.deliveryMode.wireValue)
                            put("session_mode", task.sessionMode.wireValue)
                            put("running", task.id in activeIds)
                            put("last_status", task.lastStatus?.wireValue ?: "")
                            put("last_summary", task.lastSummary)
                            put("consecutive_failures", task.consecutiveFailures)
                            put("auto_disabled_reason", task.autoDisabledReason ?: "")
                            put("has_memo", task.memo.isNotBlank())
                        },
                    )
                }
            }
        }
    }

    private suspend fun create(arguments: ScheduledTasksArguments, now: Long, zone: ZoneId): AgentToolOutcome {
        val name = arguments.name.trim()
        val prompt = arguments.prompt.trim()
        if (name.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "创建任务需要提供 name")
        if (prompt.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "创建任务需要提供 prompt")
        val kind = parseTriggerKind(arguments.triggerKind, default = ScheduledTaskTriggerKind.DAILY)
            ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "trigger_kind 仅支持 once、daily、weekdays、weekly、interval、cron")
        val schedule = buildSchedule(
            existing = ScheduledTaskSchedule(kind = kind),
            arguments = arguments,
            kind = kind,
            now = now,
            zone = zone,
        ) ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "无法解析一次性任务的触发时间，请提供 delay_minutes 或 ISO / yyyy-MM-dd HH:mm 格式的 trigger_at")
        ScheduledTaskScheduleCalculator.validateSchedule(schedule, now, zone)?.let { error ->
            return AgentToolOutcome.failure("INVALID_ARGUMENTS", error)
        }
        val delivery = parseDeliveryMode(arguments.deliveryMode, ScheduledTaskDeliveryMode.ALWAYS)
            ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "delivery_mode 仅支持 always、on_change、silent")
        val session = parseSessionMode(arguments.sessionMode, ScheduledTaskSessionMode.ISOLATED)
            ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "session_mode 仅支持 isolated、dedicated")
        val task = ScheduledTask(
            id = "",
            name = name,
            prompt = prompt,
            enabled = arguments.enabled ?: true,
            schedule = schedule,
            misfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
            quietHours = ScheduledTaskQuietHours(),
            deliveryMode = delivery,
            showRunningNotification = arguments.showRunningNotification ?: false,
            sessionMode = session,
            capabilities = ScheduledTaskCapabilities(guiTools = arguments.allowGui ?: false),
            timeoutSeconds = arguments.timeoutSeconds ?: ScheduledTask.DEFAULT_TIMEOUT_SECONDS,
            createdAt = now,
            updatedAt = now,
        )
        val saved = repository.saveTask(task, now, zone)
        return AgentToolOutcome.success { put("task", taskSummary(saved, now, zone)) }
    }

    private suspend fun update(arguments: ScheduledTasksArguments, now: Long, zone: ZoneId): AgentToolOutcome {
        val taskId = arguments.taskId.trim()
        if (taskId.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "update 需要提供 task_id")
        val existing = repository.getTask(taskId) ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到定时任务：" + taskId)
        val requestedKind = arguments.triggerKind.trim().takeIf { it.isNotEmpty() }?.let { kind ->
            parseTriggerKind(kind, default = null)
                ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "trigger_kind 仅支持 once、daily、weekdays、weekly、interval、cron")
        }
        val scheduleTouched = requestedKind != null || arguments.hour != null || arguments.minute != null ||
            arguments.daysOfWeek.isNotEmpty() || arguments.intervalMinutes != null ||
            arguments.delayMinutes != null || arguments.triggerAt.isNotBlank() || arguments.cron.isNotBlank()
        val schedule = if (scheduleTouched) {
            val kind = requestedKind ?: existing.schedule.kind
            if (kind == ScheduledTaskTriggerKind.ONCE) {
                val triggerAt = when {
                    arguments.delayMinutes != null -> now + arguments.delayMinutes * 60_000L
                    arguments.triggerAt.isNotBlank() -> ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime(arguments.triggerAt, zone)
                    else -> existing.schedule.triggerAtEpochMs
                } ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "无法解析一次性任务的触发时间，请提供 delay_minutes 或 ISO / yyyy-MM-dd HH:mm 格式的 trigger_at")
                ScheduledTaskSchedule(kind = kind, triggerAtEpochMs = triggerAt, timezoneId = existing.schedule.timezoneId)
            } else {
                buildSchedule(existing.schedule, arguments, kind, now, zone)
                    ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "无法解析排期配置")
            }
        } else {
            existing.schedule
        }
        ScheduledTaskScheduleCalculator.validateSchedule(schedule, now, zone)?.let { error ->
            return AgentToolOutcome.failure("INVALID_ARGUMENTS", error)
        }
        val delivery = arguments.deliveryMode.trim().takeIf { it.isNotEmpty() }?.let { raw ->
            parseDeliveryMode(raw, null) ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "delivery_mode 仅支持 always、on_change、silent")
        } ?: existing.deliveryMode
        val session = arguments.sessionMode.trim().takeIf { it.isNotEmpty() }?.let { raw ->
            parseSessionMode(raw, null) ?: return AgentToolOutcome.failure("INVALID_ARGUMENTS", "session_mode 仅支持 isolated、dedicated")
        } ?: existing.sessionMode
        val updated = existing.copy(
            name = arguments.name.trim().takeIf { it.isNotEmpty() } ?: existing.name,
            prompt = arguments.prompt.trim().takeIf { it.isNotEmpty() } ?: existing.prompt,
            schedule = schedule,
            deliveryMode = delivery,
            sessionMode = session,
            showRunningNotification = arguments.showRunningNotification ?: existing.showRunningNotification,
            enabled = arguments.enabled ?: existing.enabled,
            capabilities = arguments.allowGui?.let { gui -> existing.capabilities.copy(guiTools = gui) } ?: existing.capabilities,
            timeoutSeconds = arguments.timeoutSeconds ?: existing.timeoutSeconds,
        )
        val saved = repository.saveTask(updated, now, zone)
        return AgentToolOutcome.success { put("task", taskSummary(saved, now, zone)) }
    }

    private suspend fun delete(arguments: ScheduledTasksArguments, now: Long): AgentToolOutcome {
        val taskId = arguments.taskId.trim()
        if (taskId.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "delete 需要提供 task_id")
        val existing = repository.getTask(taskId) ?: return AgentToolOutcome.failure("NOT_FOUND", "未找到定时任务：" + taskId)
        repository.deleteTask(taskId, now)
        return AgentToolOutcome.success { put("deleted", existing.id) }
    }

    private suspend fun runNow(arguments: ScheduledTasksArguments): AgentToolOutcome {
        val taskId = arguments.taskId.trim()
        if (taskId.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "run_now 需要提供 task_id")
        return when (runner.requestRunNow(taskId)) {
            ScheduledTaskManualTriggerResult.Started -> AgentToolOutcome.success {
                put("task_id", taskId)
                put("state", "started")
            }
            ScheduledTaskManualTriggerResult.AlreadyRunning -> AgentToolOutcome.failure("ALREADY_RUNNING", "该任务已有运行进行中，请等待结束")
            ScheduledTaskManualTriggerResult.NotFound -> AgentToolOutcome.failure("NOT_FOUND", "未找到定时任务：" + taskId)
        }
    }

    private fun buildSchedule(
        existing: ScheduledTaskSchedule,
        arguments: ScheduledTasksArguments,
        kind: ScheduledTaskTriggerKind,
        now: Long,
        zone: ZoneId,
    ): ScheduledTaskSchedule? {
        val hour = arguments.hour ?: existing.hour
        val minute = arguments.minute ?: existing.minute
        return when (kind) {
            ScheduledTaskTriggerKind.ONCE -> {
                val triggerAt = when {
                    arguments.delayMinutes != null -> now + arguments.delayMinutes * 60_000L
                    arguments.triggerAt.isNotBlank() -> ScheduledTaskScheduleCalculator.parseIsoOrLocalDateTime(arguments.triggerAt, zone)
                    else -> existing.triggerAtEpochMs
                } ?: return null
                ScheduledTaskSchedule(kind = kind, triggerAtEpochMs = triggerAt, timezoneId = existing.timezoneId)
            }
            ScheduledTaskTriggerKind.DAILY -> existing.copy(kind = kind, hour = hour, minute = minute)
            ScheduledTaskTriggerKind.WEEKDAYS -> existing.copy(kind = kind, hour = hour, minute = minute)
            ScheduledTaskTriggerKind.WEEKLY -> existing.copy(
                kind = kind,
                hour = hour,
                minute = minute,
                daysOfWeek = arguments.daysOfWeek.ifEmpty { existing.daysOfWeek }.toSet(),
            )
            ScheduledTaskTriggerKind.INTERVAL -> existing.copy(
                kind = kind,
                intervalMinutes = arguments.intervalMinutes ?: existing.intervalMinutes,
            )
            ScheduledTaskTriggerKind.CRON -> existing.copy(
                kind = kind,
                cronExpression = arguments.cron.ifBlank { existing.cronExpression },
            )
        }
    }

    private fun taskSummary(task: ScheduledTask, now: Long, zone: ZoneId) = buildJsonObject {
        put("id", task.id)
        put("name", task.name)
        put("enabled", task.enabled)
        put("trigger_kind", task.schedule.kind.wireValue)
        put("schedule", ScheduledTaskScheduleCalculator.describeSchedule(task.schedule, zone))
        put("next_run", ScheduledTaskScheduleCalculator.formatNextRunLabel(task.nextRunAt, now, zone))
        put("next_run_at", task.nextRunAt?.toString() ?: "")
        put("delivery_mode", task.deliveryMode.wireValue)
        put("session_mode", task.sessionMode.wireValue)
        put("show_running_notification", task.showRunningNotification)
        put("timeout_seconds", task.timeoutSeconds)
        put("allow_gui", task.capabilities.guiTools)
    }

    private fun parseTriggerKind(raw: String, default: ScheduledTaskTriggerKind?): ScheduledTaskTriggerKind? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return default
        return ScheduledTaskTriggerKind.entries.firstOrNull { it.wireValue == value }
    }

    private fun parseDeliveryMode(raw: String, default: ScheduledTaskDeliveryMode?): ScheduledTaskDeliveryMode? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return default
        return ScheduledTaskDeliveryMode.entries.firstOrNull { it.wireValue == value }
    }

    private fun parseSessionMode(raw: String, default: ScheduledTaskSessionMode?): ScheduledTaskSessionMode? {
        val value = raw.trim().lowercase()
        if (value.isEmpty()) return default
        return ScheduledTaskSessionMode.entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * scheduled_task_update_memo 工具参数。
 */
@Serializable
internal data class ScheduledTaskMemoArguments(val content: String)

/**
 * 任务小记事本更新工具。
 *
 * 仅允许当前无人值守运行调用，写入任务自身的私有记录供下次运行对比；无运行上下文时拒绝。
 */
internal class ScheduledTaskUpdateMemoToolHandler(
    private val repository: ScheduledTaskRepository,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : AgentToolHandler<ScheduledTaskMemoArguments>(
    name = ScheduledTaskToolCatalog.TOOL_UPDATE_MEMO,
    argumentsSerializer = ScheduledTaskMemoArguments.serializer(),
) {
    public override suspend fun invoke(arguments: ScheduledTaskMemoArguments): AgentToolOutcome {
        val context = ScheduledTaskRunContextHolder.current
            ?: return AgentToolOutcome.failure("NO_RUN_CONTEXT", "当前没有进行中的定时任务运行，无法更新任务记事本")
        if (arguments.content.length > ScheduledTask.MAX_MEMO_CHARS) {
            return AgentToolOutcome.failure(
                "INVALID_ARGUMENTS",
                "记事本内容超过 " + ScheduledTask.MAX_MEMO_CHARS + " 字符上限",
            )
        }
        val updated = repository.updateMemo(context.taskId, arguments.content, nowMs())
        if (!updated) return AgentToolOutcome.failure("NOT_FOUND", "定时任务已不存在，记事本未更新")
        return AgentToolOutcome.success {
            put("updated", true)
            put("length", arguments.content.trim().length)
        }
    }
}

/**
 * scheduled_task_report 工具参数。
 */
@Serializable
internal data class ScheduledTaskReportArguments(val outcome: String, val summary: String)

/**
 * 任务交付结论上报工具。
 *
 * 仅允许当前无人值守运行调用：把无变化或需要通知的意图登记到当前运行，由运行编排在结束时统一裁决。
 */
internal class ScheduledTaskReportToolHandler : AgentToolHandler<ScheduledTaskReportArguments>(
    name = ScheduledTaskToolCatalog.TOOL_REPORT,
    argumentsSerializer = ScheduledTaskReportArguments.serializer(),
) {
    public override suspend fun invoke(arguments: ScheduledTaskReportArguments): AgentToolOutcome {
        val context = ScheduledTaskRunContextHolder.current
            ?: return AgentToolOutcome.failure("NO_RUN_CONTEXT", "当前没有进行中的定时任务运行，无法上报交付结论")
        val outcome = when (arguments.outcome.trim().lowercase()) {
            "deliver" -> ScheduledTaskReportedOutcome.Outcome.DELIVER
            "no_change" -> ScheduledTaskReportedOutcome.Outcome.NO_CHANGE
            else -> return AgentToolOutcome.failure("INVALID_ARGUMENTS", "outcome 仅支持 deliver 或 no_change")
        }
        val summary = arguments.summary.trim()
        if (summary.isEmpty()) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "summary 不能为空")
        if (summary.length > 300) return AgentToolOutcome.failure("INVALID_ARGUMENTS", "summary 超过 300 字符上限")
        ScheduledTaskRunReportRegistry.record(context.runId, ScheduledTaskReportedOutcome(outcome, summary))
        return AgentToolOutcome.success { put("recorded", true) }
    }
}