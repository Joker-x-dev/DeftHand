package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.database.dao.ScheduledTaskDao
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskEntity
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskRunEntity
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * 定时任务测试用内存数据访问对象。
 *
 * 仅实现仓库依赖的读写语义，排序与筛选在内存中完成，避免依赖 Room 与 Android 运行时。
 */
internal class FakeScheduledTaskDao : ScheduledTaskDao {
    /** 任务表内容。 */
    val tasks = MutableStateFlow<Map<String, ScheduledTaskEntity>>(emptyMap())

    /** 运行记录表内容。 */
    val runs = MutableStateFlow<Map<String, ScheduledTaskRunEntity>>(emptyMap())

    override fun observeTasks(): Flow<List<ScheduledTaskEntity>> = tasks.map { ordered(it.values.toList()) }

    override fun observeTask(taskId: String): Flow<ScheduledTaskEntity?> = tasks.map { it[taskId] }

    override suspend fun allTasks(): List<ScheduledTaskEntity> = ordered(tasks.value.values.toList())

    override suspend fun getTask(taskId: String): ScheduledTaskEntity? = tasks.value[taskId]

    override suspend fun nextEnabledTask(): ScheduledTaskEntity? =
        tasks.value.values.filter { it.enabled && it.nextRunAt != null }.minByOrNull { it.nextRunAt!! }

    override suspend fun dueTasks(nowMs: Long): List<ScheduledTaskEntity> =
        tasks.value.values.filter { task ->
            val next = task.nextRunAt
            task.enabled && next != null && next <= nowMs
        }.sortedBy { it.nextRunAt }

    override suspend fun upsertTask(entity: ScheduledTaskEntity) {
        tasks.value = tasks.value + (entity.id to entity)
    }

    override suspend fun updateMemo(taskId: String, memo: String, updatedAt: Long) {
        val current = tasks.value[taskId] ?: return
        tasks.value = tasks.value + (taskId to current.copy(memo = memo, memoUpdatedAt = updatedAt, updatedAt = updatedAt))
    }

    override suspend fun updateDedicatedConversationKey(taskId: String, conversationKey: String, updatedAt: Long) {
        val current = tasks.value[taskId] ?: return
        tasks.value = tasks.value + (taskId to current.copy(dedicatedConversationKey = conversationKey, updatedAt = updatedAt))
    }

    override suspend fun updateRunNotified(runId: String, notified: Boolean) {
        val current = runs.value[runId] ?: return
        runs.value = runs.value + (runId to current.copy(notified = notified))
    }

    override suspend fun deleteTask(taskId: String) {
        tasks.value = tasks.value - taskId
        runs.value = runs.value.filterValues { it.taskId != taskId }
    }

    override fun observeRuns(taskId: String, limit: Int): Flow<List<ScheduledTaskRunEntity>> =
        runs.map { map -> map.values.filter { it.taskId == taskId }.sortedByDescending { it.startedAt }.take(limit) }

    override suspend fun listRuns(taskId: String, limit: Int): List<ScheduledTaskRunEntity> =
        runs.value.values.filter { it.taskId == taskId }.sortedByDescending { it.startedAt }.take(limit)

    override suspend fun getRun(runId: String): ScheduledTaskRunEntity? = runs.value[runId]

    override suspend fun runningRuns(): List<ScheduledTaskRunEntity> = runs.value.values.filter { it.status == "running" }

    override suspend fun upsertRun(entity: ScheduledTaskRunEntity) {
        runs.value = runs.value + (entity.id to entity)
    }

    override suspend fun trimRuns(taskId: String, keepCount: Int) {
        val keep = runs.value.values.filter { it.taskId == taskId }.sortedByDescending { it.startedAt }.take(keepCount).map { it.id }.toSet()
        runs.value = runs.value.filter { (id, run) -> run.taskId != taskId || id in keep }
    }

    private fun ordered(list: List<ScheduledTaskEntity>): List<ScheduledTaskEntity> =
        list.sortedWith(
            compareByDescending<ScheduledTaskEntity> { it.enabled }
                .thenBy { it.nextRunAt ?: Long.MAX_VALUE }
                .thenByDescending { it.updatedAt },
        )
}

/** 记录对账时刻的闹钟假实现。 */
internal class FakeScheduledTaskAlarmSync : ScheduledTaskAlarmSync {
    /** 每次对账收到的当前时刻。 */
    val calls = mutableListOf<Long>()

    override suspend fun syncNextAlarm(nowMs: Long) {
        calls += nowMs
    }
}

/** 记录通知与状态清理调用的通知假实现。 */
internal class FakeScheduledNotifier : ScheduledTaskNotifier {
    /** 成功通知留痕。 */
    val results = mutableListOf<Triple<ScheduledTask, ScheduledTaskRun, String>>()

    /** 失败或自动停用通知留痕。 */
    val failures = mutableListOf<Triple<ScheduledTask, String, Boolean>>()

    /** 锁屏 GUI 待执行提醒留痕。 */
    val guiReady = mutableListOf<Pair<ScheduledTask, String>>()

    /** 清理过进度通知的运行标识。 */
    val cleared = mutableListOf<String>()

    /** 常规通知是否送达成功。 */
    var resultDelivered: Boolean = true

    /** 告警通知是否送达成功。 */
    var alertDelivered: Boolean = true

    override fun notifyResult(task: ScheduledTask, run: ScheduledTaskRun, summary: String): Boolean {
        results += Triple(task, run, summary)
        return resultDelivered
    }

    override fun notifyFailureOrAutoDisabled(task: ScheduledTask, reason: String, autoDisabled: Boolean): Boolean {
        failures += Triple(task, reason, autoDisabled)
        return alertDelivered
    }

    override fun notifyGuiReadyForUser(task: ScheduledTask, reason: String): Boolean {
        guiReady += task to reason
        return true
    }

    override fun clearProgress(runId: String) {
        cleared += runId
    }
}

/** 可切换锁屏与租约结果的平台副作用假实现。 */
internal class FakeScheduledEffects : ScheduledTaskPlatformEffects {
    /** 当前是否锁屏。 */
    var locked: Boolean = false

    /** 是否允许取得前台租约。 */
    var leaseGranted: Boolean = true

    /** 取得租约的任务与运行标识。 */
    val acquired = mutableListOf<Pair<String, String>>()

    /** 释放租约的任务与运行标识。 */
    val released = mutableListOf<Pair<String, String>>()

    /** 取得租约前的挂起钩子，用于模拟前台服务启动耗时与移交时序。 */
    var acquireHook: (suspend () -> Unit)? = null

    override fun isDeviceLocked(): Boolean = locked

    override suspend fun acquireRunLease(task: ScheduledTask, runId: String, startedAt: Long): Boolean {
        acquireHook?.invoke()
        if (!leaseGranted) return false
        acquired += task.id to runId
        return true
    }

    override suspend fun releaseRunLease(task: ScheduledTask, runId: String) {
        released += task.id to runId
    }
}

/** 记录归档调用的假实现。 */
internal class FakeScheduledArchive : ScheduledTaskArchive {
    /** 打开过的任务标识。 */
    val opened = mutableListOf<String>()

    /** 关闭时的任务、状态、正文与摘要。 */
    val closed = mutableListOf<ClosedCall>()

    /** 打开时返回的历史消息。 */
    var history: List<ConversationMessage> = emptyList()

    /** 打开是否抛出异常。 */
    var failOpen: Boolean = false

    /** 一次关闭调用参数。 */
    data class ClosedCall(
        val conversationId: String,
        val taskId: String,
        val status: ScheduledTaskRunStatus,
        val assistantText: String,
        val summary: String,
    )

    override suspend fun open(task: ScheduledTask, runId: String, startedAt: Long): ScheduledTaskArchiveSession {
        if (failOpen) error("open failed")
        opened += task.id
        return ScheduledTaskArchiveSession(conversationId = "conv-" + runId, history = history)
    }

    override suspend fun close(
        session: ScheduledTaskArchiveSession,
        task: ScheduledTask,
        status: ScheduledTaskRunStatus,
        assistantText: String,
        summary: String,
    ) {
        closed += ClosedCall(session.conversationId, task.id, status, assistantText, summary)
    }
}

/** 可编排返回值的引擎假实现。 */
internal class FakeScheduledEngine : ScheduledTaskEngine {
    /** 每个任务的执行函数。 */
    var behavior: suspend (ScheduledTask, ScheduledTaskRunContext, List<ConversationMessage>, ScheduledTaskRunControl) -> ScheduledTaskEngineOutcome =
        { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "done", modelLabel = "fake/model") }

    /** 收到引擎调用时触发的回调。 */
    var onRun: (suspend (ScheduledTask) -> Unit)? = null

    /** 调用计数。 */
    var calls: Int = 0

    override suspend fun run(
        task: ScheduledTask,
        context: ScheduledTaskRunContext,
        history: List<ConversationMessage>,
        control: ScheduledTaskRunControl,
    ): ScheduledTaskEngineOutcome {
        calls++
        onRun?.invoke(task)
        return behavior(task, context, history, control)
    }
}