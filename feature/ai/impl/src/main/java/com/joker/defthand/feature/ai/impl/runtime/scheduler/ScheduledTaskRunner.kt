package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 定时任务结果通知通道，隔离 Android 通知系统便于验证交付语义。 */
internal interface ScheduledTaskNotifier {
    /** 发送常规成功结果通知。 */
    fun notifyResult(task: ScheduledTask, run: ScheduledTaskRun, summary: String): Boolean

    /** 发送失败或自动停用告警。 */
    fun notifyFailureOrAutoDisabled(task: ScheduledTask, reason: String, autoDisabled: Boolean): Boolean

    /** 发送锁屏 GUI 任务待用户点按执行的提醒。 */
    fun notifyGuiReadyForUser(task: ScheduledTask, reason: String): Boolean

    /** 清除指定运行的进度通知。 */
    fun clearProgress(runId: String)
}

/** 定时任务运行所需的平台副作用：锁屏判定、前台租约与运行中通知。 */
internal interface ScheduledTaskPlatformEffects {
    /** 设备是否处于锁屏状态。 */
    fun isDeviceLocked(): Boolean

    /** 尝试获取前台执行租约，返回 false 表示系统拒绝后台启动。 */
    suspend fun acquireRunLease(task: ScheduledTask, runId: String, startedAt: Long): Boolean

    /** 释放前台执行租约与进度通知。 */
    suspend fun releaseRunLease(task: ScheduledTask, runId: String)
}

/** 一次运行的归档会话句柄。 */
internal data class ScheduledTaskArchiveSession(
    val conversationId: String,
    val history: List<ConversationMessage>,
)

/** 定时任务归档会话入口：独立会话按次新建，专属频道续写同一会话。 */
internal interface ScheduledTaskArchive {
    /** 打开本轮归档会话，返回会话标识与此前历史。 */
    suspend fun open(task: ScheduledTask, runId: String, startedAt: Long): ScheduledTaskArchiveSession

    /**
     * 写入本轮用户指令与最终结果并更新会话状态。
     *
     * @param session 归档会话句柄
     * @param task 任务快照
     * @param status 运行终态
     * @param assistantText 正常完成时的模型正文
     * @param summary 写入时间线的结论摘要
     */
    suspend fun close(
        session: ScheduledTaskArchiveSession,
        task: ScheduledTask,
        status: ScheduledTaskRunStatus,
        assistantText: String,
        summary: String,
    )
}

/** 手动试跑受理结果。 */
internal sealed interface ScheduledTaskManualTriggerResult {
    /** 已受理并开始执行。 */
    data object Started : ScheduledTaskManualTriggerResult
    /** 该任务已有运行进行中。 */
    data object AlreadyRunning : ScheduledTaskManualTriggerResult
    /** 任务不存在。 */
    data object NotFound : ScheduledTaskManualTriggerResult
}

/**
 * 定时任务运行编排。
 *
 * 负责闹钟到期的漏跑裁决、单任务并发去重、手动试跑与停止、硬超时中止、失败计数与自动停用、
 * 交付模式裁决、结果通知和运行时间线落库。同一任务同一时刻只允许一个运行，不同任务可并行。
 * 每个任务的运行状态集合暴露给界面与工具层。
 */
@Singleton
internal class ScheduledTaskRunner @Inject constructor(
    private val repository: ScheduledTaskRepository,
    private val engine: ScheduledTaskEngine,
    private val archive: ScheduledTaskArchive,
    private val notifier: ScheduledTaskNotifier,
    private val effects: ScheduledTaskPlatformEffects,
    private val alarmSync: com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync,
    @param:ApplicationScope private val scope: CoroutineScope,
) {

    /** 进行中的任务标识集合，供界面展示运行中状态并禁用重复触发。 */
    private val _activeTaskIds = MutableStateFlow<Set<String>>(emptySet())

    /** 对外暴露的进行中任务标识。 */
    val activeTaskIds: StateFlow<Set<String>> = _activeTaskIds.asStateFlow()

    /** 任务标识到进行中执行的映射。 */
    private val activeByTaskId = ConcurrentHashMap<String, ActiveExecution>()

    /** 一次进行中运行的持有信息。 */
    private class ActiveExecution(val task: ScheduledTask, val runId: String) {
        val control = ScheduledTaskRunControl()
        val userCancelled = AtomicBoolean(false)
        @Volatile
        var job: Job? = null
    }

    /**
     * 处理一次闹钟唤醒。
     *
     * 读取全部到期任务，对每个任务按重叠、漏跑策略逐一裁决：正常执行、窗口内补跑或记录跳过并推进排期。
     * 处理结束后重新对账唯一的系统主闹钟，保证下一次唤醒仍有注册。
     *
     * @param nowMs 当前时刻
     */
    suspend fun onAlarmFired(nowMs: Long = System.currentTimeMillis()) {
        val texts = ScheduledTaskTexts.default()
        val due = repository.dueTasks(nowMs)
        for (task in due) {
            val scheduledFor = task.nextRunAt ?: continue
            if (isTaskRunning(task.id)) {
                recordSkipped(
                    task = task,
                    scheduledForAt = scheduledFor,
                    triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
                    reason = texts.get(AiApiRes.string.ai_scheduled_skip_overlap_running),
                    advanceSchedule = true,
                    nowMs = nowMs,
                )
                continue
            }
            when (val decision = ScheduledTaskScheduleCalculator.evaluateMisfire(task, scheduledFor, nowMs, texts = texts)) {
                ScheduledTaskScheduleCalculator.MisfireDecision.RunNow -> {
                    startExecution(task, ScheduledTaskTriggerSource.SCHEDULE, scheduledFor, true)
                }
                ScheduledTaskScheduleCalculator.MisfireDecision.RunCatchUp -> {
                    startExecution(task, ScheduledTaskTriggerSource.MISFIRE_CATCHUP, scheduledFor, true)
                }
                is ScheduledTaskScheduleCalculator.MisfireDecision.Skip -> {
                    recordSkipped(
                        task = task,
                        scheduledForAt = scheduledFor,
                        triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
                        reason = decision.reason,
                        advanceSchedule = true,
                        nowMs = nowMs,
                    )
                }
            }
        }
        alarmSync.syncNextAlarm(nowMs)
    }

    /**
     * 手动试跑任务。
     *
     * 试跑不受安静时段与漏跑策略限制，不修改原定排期与下次触发时间。
     *
     * @param taskId 任务标识
     * @return 受理结果
     */
    suspend fun requestRunNow(taskId: String): ScheduledTaskManualTriggerResult {
        val task = repository.getTask(taskId) ?: return ScheduledTaskManualTriggerResult.NotFound
        if (isTaskRunning(taskId)) return ScheduledTaskManualTriggerResult.AlreadyRunning
        val started = startExecution(task, ScheduledTaskTriggerSource.MANUAL, null, advanceSchedule = false)
        return if (started) ScheduledTaskManualTriggerResult.Started else ScheduledTaskManualTriggerResult.AlreadyRunning
    }

    /**
     * 停止正在运行的任务。
     *
     * 仅当任务存在进行中运行时返回 true；运行记录最终以已停止状态落库。
     *
     * @param taskId 任务标识
     * @return 是否命中进行中的运行
     */
    fun cancelRunningTask(taskId: String): Boolean {
        val active = activeByTaskId[taskId] ?: return false
        active.userCancelled.set(true)
        active.control.cancel()
        active.job?.cancel()
        return true
    }

    /** 任务当前是否正在运行。 */
    fun isTaskRunning(taskId: String): Boolean = activeByTaskId.containsKey(taskId)

    /**
     * 启动一次运行。
     *
     * 先以任务标识原子占位再在应用作用域内启动协程，占位失败视为已有运行进行中。
     */
    private fun startExecution(
        task: ScheduledTask,
        triggerSource: ScheduledTaskTriggerSource,
        scheduledForAt: Long?,
        advanceSchedule: Boolean,
    ): Boolean {
        val runId = "sched-" + UUID.randomUUID()
        val active = ActiveExecution(task, runId)
        if (activeByTaskId.putIfAbsent(task.id, active) != null) return false
        publishActive()
        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            try {
                execute(task, triggerSource, scheduledForAt, advanceSchedule, active)
            } catch (cancel: CancellationException) {
                // 取消已由执行体落库，协程按结构化并发约定结束
                if (!active.userCancelled.get()) throw cancel
            } catch (failure: Throwable) {
                AppLogger.e("定时任务运行编排异常", failure)
            } finally {
                withContext(NonCancellable) { cleanup(active) }
            }
        }
        active.job = job
        job.start()
        return true
    }

    /** 释放占位与运行上下文。 */
    private suspend fun cleanup(active: ActiveExecution) {
        val runId = active.runId
        ScheduledTaskRunContextHolder.clear(runId)
        ScheduledTaskRunReportRegistry.clear(runId)
        activeByTaskId.remove(active.task.id, active)
        publishActive()
        runCatching { effects.releaseRunLease(active.task, runId) }
        runCatching { notifier.clearProgress(runId) }
    }

    /** 发布当前运行中的任务标识集合。 */
    private fun publishActive() {
        _activeTaskIds.value = activeByTaskId.keys.toSet()
    }

    /** 执行一次已受理的运行并提交全部结果。 */
    private suspend fun execute(
        task: ScheduledTask,
        triggerSource: ScheduledTaskTriggerSource,
        scheduledForAt: Long?,
        advanceSchedule: Boolean,
        active: ActiveExecution,
    ) {
        val texts = ScheduledTaskTexts.default()
        val startedAt = System.currentTimeMillis()
        val runId = active.runId
        // 非手动触发的 GUI 任务在锁屏时改发可交互提醒，不闯入锁屏界面
        if (triggerSource != ScheduledTaskTriggerSource.MANUAL &&
            task.capabilities.guiTools &&
            effects.isDeviceLocked()
        ) {
            val reason = texts.get(AiApiRes.string.ai_scheduled_skip_locked_gui_deferred)
            val skipped = recordSkipped(task, scheduledForAt, triggerSource, reason, advanceSchedule, startedAt)
            if (skipped != null) {
                val notified = runCatching { notifier.notifyGuiReadyForUser(skipped.task, reason) }.getOrDefault(false)
                if (notified) runCatching { repository.markRunNotified(skipped.runId, true) }
            }
            return
        }
        val leaseAcquired = runCatching { effects.acquireRunLease(task, runId, startedAt) }.getOrElse { failure ->
            AppLogger.e("定时任务获取执行租约失败", failure)
            false
        }
        if (!leaseAcquired) {
            recordSkipped(
                task = task,
                scheduledForAt = scheduledForAt,
                triggerSource = triggerSource,
                reason = texts.get(AiApiRes.string.ai_scheduled_skip_fgs_denied),
                advanceSchedule = advanceSchedule,
                nowMs = startedAt,
            )
            return
        }
        val archiveSession = runCatching { archive.open(task, runId, startedAt) }
            .onFailure { failure -> AppLogger.e("定时任务归档会话打开失败", failure) }
            .getOrNull()
        repository.recordRunStarted(
            ScheduledTaskRun(
                id = runId,
                taskId = task.id,
                triggerSource = triggerSource,
                scheduledForAt = scheduledForAt,
                startedAt = startedAt,
                status = ScheduledTaskRunStatus.RUNNING,
                archiveConversationKey = archiveSession?.conversationId,
            ),
        )
        val runContext = ScheduledTaskRunContext(
            taskId = task.id,
            taskName = task.name,
            runId = runId,
            triggerSource = triggerSource,
            deliveryMode = task.deliveryMode,
            showRunningNotification = task.showRunningNotification,
            sessionMode = task.sessionMode,
            capabilities = task.capabilities,
            memo = task.memo,
            scheduledForAt = scheduledForAt,
            startedAt = startedAt,
        )
        ScheduledTaskRunContextHolder.set(runContext)
        val timeoutMs = task.timeoutSeconds.coerceIn(1, ScheduledTask.MAX_TIMEOUT_SECONDS) * 1000L
        var outcome: ScheduledTaskEngineOutcome? = null
        var timedOut = false
        var externallyCancelled = false
        try {
            val raw = withTimeoutOrNull(timeoutMs) {
                engine.run(task, runContext, archiveSession?.history.orEmpty(), active.control)
            }
            if (raw == null) {
                timedOut = true
                active.control.cancel()
            } else {
                outcome = raw
            }
        } catch (timeout: TimeoutCancellationException) {
            timedOut = true
            active.control.cancel()
        } catch (cancel: CancellationException) {
            if (!active.userCancelled.get()) externallyCancelled = true
        } catch (failure: Throwable) {
            AppLogger.e("定时任务执行引擎异常", failure)
            outcome = ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.FAILED,
                message = failure.message.orEmpty(),
            )
        }
        // 取消或超时后外层作业可能已不活跃，收尾写入与通知必须脱离取消作用域完成
        withContext(NonCancellable) {
        val finishedAt = System.currentTimeMillis()
        val reported = ScheduledTaskRunReportRegistry.consume(runId)
        val label = outcome?.modelLabel.orEmpty()
        var status: ScheduledTaskRunStatus
        var summary: String
        var notifySuccess = false
        when {
            timedOut -> {
                status = ScheduledTaskRunStatus.TIMEOUT
                summary = texts.get(AiApiRes.string.ai_scheduled_run_timeout_summary, task.timeoutSeconds)
            }
            active.userCancelled.get() || externallyCancelled ||
                outcome?.status == ScheduledTaskEngineStatus.CANCELLED || active.control.isCancelled -> {
                status = ScheduledTaskRunStatus.CANCELLED
                summary = texts.get(AiApiRes.string.ai_scheduled_run_cancelled_summary)
            }
            outcome?.status == ScheduledTaskEngineStatus.FAILED -> {
                status = ScheduledTaskRunStatus.FAILED
                summary = outcome.message.ifBlank { texts.get(AiApiRes.string.ai_scheduled_status_failed) }
            }
            else -> {
                val decision = ScheduledTaskTaskPolicy.decideSuccessDelivery(
                    deliveryMode = task.deliveryMode,
                    reportedOutcome = reported,
                    content = outcome?.content.orEmpty(),
                    fallbackTitle = texts.get(AiApiRes.string.ai_scheduled_run_completed_summary),
                    texts = texts,
                )
                status = decision.status
                summary = decision.summary
                notifySuccess = decision.notifySuccess
            }
        }
        val run = ScheduledTaskRun(
            id = runId,
            taskId = task.id,
            triggerSource = triggerSource,
            scheduledForAt = scheduledForAt,
            startedAt = startedAt,
            finishedAt = finishedAt,
            status = status,
            summary = summary.take(MAX_SUMMARY_CHARS),
            notified = false,
            archiveConversationKey = archiveSession?.conversationId,
            modelLabel = label,
        )
        val commit = repository.recordRunFinished(run, advanceSchedule, finishedAt, texts = texts)
        if (archiveSession != null) {
            runCatching {
                archive.close(archiveSession, task, status, outcome?.content.orEmpty(), run.summary)
            }.onFailure { failure -> AppLogger.e("定时任务归档写入失败", failure) }
        }
        if (commit != null) {
            val notified = when {
                notifySuccess -> runCatching {
                    notifier.notifyResult(commit.task, run, run.summary)
                }.getOrDefault(false)
                status == ScheduledTaskRunStatus.FAILED || status == ScheduledTaskRunStatus.TIMEOUT -> runCatching {
                    notifier.notifyFailureOrAutoDisabled(
                        task = commit.task,
                        reason = commit.task.autoDisabledReason ?: run.summary,
                        autoDisabled = commit.autoDisabledNow,
                    )
                }.getOrDefault(false)
                else -> false
            }
            if (notified) runCatching { repository.markRunNotified(runId, true) }
        }
        }
    }

    /** 已落库的跳过记录。 */
    private data class SkippedRun(val runId: String, val task: ScheduledTask)

    /** 记录一次跳过并推进排期，返回更新后的任务与运行标识。 */
    private suspend fun recordSkipped(
        task: ScheduledTask,
        scheduledForAt: Long?,
        triggerSource: ScheduledTaskTriggerSource,
        reason: String,
        advanceSchedule: Boolean,
        nowMs: Long,
    ): SkippedRun? {
        val runId = "sched-" + UUID.randomUUID()
        val run = ScheduledTaskRun(
            id = runId,
            taskId = task.id,
            triggerSource = triggerSource,
            scheduledForAt = scheduledForAt,
            startedAt = nowMs,
            finishedAt = nowMs,
            status = ScheduledTaskRunStatus.SKIPPED,
            summary = reason.take(MAX_SUMMARY_CHARS),
            notified = false,
        )
        return runCatching {
            repository.recordRunFinished(run, advanceSchedule, nowMs, texts = ScheduledTaskTexts.default())
        }.onFailure { failure -> AppLogger.e("定时任务跳过记录写入失败", failure) }
            .getOrNull()
            ?.let { commit -> SkippedRun(runId, commit.task) }
    }

    private companion object {
        /** 运行摘要展示长度上限。 */
        const val MAX_SUMMARY_CHARS = 300
    }
}
