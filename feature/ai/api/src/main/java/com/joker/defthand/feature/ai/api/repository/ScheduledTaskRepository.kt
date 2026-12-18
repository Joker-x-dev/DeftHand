package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.database.dao.ScheduledTaskDao

import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskEntity
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskRunEntity
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 定时任务仓库。
 *
 * 统一封装任务与运行记录的读写、排期归一化、状态推进与连续失败自动停用；
 * 所有写操作串行执行，避免并发提交互相覆盖下次触发时间。
 * 任务配置的保存会自动重算下次触发并请求闹钟对账，UI 与工具不直接操作 DAO。
 */
@Singleton
class ScheduledTaskRepository @Inject constructor(
    private val dao: ScheduledTaskDao,
    private val alarmSync: dagger.Lazy<ScheduledTaskAlarmSync>,
) {

    /** 共享 JSON 配置：忽略未知字段以兼容旧版本数据，写出时保留默认字段。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** 写操作互斥锁，串行化任务保存、结果提交与重启对账。 */
    private val writeMutex = Mutex()

    /** 观察全部任务，排序为启用优先、最近触发优先。 */
    fun observeTasks(): Flow<List<ScheduledTask>> =
        dao.observeTasks().map { list -> list.map { it.toDomain() } }

    /** 观察单个任务。 */
    fun observeTask(taskId: String): Flow<ScheduledTask?> =
        dao.observeTask(taskId).map { it?.toDomain() }

    /** 观察单个任务的运行时间线，最新在前。 */
    fun observeRuns(taskId: String, limit: Int = 50): Flow<List<ScheduledTaskRun>> =
        dao.observeRuns(taskId, limit).map { list -> list.map { it.toDomain() } }

    /** 读取全部任务快照。 */
    suspend fun allTasks(): List<ScheduledTask> = dao.allTasks().map { it.toDomain() }

    /** 读取单个任务快照。 */
    suspend fun getTask(taskId: String): ScheduledTask? = dao.getTask(taskId)?.toDomain()

    /** 读取最近到期的已启用任务。 */
    suspend fun nextEnabledTask(): ScheduledTask? = dao.nextEnabledTask()?.toDomain()

    /** 读取指定时刻已到期的全部启用任务。 */
    suspend fun dueTasks(nowMs: Long = System.currentTimeMillis()): List<ScheduledTask> =
        dao.dueTasks(nowMs).map { it.toDomain() }

    /** 读取单个任务的运行记录。 */
    suspend fun listRuns(taskId: String, limit: Int = 50): List<ScheduledTaskRun> =
        dao.listRuns(taskId, limit).map { it.toDomain() }

    /** 读取单条运行记录。 */
    suspend fun getRun(runId: String): ScheduledTaskRun? = dao.getRun(runId)?.toDomain()

    /**
     * 新建或更新定时任务，并自动重算下一次触发时间与系统闹钟。
     *
     * 手动启用或修改排期时清除旧的自动停用原因和连续失败计数。
     */
    suspend fun saveTask(
        task: ScheduledTask,
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        rescheduleAlarm: Boolean = true,
    ): ScheduledTask = writeMutex.withLock {
        val normalizedId = task.id.ifBlank { UUID.randomUUID().toString() }
        val existing = dao.getTask(normalizedId)?.toDomain()
        // 专属频道指向真实归档会话；首次运行时创建会话并回写标识，未创建前保持为空
        val dedicatedKey = if (task.sessionMode == ScheduledTaskSessionMode.DEDICATED) {
            task.dedicatedConversationKey?.takeIf { it.isNotBlank() }
                ?: existing?.dedicatedConversationKey?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val nextRunAt = if (task.enabled) {
            computeNextRunAt(task, nowMs, defaultZone)
        } else {
            null
        }
        // 一次性任务没有后续触发点时视为已结束，不允许保持启用
        val effectiveEnabled = if (task.schedule.kind == ScheduledTaskTriggerKind.ONCE && task.enabled && nextRunAt == null) {
            false
        } else {
            task.enabled
        }
        val normalized = task.copy(
            id = normalizedId,
            name = task.name.trim().take(ScheduledTask.MAX_NAME_CHARS),
            prompt = task.prompt.trim().take(ScheduledTask.MAX_PROMPT_CHARS),
            enabled = effectiveEnabled,
            dedicatedConversationKey = dedicatedKey,
            timeoutSeconds = task.timeoutSeconds.coerceIn(
                ScheduledTask.MIN_TIMEOUT_SECONDS,
                ScheduledTask.MAX_TIMEOUT_SECONDS,
            ),
            misfireWindowMinutes = task.misfireWindowMinutes.coerceIn(5, 24 * 60),
            memo = task.memo.take(ScheduledTask.MAX_MEMO_CHARS),
            nextRunAt = if (effectiveEnabled) nextRunAt else null,
            consecutiveFailures = if (effectiveEnabled) 0 else task.consecutiveFailures,
            autoDisabledReason = if (effectiveEnabled) null else task.autoDisabledReason,
            createdAt = existing?.createdAt?.takeIf { it > 0L } ?: task.createdAt.takeIf { it > 0L } ?: nowMs,
            updatedAt = nowMs,
        )
        dao.upsertTask(normalized.toEntity())
        if (rescheduleAlarm) alarmSync.get().syncNextAlarm(nowMs)
        normalized
    }

    /** 切换任务启用状态：启用时清零失败计数与自动停用原因，停用时清空下次触发。 */
    suspend fun setEnabled(
        taskId: String,
        enabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        rescheduleAlarm: Boolean = true,
    ): ScheduledTask? {
        val current = getTask(taskId) ?: return null
        val updated = current.copy(
            enabled = enabled,
            consecutiveFailures = if (enabled) 0 else current.consecutiveFailures,
            autoDisabledReason = if (enabled) null else current.autoDisabledReason,
        )
        return saveTask(
            task = updated,
            nowMs = nowMs,
            defaultZone = defaultZone,
            rescheduleAlarm = rescheduleAlarm,
        )
    }

    /** 更新任务小记事本，内容裁剪到长度上限并去除首尾空白；任务不存在时返回 false。 */
    suspend fun updateMemo(
        taskId: String,
        memo: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = writeMutex.withLock {
        val current = dao.getTask(taskId) ?: return@withLock false
        dao.updateMemo(current.id, memo.trim().take(ScheduledTask.MAX_MEMO_CHARS), nowMs)
        true
    }

    /** 删除任务及其运行记录并重算闹钟。 */
    suspend fun deleteTask(
        taskId: String,
        nowMs: Long = System.currentTimeMillis(),
        rescheduleAlarm: Boolean = true,
    ) {
        writeMutex.withLock {
            dao.deleteTask(taskId)
            if (rescheduleAlarm) alarmSync.get().syncNextAlarm(nowMs)
        }
    }

    /** 回写专属频道的归档会话标识，不触碰任务配置与排期。 */
    suspend fun updateDedicatedConversationKey(
        taskId: String,
        conversationKey: String,
        nowMs: Long = System.currentTimeMillis(),
    ) = writeMutex.withLock {
        dao.updateDedicatedConversationKey(taskId, conversationKey, nowMs)
    }

    /** 更新运行记录的送达标记，用于通知发送结果回写。 */
    suspend fun markRunNotified(runId: String, notified: Boolean) = writeMutex.withLock {
        dao.updateRunNotified(runId, notified)
    }

    /**
     * 原子认领一次已到期的计划触发。
     *
     * 仅当任务仍启用且下次触发时间等于 [scheduledForAt] 时成功；成功后立即推进下次触发时间，
     * 一次性任务随即停用并清空下次触发。后续触发时刻沿用原计划节拍，并从 [scheduledForAt]
     * 向后跳过所有不晚于 [nowMs] 的时刻，执行耗时不会改变间隔任务的相位。
     * 调用方在认领成功后负责对账主闹钟，运行期间不会再次到期同一触发时刻。
     *
     * @param taskId 任务标识
     * @param scheduledForAt 本次被认领的计划触发时刻
     * @param nowMs 认领发生时刻，也作为后续触发必须晚于的基准
     * @param defaultZone 设备时区
     * @return 排期已推进的任务快照；任务不存在、已停用或触发时刻已变化时返回 null
     */
    suspend fun claimDueTask(
        taskId: String,
        scheduledForAt: Long,
        nowMs: Long = scheduledForAt,
        defaultZone: ZoneId = ZoneId.systemDefault(),
    ): ScheduledTask? = writeMutex.withLock {
        val current = dao.getTask(taskId)?.toDomain() ?: return@withLock null
        // 只有仍启用、已到期且计划触发时刻未变化的任务才能被本次唤醒认领
        if (!current.enabled || current.nextRunAt != scheduledForAt || scheduledForAt > nowMs) return@withLock null
        val isOnce = current.schedule.kind == ScheduledTaskTriggerKind.ONCE
        val nextRunAt = if (isOnce) null else computeClaimedNextRunAt(current, scheduledForAt, nowMs, defaultZone)
        val updated = current.copy(
            enabled = if (isOnce) false else current.enabled,
            nextRunAt = nextRunAt,
            updatedAt = nowMs,
        )
        dao.upsertTask(updated.toEntity())
        updated
    }

    /**
     * 计算认领后的下一次触发。
     *
     * 从原定计划时刻开始寻找晚于当前时刻的触发点：固定间隔与 Cron 保持原相位，
     * 长时间补跑也不会落在已过去的时刻。
     *
     * @param task 已认领的任务配置
     * @param scheduledForAt 本次认领的计划触发时刻
     * @param nowMs 认领发生时刻
     * @param defaultZone 设备时区
     * @return 晚于当前时刻的下一次触发；无后续触发时为空
     */
    private fun computeClaimedNextRunAt(
        task: ScheduledTask,
        scheduledForAt: Long,
        nowMs: Long,
        defaultZone: ZoneId,
    ): Long? {
        if (task.schedule.kind == ScheduledTaskTriggerKind.ONCE) return null
        var anchor = scheduledForAt
        var next: Long? = null
        var steps = 0
        while (steps < MAX_CLAIM_LOOKAHEAD_STEPS) {
            next = computeNextRunAt(task, anchor, defaultZone)
            if (next == null || next > nowMs) return next
            anchor = next
            steps++
        }
        // 极端长窗口排期兜底：直接求当前时刻之后的最近触发
        return computeNextRunAt(task, nowMs, defaultZone)
    }

    /** 记录一次运行开始：写入进行中记录并把任务最近状态标为运行中。 */
    suspend fun recordRunStarted(run: ScheduledTaskRun) = writeMutex.withLock {
        dao.upsertRun(run.toEntity())
        val current = dao.getTask(run.taskId)?.toDomain() ?: return@withLock
        dao.upsertTask(
            current.copy(
                lastRunAt = run.startedAt,
                lastStatus = ScheduledTaskRunStatus.RUNNING,
                updatedAt = run.startedAt,
            ).toEntity()
        )
    }

    /**
     * 提交单次执行结果。
     *
     * 更新任务状态、推进下一次触发时间，并在连续失败达到阈值时自动停用；一次性任务在定时运行的终态后停用。
     * 返回更新后的任务快照与本次是否触发自动停用，任务已不存在时返回 null。
     */
    suspend fun recordRunFinished(
        run: ScheduledTaskRun,
        advanceSchedule: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        rescheduleAlarm: Boolean = true,
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): FinishedRunCommit? = writeMutex.withLock {
        // 运行摘要与任务最近摘要共用长度上限，避免通知与历史文案无限增长
        dao.upsertRun(run.copy(summary = run.summary.take(MAX_SUMMARY_CHARS)).toEntity())
        dao.trimRuns(run.taskId, keepCount = MAX_KEPT_RUNS)
        val current = dao.getTask(run.taskId)?.toDomain() ?: return@withLock null
        val nextFailures = when {
            run.status.isSuccess -> 0
            run.status.countsAsFailure -> current.consecutiveFailures + 1
            else -> current.consecutiveFailures
        }
        val autoDisabled = run.status.countsAsFailure &&
            current.enabled &&
            nextFailures >= ScheduledTask.MAX_CONSECUTIVE_FAILURES
        val autoDisableReason = if (autoDisabled) {
            texts.quantity(
                AiApiRes.plurals.ai_scheduled_auto_disabled_consecutive_failures,
                nextFailures,
                nextFailures,
            )
        } else if (run.status.isSuccess) {
            null
        } else {
            current.autoDisabledReason
        }
        val isOneShotFinished = advanceSchedule &&
            current.schedule.kind == ScheduledTaskTriggerKind.ONCE &&
            run.status != ScheduledTaskRunStatus.RUNNING
        val nextEnabled = when {
            autoDisabled -> false
            isOneShotFinished -> false
            else -> current.enabled
        }
        val nextRunAt = when {
            !nextEnabled -> null
            advanceSchedule -> computeNextRunAt(
                task = current,
                afterMs = maxOf(nowMs, run.scheduledForAt ?: nowMs),
                defaultZone = defaultZone,
                texts = texts,
            )
            else -> current.nextRunAt
        }
        val updatedTask = current.copy(
            enabled = nextEnabled,
            nextRunAt = nextRunAt,
            lastRunAt = run.finishedAt ?: nowMs,
            lastStatus = run.status,
            lastSummary = run.summary.take(MAX_SUMMARY_CHARS),
            consecutiveFailures = nextFailures,
            autoDisabledReason = autoDisableReason,
            updatedAt = nowMs,
        )
        dao.upsertTask(updatedTask.toEntity())
        if (rescheduleAlarm) alarmSync.get().syncNextAlarm(nowMs)
        FinishedRunCommit(task = updatedTask, autoDisabledNow = autoDisabled)
    }

    /** 过期运行记录收尾结果。 */
    data class FinishedRunCommit(
        val task: ScheduledTask,
        val autoDisabledNow: Boolean,
    )

    /**
     * 进程重启或系统时间、时区变化时清理残留的运行中状态，并按需重算已启用任务的下次触发点。
     */
    suspend fun reconcileAfterRestartOrClockChange(
        nowMs: Long = System.currentTimeMillis(),
        defaultZone: ZoneId = ZoneId.systemDefault(),
        recomputeAllSchedules: Boolean = false,
        rescheduleAlarm: Boolean = true,
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ) = writeMutex.withLock {
        val interruptedSummary = texts.get(AiApiRes.string.ai_scheduled_run_interrupted_process_exit)
        dao.runningRuns().forEach { entity ->
            dao.upsertRun(
                entity.copy(
                    status = ScheduledTaskRunStatus.FAILED.wireValue,
                    finishedAt = nowMs,
                    summary = entity.summary.ifBlank { interruptedSummary },
                )
            )
        }
        dao.allTasks().map { it.toDomain() }.forEach { task ->
            val wasRunning = task.lastStatus == ScheduledTaskRunStatus.RUNNING
            var updated = if (wasRunning) {
                task.copy(
                    lastStatus = ScheduledTaskRunStatus.FAILED,
                    lastSummary = task.lastSummary.ifBlank { interruptedSummary },
                    updatedAt = nowMs,
                )
            } else {
                task
            }
            if (updated.enabled) {
                val shouldRecompute = recomputeAllSchedules || updated.nextRunAt == null
                if (shouldRecompute) {
                    val recomputed = computeNextRunAt(updated, nowMs, defaultZone, texts)
                    updated = if (recomputed == null && updated.schedule.kind == ScheduledTaskTriggerKind.ONCE) {
                        updated.copy(enabled = false, nextRunAt = null, updatedAt = nowMs)
                    } else {
                        updated.copy(nextRunAt = recomputed, updatedAt = nowMs)
                    }
                }
            }
            if (updated != task) dao.upsertTask(updated.toEntity())
        }
        if (rescheduleAlarm) alarmSync.get().syncNextAlarm(nowMs)
    }

    private fun computeNextRunAt(
        task: ScheduledTask,
        afterMs: Long,
        defaultZone: ZoneId,
        texts: ScheduledTaskTexts = ScheduledTaskTexts.default(),
    ): Long? = ScheduledTaskScheduleCalculator.computeNextRunAt(
        schedule = task.schedule,
        afterMs = afterMs,
        quietHours = task.quietHours,
        defaultZone = defaultZone,
    )

    private fun ScheduledTaskEntity.toDomain(): ScheduledTask {
        val kind = ScheduledTaskTriggerKind.fromWireValue(triggerKind)
        val parsedSchedule = runCatching { json.decodeFromString<ScheduledTaskSchedule>(scheduleJson) }
            .getOrElse { ScheduledTaskSchedule(kind = kind) }
            .copy(kind = kind)
        val parsedQuietHours = runCatching { json.decodeFromString<ScheduledTaskQuietHours>(quietHoursJson) }
            .getOrElse { ScheduledTaskQuietHours() }
        val parsedCaps = runCatching { json.decodeFromString<ScheduledTaskCapabilities>(capabilitiesJson) }
            .getOrElse { ScheduledTaskCapabilities() }
        return ScheduledTask(
            id = id,
            name = name,
            prompt = prompt,
            enabled = enabled,
            schedule = parsedSchedule,
            misfirePolicy = ScheduledTaskMisfirePolicy.fromWireValue(misfirePolicy),
            misfireWindowMinutes = misfireWindowMinutes,
            quietHours = parsedQuietHours,
            deliveryMode = ScheduledTaskDeliveryMode.fromWireValue(deliveryMode),
            showRunningNotification = showRunningNotification,
            sessionMode = ScheduledTaskSessionMode.fromWireValue(sessionMode),
            dedicatedConversationKey = dedicatedConversationKey,
            modelId = modelId,
            reasoningEffort = reasoningEffort,
            capabilities = parsedCaps,
            timeoutSeconds = timeoutSeconds,
            memo = memo,
            memoUpdatedAt = memoUpdatedAt,
            nextRunAt = nextRunAt,
            lastRunAt = lastRunAt,
            lastStatus = lastStatus?.let(ScheduledTaskRunStatus::fromWireValue),
            lastSummary = lastSummary,
            consecutiveFailures = consecutiveFailures,
            autoDisabledReason = autoDisabledReason,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun ScheduledTask.toEntity(): ScheduledTaskEntity = ScheduledTaskEntity(
        id = id,
        name = name,
        prompt = prompt,
        enabled = enabled,
        triggerKind = schedule.kind.wireValue,
        scheduleJson = json.encodeToString(schedule),
        misfirePolicy = misfirePolicy.wireValue,
        misfireWindowMinutes = misfireWindowMinutes,
        quietHoursJson = json.encodeToString(quietHours),
        deliveryMode = deliveryMode.wireValue,
        showRunningNotification = showRunningNotification,
        sessionMode = sessionMode.wireValue,
        dedicatedConversationKey = dedicatedConversationKey,
        modelId = modelId,
        reasoningEffort = reasoningEffort,
        capabilitiesJson = json.encodeToString(capabilities),
        timeoutSeconds = timeoutSeconds,
        memo = memo,
        memoUpdatedAt = memoUpdatedAt,
        nextRunAt = nextRunAt,
        lastRunAt = lastRunAt,
        lastStatus = lastStatus?.wireValue,
        lastSummary = lastSummary,
        consecutiveFailures = consecutiveFailures,
        autoDisabledReason = autoDisabledReason,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun ScheduledTaskRunEntity.toDomain(): ScheduledTaskRun = ScheduledTaskRun(
        id = id,
        taskId = taskId,
        triggerSource = ScheduledTaskTriggerSource.fromWireValue(triggerSource),
        scheduledForAt = scheduledForAt,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = ScheduledTaskRunStatus.fromWireValue(status),
        summary = summary,
        notified = notified,
        archiveConversationKey = archiveConversationKey,
        modelLabel = modelLabel,
    )

    private fun ScheduledTaskRun.toEntity(): ScheduledTaskRunEntity = ScheduledTaskRunEntity(
        id = id,
        taskId = taskId,
        triggerSource = triggerSource.wireValue,
        scheduledForAt = scheduledForAt,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = status.wireValue,
        summary = summary,
        notified = notified,
        archiveConversationKey = archiveConversationKey,
        modelLabel = modelLabel,
    )

    private companion object {
        /** 单任务保留的运行记录条数。 */
        const val MAX_KEPT_RUNS = 100
        /** 最近摘要最大字符数。 */
        const val MAX_SUMMARY_CHARS = 300
        /** 认领排期时向前跳过的最大触发次数，覆盖 24 小时内的每分钟 Cron。 */
        const val MAX_CLAIM_LOOKAHEAD_STEPS = 2_000
    }
}
