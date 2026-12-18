package com.joker.defthand.feature.ai.api.repository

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
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 定时任务仓库测试。
 *
 * 使用内存数据访问对象与记录型闹钟对账实现，验证排期归一化、运行推进、失败自动停用、
 * 重启对账、历史裁剪、JSON 与枚举容错等持久化语义。
 */
class ScheduledTaskRepositoryTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val dao = MemoryScheduledTaskDao()
    private val alarm = RecordingAlarmSync()
    private val repository = ScheduledTaskRepository(dao, dagger.Lazy { alarm })

    /** 固定时刻：2026-12-18 09:00 上海时间。 */
    private val now = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

    /** 测试文案：不同标识返回各自前缀，便于核对自动停用文案来源。 */
    private object Texts : ScheduledTaskTexts {
        override fun get(id: Int, vararg args: Any): String = "get:" + args.joinToString(",") { it.toString() }

        override fun quantity(id: Int, quantity: Int, vararg args: Any): String = "qty:" + quantity
    }

    private fun baseTask(
        id: String = "",
        name: String = "  晚间简报  ",
        prompt: String = "  整理今天的重要信息  ",
        schedule: ScheduledTaskSchedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0),
        enabled: Boolean = true,
    ) = ScheduledTask(
        id = id,
        name = name,
        prompt = prompt,
        enabled = enabled,
        schedule = schedule,
        deliveryMode = ScheduledTaskDeliveryMode.ON_CHANGE,
        sessionMode = ScheduledTaskSessionMode.ISOLATED,
        timeoutSeconds = 300,
        misfireWindowMinutes = 180,
    )

    private fun ScheduledTask.toStoredEntity(): ScheduledTaskEntity = ScheduledTaskEntity(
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

    @Test
    fun saveTaskGeneratesIdTrimsFieldsAndClampsLimits() = runBlocking {
        val preview = baseTask(name = "A".repeat(120), prompt = "B".repeat(9000)).copy(
            id = "   ",
            timeoutSeconds = 1,
            misfireWindowMinutes = 1,
            memo = "C".repeat(17_000),
        )
        val saved = repository.saveTask(preview, now, zone)
        assertTrue(saved.id.isNotBlank())
        assertEquals(80, saved.name.length)
        assertEquals(8000, saved.prompt.length)
        assertEquals(30, saved.timeoutSeconds)
        assertEquals(5, saved.misfireWindowMinutes)
        assertEquals(16_000, saved.memo.length)
        assertEquals(now, saved.createdAt)
        assertEquals(now, saved.updatedAt)
        assertTrue(saved.enabled)
        assertNotNull(saved.nextRunAt)
        assertEquals(listOf(now), alarm.calls)
        val stored = dao.tasks.value[saved.id]
        assertNotNull(stored)
        assertEquals(ScheduledTaskTriggerKind.DAILY.wireValue, stored.triggerKind)
    }

    @Test
    fun saveTaskKeepsExistingCreatedAtAndDedicatedKeyOnlyWhenDedicated() = runBlocking {
        val first = repository.saveTask(
            baseTask(id = "task-1").copy(
                sessionMode = ScheduledTaskSessionMode.DEDICATED,
                dedicatedConversationKey = "conv-old",
                createdAt = now - 10_000,
            ),
            now,
            zone,
        )
        assertEquals("conv-old", first.dedicatedConversationKey)
        assertEquals(now - 10_000, first.createdAt)
        val preserved = repository.saveTask(
            first.copy(name = "重命名", dedicatedConversationKey = null, createdAt = now + 5000),
            now + 1000,
            zone,
        )
        assertEquals("conv-old", preserved.dedicatedConversationKey)
        assertEquals(now + 1000, preserved.updatedAt)
        assertEquals(now - 10_000, preserved.createdAt)
        val replaced = repository.saveTask(preserved.copy(dedicatedConversationKey = "conv-new"), now + 2000, zone)
        assertEquals("conv-new", replaced.dedicatedConversationKey)
        val isolated = repository.saveTask(replaced.copy(sessionMode = ScheduledTaskSessionMode.ISOLATED), now + 3000, zone)
        assertNull(isolated.dedicatedConversationKey)
        val isolatedAgain = repository.saveTask(isolated.copy(dedicatedConversationKey = "conv-fake"), now + 4000, zone)
        assertNull(isolatedAgain.dedicatedConversationKey)
        // 空白键不视为有效会话标识，保留空值
        val blank = repository.saveTask(
            baseTask(id = "task-2").copy(sessionMode = ScheduledTaskSessionMode.DEDICATED, dedicatedConversationKey = "   "),
            now,
            zone,
        )
        assertNull(blank.dedicatedConversationKey)
    }

    @Test
    fun disabledTaskHasNoNextRunAndOneTimeTaskPastBecomesDisabled() = runBlocking {
        val disabled = repository.saveTask(baseTask().copy(enabled = false, consecutiveFailures = 2), now, zone)
        assertFalse(disabled.enabled)
        assertNull(disabled.nextRunAt)
        assertEquals(2, disabled.consecutiveFailures)
        val future = now + 3600_000
        val onceFuture = repository.saveTask(
            baseTask(schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = future)),
            now,
            zone,
        )
        assertTrue(onceFuture.enabled)
        assertEquals(future, onceFuture.nextRunAt)
        val oncePast = repository.saveTask(
            baseTask(schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now - 1)),
            now,
            zone,
        )
        assertFalse(oncePast.enabled)
        assertNull(oncePast.nextRunAt)
        val onceAtNow = repository.saveTask(
            baseTask(schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now)),
            now,
            zone,
        )
        assertFalse(onceAtNow.enabled)
    }

    @Test
    fun setEnabledTogglesScheduleAndResetsFailuresOnEnable() = runBlocking {
        val saved = repository.saveTask(baseTask(id = "t"), now, zone)
        val disabled = repository.setEnabled("t", false, now + 1000, zone)
        assertNotNull(disabled)
        assertFalse(disabled.enabled)
        assertNull(disabled.nextRunAt)
        dao.tasks.value = dao.tasks.value + (
            "t" to dao.tasks.value.getValue("t").copy(
                consecutiveFailures = 4,
                autoDisabledReason = "old-reason",
            )
        )
        val enabled = repository.setEnabled("t", true, now + 2000, zone)
        assertNotNull(enabled)
        assertTrue(enabled.enabled)
        assertEquals(0, enabled.consecutiveFailures)
        assertNull(enabled.autoDisabledReason)
        assertNotNull(enabled.nextRunAt)
        assertTrue(enabled.nextRunAt!! > now + 2000)
        assertNull(repository.setEnabled("missing", true, now, zone))
        assertEquals(saved.id, enabled.id)
    }

    @Test
    fun updateMemoTrimsClampsAndReportsMissingTask() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        assertTrue(repository.updateMemo("t", "  cursor=3  ", now + 5000))
        val stored = repository.getTask("t")!!
        assertEquals("cursor=3", stored.memo)
        assertEquals(now + 5000, stored.memoUpdatedAt)
        assertEquals(now + 5000, stored.updatedAt)
        assertEquals(0, stored.consecutiveFailures)
        assertTrue(repository.updateMemo("t", "x".repeat(20_000), now + 6000))
        assertEquals(16_000, repository.getTask("t")!!.memo.length)
        assertFalse(repository.updateMemo("missing", "x", now))
    }

    @Test
    fun recordRunStartedMarksTaskRunning() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        val run = ScheduledTaskRun(
            id = "run-1",
            taskId = "t",
            triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
            scheduledForAt = now,
            startedAt = now + 10,
            status = ScheduledTaskRunStatus.RUNNING,
            archiveConversationKey = "conv-1",
        )
        repository.recordRunStarted(run)
        val task = repository.getTask("t")!!
        assertEquals(ScheduledTaskRunStatus.RUNNING, task.lastStatus)
        assertEquals(now + 10, task.lastRunAt)
        assertEquals(ScheduledTaskRunStatus.RUNNING, repository.getRun("run-1")!!.status)
        assertEquals("conv-1", repository.getRun("run-1")!!.archiveConversationKey)
    }

    private fun finishedRun(
        taskId: String = "t",
        id: String = "run-" + System.nanoTime(),
        status: ScheduledTaskRunStatus,
        summary: String = "summary",
        scheduledForAt: Long? = now,
    ) = ScheduledTaskRun(
        id = id,
        taskId = taskId,
        triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
        scheduledForAt = scheduledForAt,
        startedAt = now,
        finishedAt = now + 2000,
        status = status,
        summary = summary,
    )

    @Test
    fun successfulRunResetsFailuresAndTruncatesSummary() = runBlocking {
        repository.saveTask(
            baseTask(id = "t").copy(consecutiveFailures = 3, autoDisabledReason = "stale"),
            now,
            zone,
        )
        val longSummary = "S".repeat(400)
        val commit = repository.recordRunFinished(
            finishedRun(status = ScheduledTaskRunStatus.DELIVERED, summary = longSummary),
            advanceSchedule = true,
            nowMs = now + 2000,
            defaultZone = zone,
            texts = Texts,
        )
        assertNotNull(commit)
        assertFalse(commit.autoDisabledNow)
        val task = commit.task
        assertEquals(0, task.consecutiveFailures)
        assertNull(task.autoDisabledReason)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, task.lastStatus)
        assertEquals(300, task.lastSummary.length)
        assertEquals(300, repository.getRun(repository.listRuns("t").first().id)!!.summary.length)
        assertNull(repository.recordRunFinished(finishedRun(taskId = "missing", status = ScheduledTaskRunStatus.DELIVERED), true, now, zone, false, Texts))
    }

    @Test
    fun failuresAccumulateAndAutoDisableAtThresholdWithText() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        for (index in 1..4) {
            val commit = repository.recordRunFinished(
                finishedRun(id = "fail-$index", status = if (index % 2 == 0) ScheduledTaskRunStatus.TIMEOUT else ScheduledTaskRunStatus.FAILED),
                advanceSchedule = true,
                nowMs = now + index * 1000L,
                defaultZone = zone,
                rescheduleAlarm = false,
                texts = Texts,
            )!!
            assertFalse(commit.autoDisabledNow)
            assertEquals(index, commit.task.consecutiveFailures)
            assertTrue(commit.task.enabled)
            assertNotNull(commit.task.nextRunAt)
            assertNull(commit.task.autoDisabledReason)
        }
        // 跳过与取消不计入连续失败
        for (status in listOf(ScheduledTaskRunStatus.SKIPPED, ScheduledTaskRunStatus.CANCELLED)) {
            val commit = repository.recordRunFinished(
                finishedRun(id = "non-failure-" + status.wireValue, status = status),
                advanceSchedule = true,
                nowMs = now + 5000,
                defaultZone = zone,
                texts = Texts,
            )!!
            assertEquals(4, commit.task.consecutiveFailures)
            assertTrue(commit.task.enabled)
        }
        val fifth = repository.recordRunFinished(
            finishedRun(id = "fail-5", status = ScheduledTaskRunStatus.FAILED),
            advanceSchedule = true,
            nowMs = now + 6000,
            defaultZone = zone,
            texts = Texts,
        )!!
        assertTrue(fifth.autoDisabledNow)
        assertFalse(fifth.task.enabled)
        assertNull(fifth.task.nextRunAt)
        assertEquals(5, fifth.task.consecutiveFailures)
        assertEquals("qty:5", fifth.task.autoDisabledReason)
        assertEquals(ScheduledTaskRunStatus.FAILED, fifth.task.lastStatus)
        // 自动停用后的下一条失败不再重复触发自动停用
        val after = repository.recordRunFinished(
            finishedRun(id = "fail-6", status = ScheduledTaskRunStatus.FAILED),
            advanceSchedule = true,
            nowMs = now + 7000,
            defaultZone = zone,
            texts = Texts,
        )!!
        assertFalse(after.autoDisabledNow)
        assertFalse(after.task.enabled)
        assertEquals(6, after.task.consecutiveFailures)
    }

    @Test
    fun oneTimeTaskDisablesAfterScheduledFinishButManualRunKeepsSchedule() = runBlocking {
        val onceSchedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now + 60_000)
        repository.saveTask(baseTask(id = "once", schedule = onceSchedule), now, zone)
        val manual = repository.recordRunFinished(
            finishedRun(id = "manual", taskId = "once", status = ScheduledTaskRunStatus.DELIVERED, scheduledForAt = null),
            advanceSchedule = false,
            nowMs = now + 1000,
            defaultZone = zone,
            texts = Texts,
        )!!
        assertTrue(manual.task.enabled)
        assertEquals(now + 60_000, manual.task.nextRunAt)
        val scheduled = repository.recordRunFinished(
            finishedRun(id = "scheduled", taskId = "once", status = ScheduledTaskRunStatus.DELIVERED, scheduledForAt = now + 60_000),
            advanceSchedule = true,
            nowMs = now + 62_000,
            defaultZone = zone,
            texts = Texts,
        )!!
        assertFalse(scheduled.task.enabled)
        assertNull(scheduled.task.nextRunAt)
        assertNull(scheduled.task.autoDisabledReason)
    }

    @Test
    fun advancingScheduleUsesLaterOfNowAndScheduledTime() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        // 计划时间早于当前时间，下一次触发从当前时间之后计算
        val catchUp = repository.recordRunFinished(
            finishedRun(id = "late", status = ScheduledTaskRunStatus.DELIVERED, scheduledForAt = now - 86_400_000),
            advanceSchedule = true,
            nowMs = now + 60_000,
            defaultZone = zone,
            rescheduleAlarm = false,
            texts = Texts,
        )!!
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 18, 22, 0, 0, 0, zone).toInstant().toEpochMilli(),
            catchUp.task.nextRunAt,
        )
        // 计划时间晚于当前时间，下一次触发从计划时间之后计算，避免回到同一天较早时刻
        val early = repository.recordRunFinished(
            finishedRun(id = "early", status = ScheduledTaskRunStatus.DELIVERED, scheduledForAt = now + 86_400_000),
            advanceSchedule = true,
            nowMs = now + 10,
            defaultZone = zone,
            rescheduleAlarm = false,
            texts = Texts,
        )!!
        val nextLocal = java.time.Instant.ofEpochMilli(early.task.nextRunAt!!).atZone(zone)
        assertEquals(19, nextLocal.dayOfMonth)
        assertEquals(22, nextLocal.hour)
        val manual = repository.recordRunFinished(
            finishedRun(id = "manual2", status = ScheduledTaskRunStatus.NO_CHANGE, scheduledForAt = null),
            advanceSchedule = false,
            nowMs = now + 20,
            defaultZone = zone,
            rescheduleAlarm = false,
            texts = Texts,
        )!!
        assertEquals(early.task.nextRunAt, manual.task.nextRunAt)
    }

    @Test
    fun claimDueTaskAtomicallyAdvancesRecurringScheduleAndConsumesOnce() = runBlocking {
        val intervalSchedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 60)
        val saved = repository.saveTask(baseTask(id = "interval", schedule = intervalSchedule), now, zone)
        val dueAt = saved.nextRunAt!!
        val firedAt = dueAt + 500
        val claimed = repository.claimDueTask("interval", scheduledForAt = dueAt, nowMs = firedAt, defaultZone = zone)
        assertNotNull(claimed)
        assertTrue(claimed.enabled)
        // 认领立即把下次触发推进一个间隔，保持原相位
        assertEquals(dueAt + 60 * 60_000, claimed.nextRunAt)
        assertTrue(alarm.calls.last() == now)
        // 同一触发时刻不能被再次认领；未来时刻也不能提前认领
        assertNull(repository.claimDueTask("interval", scheduledForAt = dueAt, nowMs = firedAt, defaultZone = zone))
        assertNull(repository.claimDueTask("interval", scheduledForAt = claimed.nextRunAt!!, nowMs = firedAt, defaultZone = zone))
        assertNull(repository.claimDueTask("missing", scheduledForAt = dueAt, nowMs = firedAt, defaultZone = zone))

        // 长时间补跑跳过多段已过去的触发，下一触发仍落在原节拍上
        repository.saveTask(baseTask(id = "phase", schedule = intervalSchedule), now, zone)
        val phaseDue = repository.getTask("phase")!!.nextRunAt!!
        val lateNow = phaseDue + 150 * 60_000 + 17
        val phaseClaim = repository.claimDueTask("phase", scheduledForAt = phaseDue, nowMs = lateNow, defaultZone = zone)
        assertEquals(phaseDue + 180 * 60_000, phaseClaim!!.nextRunAt)

        val onceSchedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now + 120_000)
        val once = repository.saveTask(baseTask(id = "once", schedule = onceSchedule), now, zone)
        val onceDue = once.nextRunAt!!
        val onceClaim = repository.claimDueTask("once", scheduledForAt = onceDue, nowMs = onceDue + 10, defaultZone = zone)
        assertNotNull(onceClaim)
        assertFalse(onceClaim.enabled)
        assertNull(onceClaim.nextRunAt)
        assertNull(repository.claimDueTask("once", scheduledForAt = onceDue, nowMs = onceDue + 20, defaultZone = zone))

        // 停用任务不被认领
        repository.saveTask(baseTask(id = "disabled", schedule = intervalSchedule, enabled = false), now, zone)
        dao.upsertTask(dao.tasks.value.getValue("disabled").copy(nextRunAt = dueAt))
        assertNull(repository.claimDueTask("disabled", scheduledForAt = dueAt, nowMs = firedAt, defaultZone = zone))
    }

    @Test
    fun historyIsTrimmedToLatestHundredRecords() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        for (index in 0 until 110) {
            dao.upsertRun(
                finishedRun(id = "old-" + index.toString().padStart(3, '0'), status = ScheduledTaskRunStatus.DELIVERED, summary = "old").copy(
                    startedAt = now - 100_000 + index,
                    finishedAt = now - 100_000 + index + 10,
                ).toEntity()
            )
        }
        repository.recordRunFinished(
            finishedRun(id = "newest", status = ScheduledTaskRunStatus.DELIVERED, summary = "new"),
            advanceSchedule = true,
            nowMs = now + 1000,
            defaultZone = zone,
            rescheduleAlarm = false,
            texts = Texts,
        )
        val runs = repository.listRuns("t", limit = 500)
        assertEquals(100, runs.size)
        assertEquals("newest", runs.first().id)
        assertFalse(runs.any { it.id == "old-000" })
        assertEquals(100, dao.runs.value.size)
    }

    @Test
    fun notifiedFlagAndDedicatedConversationKeyArePersisted() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        dao.upsertRun(finishedRun(id = "r1", status = ScheduledTaskRunStatus.DELIVERED).toEntity())
        repository.markRunNotified("r1", true)
        assertTrue(repository.getRun("r1")!!.notified)
        repository.markRunNotified("r1", false)
        assertFalse(repository.getRun("r1")!!.notified)
        repository.updateDedicatedConversationKey("t", "conv-99", now + 777)
        assertEquals("conv-99", repository.getTask("t")!!.dedicatedConversationKey)
        assertEquals(now + 777, repository.getTask("t")!!.updatedAt)
    }

    @Test
    fun deleteRemovesTaskRunsAndResyncsAlarm() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        repository.saveTask(baseTask(id = "other"), now, zone)
        dao.upsertRun(finishedRun(id = "r1", status = ScheduledTaskRunStatus.DELIVERED).toEntity())
        alarm.calls.clear()
        repository.deleteTask("t", now + 500)
        assertNull(repository.getTask("t"))
        assertNull(repository.getRun("r1"))
        assertNotNull(repository.getTask("other"))
        assertEquals(listOf(now + 500), alarm.calls)
    }

    @Test
    fun reconcileCleansInterruptedRunsAndRecomputesSchedules() = runBlocking {
        repository.saveTask(baseTask(id = "daily"), now, zone)
        val staleTask = baseTask(id = "stale", schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 60))
        dao.upsertTask(
            staleTask.copy(
                enabled = true,
                nextRunAt = null,
                lastStatus = ScheduledTaskRunStatus.RUNNING,
                lastSummary = "",
                lastRunAt = now,
            ).toStoredEntity()
        )
        val withSchedule = baseTask(id = "scheduled", schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 8, minute = 0))
        dao.upsertTask(withSchedule.copy(enabled = true, nextRunAt = now - 1000).toStoredEntity())
        dao.upsertRun(finishedRun(id = "interrupted", taskId = "daily", status = ScheduledTaskRunStatus.RUNNING, summary = "").toEntity())
        dao.upsertRun(finishedRun(id = "interrupted-with-summary", taskId = "daily", status = ScheduledTaskRunStatus.RUNNING, summary = "partial").toEntity())
        dao.upsertRun(finishedRun(id = "done", taskId = "daily", status = ScheduledTaskRunStatus.DELIVERED, summary = "ok").toEntity())
        alarm.calls.clear()
        repository.reconcileAfterRestartOrClockChange(
            nowMs = now + 5000,
            defaultZone = zone,
            recomputeAllSchedules = false,
            rescheduleAlarm = true,
            texts = Texts,
        )
        assertEquals(listOf(now + 5000), alarm.calls)
        val interrupted = repository.getRun("interrupted")!!
        assertEquals(ScheduledTaskRunStatus.FAILED, interrupted.status)
        assertEquals(now + 5000, interrupted.finishedAt)
        assertEquals("get:", interrupted.summary)
        val partial = repository.getRun("interrupted-with-summary")!!
        assertEquals(ScheduledTaskRunStatus.FAILED, partial.status)
        assertEquals("partial", partial.summary)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, repository.getRun("done")!!.status)
        val stale = repository.getTask("stale")!!
        assertEquals(ScheduledTaskRunStatus.FAILED, stale.lastStatus)
        assertEquals("get:", stale.lastSummary)
        assertEquals(now + 5000, stale.updatedAt)
        assertNotNull(stale.nextRunAt)
        // 已有下次触发的任务在非全量重算时保持不变
        assertEquals(now - 1000, repository.getTask("scheduled")!!.nextRunAt)
        // 全量重算时按当前时刻重新计算
        repository.reconcileAfterRestartOrClockChange(
            nowMs = now + 60_000,
            defaultZone = zone,
            recomputeAllSchedules = true,
            rescheduleAlarm = false,
            texts = Texts,
        )
        val recomputed = repository.getTask("scheduled")!!
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 19, 8, 0, 0, 0, zone).toInstant().toEpochMilli(),
            recomputed.nextRunAt,
        )
    }

    @Test
    fun reconcileDisablesExpiredOneTimeTaskWithoutRecompute() = runBlocking {
        val once = baseTask(id = "once", schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = now - 1))
        dao.upsertTask(once.copy(enabled = true, nextRunAt = now - 1).toStoredEntity())
        repository.reconcileAfterRestartOrClockChange(
            nowMs = now,
            defaultZone = zone,
            recomputeAllSchedules = false,
            rescheduleAlarm = false,
            texts = Texts,
        )
        // 未触发全量重算且已有 nextRunAt，任务保持原样等待到期唤醒
        assertTrue(repository.getTask("once")!!.enabled)
        assertEquals(now - 1, repository.getTask("once")!!.nextRunAt)
        repository.reconcileAfterRestartOrClockChange(
            nowMs = now,
            defaultZone = zone,
            recomputeAllSchedules = true,
            rescheduleAlarm = false,
            texts = Texts,
        )
        val reconciled = repository.getTask("once")!!
        assertFalse(reconciled.enabled)
        assertNull(reconciled.nextRunAt)
        assertNotNull(dao.tasks.value["once"]!!.triggerKind)
        Unit
    }

    @Test
    fun corruptedJsonAndUnknownWireValuesFallBackToDefaults() = runBlocking {
        val stored = baseTask(id = "bad", enabled = true).copy(
            schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.WEEKLY, hour = 10, minute = 15),
            deliveryMode = ScheduledTaskDeliveryMode.SILENT,
            sessionMode = ScheduledTaskSessionMode.DEDICATED,
            misfirePolicy = ScheduledTaskMisfirePolicy.SKIP,
            lastStatus = ScheduledTaskRunStatus.TIMEOUT,
        ).toStoredEntity()
        dao.tasks.value = mapOf(
            "bad" to stored.copy(
                triggerKind = "unknown-kind",
                scheduleJson = "{not-json",
                quietHoursJson = "not-json",
                capabilitiesJson = "not-json",
                deliveryMode = "unknown-delivery",
                misfirePolicy = "unknown-misfire",
                sessionMode = "unknown-session",
                lastStatus = "mystery-status",
            ),
            "partial" to stored.copy(
                id = "partial",
                triggerKind = ScheduledTaskTriggerKind.CRON.wireValue,
                scheduleJson = "{\"cronExpression\":\"0 9 * * *\",\"unknownField\":1}",
                quietHoursJson = "{\"enabled\":true,\"unknown\":2}",
                capabilitiesJson = "{\"browserTools\":false}",
            ),
        )
        val bad = repository.getTask("bad")!!
        assertEquals(ScheduledTaskTriggerKind.DAILY, bad.schedule.kind)
        assertEquals(9, bad.schedule.hour)
        assertEquals(0, bad.schedule.minute)
        assertEquals(ScheduledTaskQuietHours(), bad.quietHours)
        assertEquals(ScheduledTaskCapabilities(), bad.capabilities)
        assertEquals(ScheduledTaskDeliveryMode.ALWAYS, bad.deliveryMode)
        assertEquals(ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW, bad.misfirePolicy)
        assertEquals(ScheduledTaskSessionMode.ISOLATED, bad.sessionMode)
        assertEquals(ScheduledTaskRunStatus.FAILED, bad.lastStatus)
        val partial = repository.getTask("partial")!!
        assertEquals(ScheduledTaskTriggerKind.CRON, partial.schedule.kind)
        assertEquals("0 9 * * *", partial.schedule.cronExpression)
        assertTrue(partial.quietHours.enabled)
        assertFalse(partial.capabilities.browserTools)
        assertTrue(partial.capabilities.terminalTools)
        val observed = repository.observeTasks().first()
        assertEquals(setOf("bad", "partial"), observed.map { it.id }.toSet())
        dao.upsertRun(finishedRun(id = "weird", status = ScheduledTaskRunStatus.DELIVERED).toEntity().copy(status = "exploded", triggerSource = "weird"))
        val weird = repository.getRun("weird")!!
        assertEquals(ScheduledTaskRunStatus.FAILED, weird.status)
        assertEquals(ScheduledTaskTriggerSource.SCHEDULE, weird.triggerSource)
        assertEquals(ScheduledTaskRunStatus.RUNNING, ScheduledTaskRunStatus.fromWireValue("running"))
        assertEquals(ScheduledTaskTriggerSource.MANUAL, ScheduledTaskTriggerSource.fromWireValue("manual"))
        assertEquals(ScheduledTaskTriggerKind.CRON, ScheduledTaskTriggerKind.fromWireValue("cron"))
        assertEquals(ScheduledTaskDeliveryMode.ON_CHANGE, ScheduledTaskDeliveryMode.fromWireValue("on_change"))
        assertEquals(ScheduledTaskSessionMode.DEDICATED, ScheduledTaskSessionMode.fromWireValue("dedicated"))
        assertEquals(ScheduledTaskMisfirePolicy.SKIP, ScheduledTaskMisfirePolicy.fromWireValue("skip"))
    }

    @Test
    fun observeTaskEmitsNullAfterDeletion() = runBlocking {
        repository.saveTask(baseTask(id = "t"), now, zone)
        assertNotNull(repository.observeTask("t").first())
        repository.deleteTask("t", now, rescheduleAlarm = false)
        assertNull(repository.observeTask("t").first())
        assertTrue(repository.observeRuns("t").first().isEmpty())
        assertTrue(repository.dueTasks(now + 86_400_000).none { it.id == "t" })
    }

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

    /** 记录闹钟对账时刻的假实现。 */
    private class RecordingAlarmSync : ScheduledTaskAlarmSync {
        val calls = mutableListOf<Long>()

        override suspend fun syncNextAlarm(nowMs: Long) {
            calls += nowMs
        }
    }

    /** 内存数据访问对象。 */
    private class MemoryScheduledTaskDao : ScheduledTaskDao {
        val tasks = MutableStateFlow<Map<String, ScheduledTaskEntity>>(emptyMap())
        val runs = MutableStateFlow<Map<String, ScheduledTaskRunEntity>>(emptyMap())

        override fun observeTasks(): Flow<List<ScheduledTaskEntity>> = tasks.map { ordered(it.values) }

        override fun observeTask(taskId: String): Flow<ScheduledTaskEntity?> = tasks.map { it[taskId] }

        override suspend fun allTasks(): List<ScheduledTaskEntity> = ordered(tasks.value.values)

        override suspend fun getTask(taskId: String): ScheduledTaskEntity? = tasks.value[taskId]

        override suspend fun nextEnabledTask(): ScheduledTaskEntity? =
            tasks.value.values.filter { it.enabled && it.nextRunAt != null }.minByOrNull { it.nextRunAt!! }

        override suspend fun dueTasks(nowMs: Long): List<ScheduledTaskEntity> =
            tasks.value.values.filter { it.enabled && it.nextRunAt != null && it.nextRunAt <= nowMs }.sortedBy { it.nextRunAt }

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

        override suspend fun runningRuns(): List<ScheduledTaskRunEntity> =
            runs.value.values.filter { it.status == ScheduledTaskRunStatus.RUNNING.wireValue }

        override suspend fun upsertRun(entity: ScheduledTaskRunEntity) {
            runs.value = runs.value + (entity.id to entity)
        }

        override suspend fun trimRuns(taskId: String, keepCount: Int) {
            val keep = runs.value.values.filter { it.taskId == taskId }
                .sortedByDescending { it.startedAt }.take(keepCount).map { it.id }.toSet()
            runs.value = runs.value.filter { (id, run) -> run.taskId != taskId || id in keep }
        }

        private fun ordered(list: Collection<ScheduledTaskEntity>): List<ScheduledTaskEntity> =
            list.sortedWith(
                compareByDescending<ScheduledTaskEntity> { it.enabled }
                    .thenBy { it.nextRunAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.updatedAt },
            )
    }
}