package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskQuietHours
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After

/**
 * 定时任务运行编排测试。
 *
 * 使用真实仓库搭配内存数据访问对象、可编排引擎与记录型通知和平台副作用，
 * 覆盖手动试跑、到期执行、原子认领与长时运行、漏跑补跑与跳过、重叠去重、锁屏与租约拒绝、
 * 唤醒等待前台租约移交、交付模式、失败自动停用、超时、用户取消、清理与前台租约释放。
 */
class ScheduledTaskRunnerTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val dao = FakeScheduledTaskDao()
    private val alarm = FakeScheduledTaskAlarmSync()
    private val repository = ScheduledTaskRepository(dao, dagger.Lazy { alarm })
    private val engine = FakeScheduledEngine()
    private val archive = FakeScheduledArchive()
    private val notifier = FakeScheduledNotifier()
    private val effects = FakeScheduledEffects()
    private val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val runner = ScheduledTaskRunner(repository, engine, archive, notifier, effects, alarm, scope)

    private fun task(
        id: String = "task-1",
        enabled: Boolean = true,
        schedule: ScheduledTaskSchedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.DAILY, hour = 22, minute = 0),
        delivery: ScheduledTaskDeliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
        capabilities: ScheduledTaskCapabilities = ScheduledTaskCapabilities(),
        policy: ScheduledTaskMisfirePolicy = ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
        quiet: ScheduledTaskQuietHours = ScheduledTaskQuietHours(),
        timeoutSeconds: Int = 60,
    ) = ScheduledTask(
        id = id,
        name = "name-" + id,
        prompt = "prompt-" + id,
        enabled = enabled,
        schedule = schedule,
        deliveryMode = delivery,
        capabilities = capabilities,
        misfirePolicy = policy,
        quietHours = quiet,
        timeoutSeconds = timeoutSeconds,
    )

    private fun seed(task: ScheduledTask, nowMs: Long = System.currentTimeMillis()): ScheduledTask = runBlocking {
        repository.saveTask(task, nowMs, zone)
    }

    /** 直接在存储中把任务置为指定时刻到期，用于模拟漏跑或安静时段到期。 */
    private fun forceDue(taskId: String, nextRunAt: Long, quiet: ScheduledTaskQuietHours? = null) {
        val entity = dao.tasks.value.getValue(taskId)
        val updated = if (quiet == null) {
            entity.copy(enabled = true, nextRunAt = nextRunAt)
        } else {
            entity.copy(
                enabled = true,
                nextRunAt = nextRunAt,
                quietHoursJson = kotlinx.serialization.json.Json { encodeDefaults = true }
                    .encodeToString(ScheduledTaskQuietHours.serializer(), quiet),
            )
        }
        dao.tasks.value = dao.tasks.value + (taskId to updated)
    }

    private suspend fun awaitIdle(taskId: String = "task-1") {
        withTimeout(15_000) {
            while (runner.isTaskRunning(taskId)) delay(10)
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun requestRunNowReportsNotFoundAndCancelMissesWhenIdle() = runBlocking {
        assertEquals(ScheduledTaskManualTriggerResult.NotFound, runner.requestRunNow("missing"))
        assertFalse(runner.cancelRunningTask("missing"))
        assertFalse(runner.isTaskRunning("missing"))
        assertTrue(runner.activeTaskIds.value.isEmpty())
    }

    @Test
    fun manualRunExecutesNotifiesArchivesAndReleasesLease() = runBlocking {
        val saved = seed(task())
        assertEquals(ScheduledTaskManualTriggerResult.Started, runner.requestRunNow(saved.id))
        awaitIdle()
        assertEquals(1, engine.calls)
        val runs = repository.listRuns(saved.id)
        assertEquals(1, runs.size)
        val run = runs.single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertEquals(ScheduledTaskTriggerSource.MANUAL, run.triggerSource)
        assertNull(run.scheduledForAt)
        assertEquals("done", run.summary)
        assertEquals("fake/model", run.modelLabel)
        assertEquals("conv-" + run.id, run.archiveConversationKey)
        assertTrue(run.notified)
        assertEquals(listOf(saved.id to run.id), effects.acquired)
        assertEquals(listOf(saved.id to run.id), effects.released)
        assertEquals(listOf(run.id), notifier.cleared)
        assertEquals(1, notifier.results.size)
        assertEquals(run.summary, notifier.results.single().third)
        assertEquals(1, archive.opened.size)
        assertEquals("conv-" + run.id, archive.closed.single().conversationId)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, archive.closed.single().status)
        assertEquals("done", archive.closed.single().assistantText)
        assertTrue(runner.activeTaskIds.value.isEmpty())
        assertNull(ScheduledTaskRunContextHolder.current)
        assertTrue(alarm.calls.isNotEmpty())
        assertTrue(notifier.guiReady.isEmpty())
        assertTrue(notifier.failures.isEmpty())
        assertTrue(runner.activeTaskIds.value.isEmpty())
    }

    @Test
    fun alarmFiresDueDailyTaskAdvancesScheduleAndSyncsAlarm() = runBlocking {
        val saved = seed(task())
        val dueAt = saved.nextRunAt!!
        forceDue(saved.id, dueAt)
        val firedAt = dueAt + 500
        runner.onAlarmFired(firedAt)
        awaitIdle()
        assertEquals(1, engine.calls)
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskTriggerSource.SCHEDULE, run.triggerSource)
        assertEquals(dueAt, run.scheduledForAt)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertTrue(alarm.calls.contains(firedAt))
        val updated = repository.getTask(saved.id)!!
        assertEquals(ScheduledTaskRunStatus.DELIVERED, updated.lastStatus)
        assertEquals(dueAt + 86_400_000, updated.nextRunAt)
        assertEquals(0, updated.consecutiveFailures)
        assertEquals(listOf(updated.id to run.id), effects.acquired)
        assertEquals(listOf(updated.id to run.id), effects.released)
    }

    @Test
    fun misfireInsideWindowRunsCatchUpAndReschedulesFromPlannedTime() = runBlocking {
        val saved = seed(task())
        val scheduledAt = saved.nextRunAt!!
        val now = scheduledAt + 2 * 60 * 60_000
        forceDue(saved.id, scheduledAt)
        runner.onAlarmFired(now)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskTriggerSource.MISFIRE_CATCHUP, run.triggerSource)
        assertEquals(scheduledAt, run.scheduledForAt)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        // 下一次触发从计划时间而非补跑时刻推进，保持原有时刻
        assertEquals(scheduledAt + 86_400_000, repository.getTask(saved.id)!!.nextRunAt)
    }

    @Test
    fun misfirePolicySkipAndExpiredWindowOnlyRecordSkippedRuns() = runBlocking {
        val skipPolicy = seed(task(id = "skip", policy = ScheduledTaskMisfirePolicy.SKIP))
        val scheduledAt = skipPolicy.nextRunAt!!
        val now = scheduledAt + 10 * 60_000
        forceDue("skip", scheduledAt)
        runner.onAlarmFired(now)
        val skipped = repository.listRuns("skip").single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, skipped.status)
        assertEquals(ScheduledTaskRunStatus.SKIPPED.wireValue, skipped.status.wireValue)
        assertFalse(skipped.notified)
        assertEquals(scheduledAt, skipped.scheduledForAt)
        assertEquals(0, engine.calls)
        assertNotNull(repository.getTask("skip")!!.nextRunAt)
        // 下次触发按当前时间之后的 22:00 推进
        assertEquals(scheduledAt + 86_400_000, repository.getTask("skip")!!.nextRunAt)

        val expired = seed(task(id = "expired", timeoutSeconds = 60).copy(misfireWindowMinutes = 5))
        val expiredAt = expired.nextRunAt!!
        forceDue("expired", expiredAt)
        runner.onAlarmFired(expiredAt + 6 * 60_000)
        val expiredRun = repository.listRuns("expired").single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, expiredRun.status)
        assertEquals(0, engine.calls)
        assertTrue(notifier.results.isEmpty())
        assertTrue(notifier.failures.isEmpty())
        assertTrue(archive.opened.isEmpty())
    }

    @Test
    fun quietHoursSkipIsRecordedWithoutRunning() = runBlocking {
        val quiet = ScheduledTaskQuietHours(enabled = true, startHour = 21, startMinute = 0, endHour = 23, endMinute = 0)
        val saved = seed(task())
        val scheduledAt = saved.nextRunAt!!
        forceDue(saved.id, scheduledAt, quiet)
        runner.onAlarmFired(scheduledAt + 60_000)
        waitIdleAfterAlarm(saved.id)
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, run.status)
        assertTrue(run.summary.contains("免打扰"), run.summary)
        assertEquals(0, engine.calls)
        assertTrue(notifier.results.isEmpty())
        assertTrue(alarm.calls.isNotEmpty())
    }

    /** 到期处理在协程中启动执行后需等待活跃标记出现再等待其结束。 */
    private suspend fun waitIdleAfterAlarm(taskId: String) {
        withTimeout(15_000) {
            while (runner.isTaskRunning(taskId)) delay(10)
        }
    }

    @Test
    fun alarmWakeupWaitsForLeaseHandoffButNotForWholeRun() = runBlocking {
        val saved = seed(task())
        val dueAt = saved.nextRunAt!!
        forceDue(saved.id, dueAt)
        val acquireEntered = CompletableDeferred<Unit>()
        val leaseGate = CompletableDeferred<Unit>()
        effects.acquireHook = {
            acquireEntered.complete(Unit)
            leaseGate.await()
        }
        val engineEntered = CompletableDeferred<Unit>()
        val engineGate = CompletableDeferred<Unit>()
        engine.behavior = { _, _, _, _ ->
            engineEntered.complete(Unit)
            engineGate.await()
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "done", modelLabel = "m")
        }
        // 模拟广播接收器等待 onAlarmFired 完成
        val wakeup = async(kotlinx.coroutines.Dispatchers.Default) { runner.onAlarmFired(dueAt + 500) }
        withTimeout(5_000) { acquireEntered.await() }
        delay(100)
        // 前台租约尚未取得，唤醒调用方不能认为已移交完成
        assertFalse(wakeup.isCompleted)
        assertTrue(runner.isTaskRunning(saved.id))
        leaseGate.complete(Unit)
        // 租约取得且运行记录落库后返回；引擎仍被闸门挂起，说明未等待整个运行结束
        withTimeout(5_000) { wakeup.await() }
        withTimeout(5_000) { engineEntered.await() }
        assertFalse(engineGate.isCompleted)
        assertTrue(runner.isTaskRunning(saved.id))
        val running = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.RUNNING, running.status)
        assertEquals(1, engine.calls)
        engineGate.complete(Unit)
        awaitIdle()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, repository.listRuns(saved.id).single().status)
    }

    @Test
    fun longRunningIntervalTaskIsClaimedOnceAndKeepsNextRunPhase() = runBlocking {
        val saved = seed(task(id = "interval", schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.INTERVAL, intervalMinutes = 60)))
        val dueAt = saved.nextRunAt!!
        forceDue(saved.id, dueAt)
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        engine.behavior = { _, _, _, _ ->
            entered.complete(Unit)
            gate.await()
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "ok", modelLabel = "m")
        }
        val firedAt = dueAt + 500
        runner.onAlarmFired(firedAt)
        withTimeout(5_000) { entered.await() }
        // 认领后立即推进下一触发，并保持固定间隔的原相位
        assertEquals(dueAt + 60 * 60_000, repository.getTask(saved.id)!!.nextRunAt)
        // 引擎挂起超过 5 秒，期间系统按旧逻辑会重挂的主闹钟再次触发
        delay(5_100)
        runner.onAlarmFired(firedAt + 5_000)
        assertTrue(runner.isTaskRunning(saved.id))
        assertEquals(1, engine.calls)
        val duringRun = repository.listRuns(saved.id)
        assertEquals(1, duringRun.size)
        assertEquals(ScheduledTaskRunStatus.RUNNING, duringRun.single().status)
        assertEquals(0, repository.getTask(saved.id)!!.consecutiveFailures)
        gate.complete(Unit)
        awaitIdle(saved.id)
        val done = repository.getTask(saved.id)!!
        assertEquals(dueAt + 60 * 60_000, done.nextRunAt)
        assertEquals(0, done.consecutiveFailures)
        val runs = repository.listRuns(saved.id)
        assertEquals(1, runs.size)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, runs.single().status)
        assertEquals(dueAt, runs.single().scheduledForAt)
        assertEquals(1, engine.calls)
        assertTrue(notifier.failures.isEmpty())
        assertTrue(notifier.results.size == 1)
    }

    @Test
    fun scheduledFailuresKeepCountingAfterClaimAndAutoDisableAtThreshold() = runBlocking {
        val saved = seed(task(id = "failing"))
        val base = saved.nextRunAt!!
        engine.behavior = { _, _, _, _ ->
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.FAILED, message = "model error", modelLabel = "m")
        }
        for (index in 0 until ScheduledTask.MAX_CONSECUTIVE_FAILURES) {
            val dueAt = base + index * 86_400_000L
            forceDue(saved.id, dueAt)
            runner.onAlarmFired(dueAt + 500)
            awaitIdle(saved.id)
            val task = repository.getTask(saved.id)!!
            assertEquals(index + 1, task.consecutiveFailures)
            if (index < ScheduledTask.MAX_CONSECUTIVE_FAILURES - 1) {
                assertTrue(task.enabled)
                // 排期在认领时推进一次，结束时不会按完成时刻再次漂移
                assertEquals(dueAt + 86_400_000, task.nextRunAt)
            } else {
                assertFalse(task.enabled)
                assertNull(task.nextRunAt)
                assertNotNull(task.autoDisabledReason)
            }
        }
        assertEquals(ScheduledTask.MAX_CONSECUTIVE_FAILURES, engine.calls)
        val runs = repository.listRuns(saved.id)
        assertEquals(ScheduledTask.MAX_CONSECUTIVE_FAILURES, runs.size)
        assertTrue(runs.all { it.status == ScheduledTaskRunStatus.FAILED })
        assertTrue(runs.none { it.status == ScheduledTaskRunStatus.SKIPPED })
        val last = notifier.failures.last()
        assertTrue(last.third)
    }

    @Test
    fun oneTimeTaskIsConsumedOnClaimAndDoesNotRunAgain() = runBlocking {
        val schedule = ScheduledTaskSchedule(kind = ScheduledTaskTriggerKind.ONCE, triggerAtEpochMs = System.currentTimeMillis() + 3_600_000)
        val saved = seed(task(id = "once", schedule = schedule))
        val dueAt = saved.nextRunAt!!
        forceDue(saved.id, dueAt)
        runner.onAlarmFired(dueAt + 500)
        awaitIdle(saved.id)
        val done = repository.getTask(saved.id)!!
        assertFalse(done.enabled)
        assertNull(done.nextRunAt)
        val runs = repository.listRuns(saved.id)
        assertEquals(1, runs.size)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, runs.single().status)
        assertEquals(dueAt, runs.single().scheduledForAt)
        assertEquals(1, engine.calls)
        // 再次唤醒不会命中已消费的一次性任务，也不会追加虚假跳过
        runner.onAlarmFired(dueAt + 10_000)
        assertEquals(1, engine.calls)
        assertEquals(1, repository.listRuns(saved.id).size)
    }

    @Test
    fun deniedLeaseDuringAlarmReturnsAfterSkippedRunIsDurable() = runBlocking {
        val saved = seed(task())
        val dueAt = saved.nextRunAt!!
        forceDue(saved.id, dueAt)
        effects.leaseGranted = false
        val acquireEntered = CompletableDeferred<Unit>()
        val leaseGate = CompletableDeferred<Unit>()
        effects.acquireHook = {
            acquireEntered.complete(Unit)
            leaseGate.await()
        }
        val wakeup = async(kotlinx.coroutines.Dispatchers.Default) { runner.onAlarmFired(dueAt + 500) }
        withTimeout(5_000) { acquireEntered.await() }
        delay(100)
        assertFalse(wakeup.isCompleted)
        leaseGate.complete(Unit)
        withTimeout(5_000) { wakeup.await() }
        // 返回时失败跳过记录已经落库，且下一次触发仍为认领推进后的时刻
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, run.status)
        assertEquals(dueAt, run.scheduledForAt)
        assertEquals(0, engine.calls)
        assertEquals(dueAt + 86_400_000, repository.getTask(saved.id)!!.nextRunAt)
        awaitIdle()
        assertTrue(runner.activeTaskIds.value.isEmpty())
    }

    @Test
    fun manualRunIgnoresQuietHoursAndKeepsSchedule() = runBlocking {
        val quiet = ScheduledTaskQuietHours(enabled = true, startHour = 0, startMinute = 0, endHour = 23, endMinute = 59)
        val seedTime = System.currentTimeMillis()
        val saved = seed(task(quiet = quiet), seedTime)
        val planned = System.currentTimeMillis() + 3600_000
        forceDue(saved.id, planned, quiet)
        assertEquals(ScheduledTaskManualTriggerResult.Started, runner.requestRunNow(saved.id))
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskTriggerSource.MANUAL, run.triggerSource)
        assertNull(run.scheduledForAt)
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertEquals(planned, repository.getTask(saved.id)!!.nextRunAt)
        assertEquals(1, engine.calls)
    }

    @Test
    fun manualRunOverlappingWithActiveRunIsDeduplicated() = runBlocking {
        val saved = seed(task())
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        engine.behavior = { _, _, _, _ ->
            entered.complete(Unit)
            gate.await()
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "ok", modelLabel = "m")
        }
        assertEquals(ScheduledTaskManualTriggerResult.Started, runner.requestRunNow(saved.id))
        withTimeout(5_000) { entered.await() }
        assertTrue(runner.isTaskRunning(saved.id))
        assertEquals(setOf(saved.id), runner.activeTaskIds.value)
        assertEquals(ScheduledTaskManualTriggerResult.AlreadyRunning, runner.requestRunNow(saved.id))
        val dueAt = System.currentTimeMillis() - 1000
        forceDue(saved.id, dueAt)
        runner.onAlarmFired(System.currentTimeMillis())
        delay(200)
        assertEquals(1, engine.calls)
        val skipped = repository.listRuns(saved.id).first { it.status == ScheduledTaskRunStatus.SKIPPED }
        assertTrue(skipped.summary.contains("重叠") || skipped.summary.contains("previous run"), skipped.summary)
        assertEquals(dueAt, skipped.scheduledForAt)
        val advanced = repository.getTask(saved.id)!!
        assertNotNull(advanced.nextRunAt)
        assertTrue(advanced.nextRunAt!! > System.currentTimeMillis())
        gate.complete(Unit)
        awaitIdle()
        assertTrue(repository.listRuns(saved.id).any { it.status == ScheduledTaskRunStatus.DELIVERED })
        assertFalse(runner.isTaskRunning(saved.id))
    }

    @Test
    fun lockedDeviceDeferredGuiTaskNotifiesReminderAndSkipsExecution() = runBlocking {
        val saved = seed(task(capabilities = ScheduledTaskCapabilities(guiTools = true), delivery = ScheduledTaskDeliveryMode.ALWAYS))
        val scheduledAt = saved.nextRunAt!!
        forceDue(saved.id, scheduledAt)
        effects.locked = true
        runner.onAlarmFired(scheduledAt + 500)
        awaitAfterStart(saved.id)
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, run.status)
        assertTrue(run.summary.contains("锁屏"), run.summary)
        assertTrue(run.notified)
        assertEquals(1, notifier.guiReady.size)
        assertEquals(saved.id, notifier.guiReady.single().first.id)
        assertEquals(0, engine.calls)
        assertTrue(effects.acquired.isEmpty())
        assertTrue(archive.opened.isEmpty())
        assertNotNull(repository.getTask(saved.id)!!.nextRunAt)
        Unit
    }

    /** 等待一次可能很快结束的跳过流程完成。 */
    private suspend fun awaitAfterStart(taskId: String) {
        withTimeout(5_000) {
            while (runner.isTaskRunning(taskId)) delay(5)
        }
        delay(50)
    }

    @Test
    fun deniedLeaseRecordsSkippedRunWithoutEngineOrArchive() = runBlocking {
        val saved = seed(task())
        val planned = saved.nextRunAt
        effects.leaseGranted = false
        assertEquals(ScheduledTaskManualTriggerResult.Started, runner.requestRunNow(saved.id))
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.SKIPPED, run.status)
        assertTrue(run.summary.contains("前台执行服务"), run.summary)
        assertFalse(run.notified)
        assertEquals(0, engine.calls)
        assertTrue(archive.opened.isEmpty())
        assertTrue(notifier.results.isEmpty())
        assertEquals(planned, repository.getTask(saved.id)!!.nextRunAt)
        assertTrue(effects.acquired.isEmpty())
        assertTrue(effects.released.isNotEmpty())
    }

    @Test
    fun alwaysDeliveryNotifiesWithFullTextAndArchives() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ALWAYS))
        engine.behavior = { _, _, _, _ ->
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "**结论**：一切正常", modelLabel = "provider/model")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertTrue(run.summary.contains("结论"), run.summary)
        assertTrue(run.summary.contains("一切正常"), run.summary)
        assertFalse(run.summary.contains("**"), run.summary)
        assertTrue(run.notified)
        assertEquals("provider/model", run.modelLabel)
        val result = notifier.results.single()
        assertEquals(run.summary, result.third)
        val closed = archive.closed.single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, closed.status)
        assertEquals("**结论**：一切正常", closed.assistantText)
        assertEquals(run.summary, closed.summary)
        assertTrue(notifier.failures.isEmpty())
    }

    @Test
    fun onChangedReportNoChangeStaysSilentButArchives() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ON_CHANGE))
        engine.behavior = { _, context, _, _ ->
            ScheduledTaskRunReportRegistry.record(
                context.runId,
                ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, "与上次相同，无需提醒"),
            )
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "页面仍无更新", modelLabel = "m")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, run.status)
        assertEquals("与上次相同，无需提醒", run.summary)
        assertFalse(run.notified)
        assertTrue(notifier.results.isEmpty())
        assertTrue(notifier.failures.isEmpty())
        val closed = archive.closed.single()
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, closed.status)
        assertEquals("页面仍无更新", closed.assistantText)
        assertEquals("与上次相同，无需提醒", closed.summary)
    }

    @Test
    fun onChangedReportDeliverNotifiesWithReportSummary() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ON_CHANGE))
        engine.behavior = { _, context, _, _ ->
            ScheduledTaskRunReportRegistry.record(context.runId, ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, "降价 30 元"))
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "**降价提醒**\n\n当前价格 169 元，比上次低 30 元。", modelLabel = "m")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertEquals("降价 30 元", run.summary)
        assertTrue(run.notified)
        assertEquals("降价 30 元", notifier.results.single().third)
        assertEquals("**降价提醒**\n\n当前价格 169 元，比上次低 30 元。", archive.closed.single().assistantText)
    }

    @Test
    fun onChangedWithoutReportDefaultsToDeliveredUsingSummarizedOutput() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ON_CHANGE))
        val longOutput = "\n# 标题\n\n" + "重点内容 ".repeat(80)
        engine.behavior = { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = longOutput, modelLabel = "m") }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertTrue(run.notified)
        assertTrue(run.summary.length in 1..220, "summary length=" + run.summary.length)
        assertTrue(!run.summary.contains("#"), run.summary)
        assertTrue(!run.summary.contains("\n"), run.summary)
        assertEquals(longOutput, archive.closed.single().assistantText)
    }

    @Test
    fun silentDeliveryArchivesWithoutResultNotification() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.SILENT))
        engine.behavior = { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "后台整理完成", modelLabel = "m") }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, run.status)
        assertEquals("后台整理完成", run.summary)
        assertFalse(run.notified)
        assertTrue(notifier.results.isEmpty())
        assertTrue(notifier.failures.isEmpty())
        val closed = archive.closed.single()
        assertEquals(ScheduledTaskRunStatus.NO_CHANGE, closed.status)
        assertEquals("后台整理完成", closed.assistantText)
        assertFalse(effects.acquired.isEmpty())
    }

    @Test
    fun failedEngineOutcomeNotifiesFailureAndDoesNotAutoDisableUntilThreshold() = runBlocking {
        val saved = seed(task())
        engine.behavior = { _, _, _, _ ->
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.FAILED, content = "partial", message = "模型返回错误 " + "E".repeat(400), modelLabel = "m")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.FAILED, run.status)
        assertEquals(300, run.summary.length)
        assertTrue(run.notified)
        val failure = notifier.failures.single()
        assertFalse(failure.third)
        assertEquals(run.summary, failure.second)
        assertTrue(notifier.results.isEmpty())
        assertTrue(archive.opened.isNotEmpty())
        val closed = archive.closed.single()
        assertEquals(ScheduledTaskRunStatus.FAILED, closed.status)
        val task = repository.getTask(saved.id)!!
        assertTrue(task.enabled)
        assertEquals(1, task.consecutiveFailures)
        assertEquals(ScheduledTaskRunStatus.FAILED, task.lastStatus)
    }

    @Test
    fun engineExceptionIsRecordedAsFailedRun() = runBlocking {
        val saved = seed(task())
        engine.behavior = { _, _, _, _ -> throw IllegalStateException("engine blew up") }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.FAILED, run.status)
        assertEquals("engine blew up", run.summary)
        assertTrue(run.notified)
        assertEquals(1, repository.getTask(saved.id)!!.consecutiveFailures)
        assertTrue(runner.activeTaskIds.value.isEmpty())
    }

    @Test
    fun fifthFailureAutoDisablesAndSendsAutoDisabledAlert() = runBlocking {
        val saved = seed(task())
        val entity = dao.tasks.value.getValue(saved.id)
        dao.tasks.value = dao.tasks.value + (saved.id to entity.copy(consecutiveFailures = 4))
        engine.behavior = { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.FAILED, message = "still failing", modelLabel = "m") }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.FAILED, run.status)
        val failure = notifier.failures.single()
        assertTrue(failure.third)
        val task = repository.getTask(saved.id)!!
        assertFalse(task.enabled)
        assertEquals(5, task.consecutiveFailures)
        assertNotNull(task.autoDisabledReason)
        assertEquals(task.autoDisabledReason, failure.second)
        assertNull(task.nextRunAt)
        assertTrue(run.notified)
        assertEquals(ScheduledTaskRunStatus.FAILED, archive.closed.single().status)
    }

    @Test
    fun timeoutStopsEngineAndRecordsTimeoutAlert() = runBlocking {
        val saved = seed(task(timeoutSeconds = 30))
        // 存储层允许的最短超时为 30 秒，这里直接写入 1 秒以缩短测试等待
        dao.tasks.value = dao.tasks.value + (saved.id to dao.tasks.value.getValue(saved.id).copy(timeoutSeconds = 1))
        engine.behavior = { _, _, _, _ ->
            awaitCancellation()
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.TIMEOUT, run.status)
        assertTrue(run.summary.contains("1"), run.summary)
        assertTrue(run.notified)
        val failure = notifier.failures.single()
        assertFalse(failure.third)
        assertEquals(ScheduledTaskRunStatus.TIMEOUT, archive.closed.single().status)
        assertTrue(runner.activeTaskIds.value.isEmpty())
        assertTrue(effects.released.any { it.second == run.id })
    }

    @Test
    fun cancelRunningTaskRecordsCancelledWithoutNotifications() = runBlocking {
        val saved = seed(task())
        val entered = CompletableDeferred<ScheduledTaskRunControl>()
        engine.behavior = { _, _, _, control ->
            entered.complete(control)
            awaitCancellation()
        }
        assertEquals(ScheduledTaskManualTriggerResult.Started, runner.requestRunNow(saved.id))
        withTimeout(5_000) { entered.await() }
        assertTrue(runner.isTaskRunning(saved.id))
        assertTrue(runner.cancelRunningTask(saved.id))
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.CANCELLED, run.status)
        assertTrue(run.summary.contains("停止"), run.summary)
        assertFalse(run.notified)
        assertTrue(notifier.results.isEmpty())
        assertTrue(notifier.failures.isEmpty())
        val closed = archive.closed.single()
        assertEquals(ScheduledTaskRunStatus.CANCELLED, closed.status)
        assertEquals(run.summary, closed.summary)
        val task = repository.getTask(saved.id)!!
        assertEquals(ScheduledTaskRunStatus.CANCELLED, task.lastStatus)
        assertEquals(0, task.consecutiveFailures)
        assertTrue(task.enabled)
        assertTrue(runner.activeTaskIds.value.isEmpty())
        assertTrue(effects.released.any { it.second == run.id })
        assertTrue(notifier.cleared.contains(run.id))
        assertNull(ScheduledTaskRunContextHolder.current)
    }

    @Test
    fun archiveOpenFailureStillCompletesRunAndNotifies() = runBlocking {
        val saved = seed(task())
        archive.failOpen = true
        engine.behavior = { _, _, _, _ -> ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "完成", modelLabel = "m") }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.DELIVERED, run.status)
        assertNull(run.archiveConversationKey)
        assertTrue(run.notified)
        assertTrue(archive.opened.isEmpty())
        assertTrue(archive.closed.isEmpty())
        assertEquals(1, notifier.results.size)
        assertTrue(notifier.cleared.contains(run.id))
        assertTrue(effects.released.any { it.second == run.id })
    }

    @Test
    fun engineReceivesRunContextMemoAndArchiveHistoryAndCleanupClearsState() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ON_CHANGE).copy(memo = "上次检查到 20:00"))
        archive.history = listOf(
            com.joker.defthand.feature.ai.api.model.agent.ConversationMessage(role = "user", content = "旧问题"),
            com.joker.defthand.feature.ai.api.model.agent.ConversationMessage(role = "assistant", content = "旧回答"),
        )
        var capturedContext: ScheduledTaskRunContext? = null
        var capturedHistory: List<com.joker.defthand.feature.ai.api.model.agent.ConversationMessage> = emptyList()
        var capturedControl: ScheduledTaskRunControl? = null
        var holderDuringRun: ScheduledTaskRunContext? = null
        engine.behavior = { _, context, history, control ->
            capturedContext = context
            capturedHistory = history
            capturedControl = control
            holderDuringRun = ScheduledTaskRunContextHolder.current
            ScheduledTaskRunReportRegistry.record(context.runId, ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.DELIVER, "有新结果"))
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "正文", modelLabel = "m")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        val context = capturedContext!!
        assertEquals(saved.id, context.taskId)
        assertEquals(saved.name, context.taskName)
        assertEquals(run.id, context.runId)
        assertEquals(ScheduledTaskTriggerSource.MANUAL, context.triggerSource)
        assertEquals(ScheduledTaskDeliveryMode.ON_CHANGE, context.deliveryMode)
        assertEquals("上次检查到 20:00", context.memo)
        assertNull(context.scheduledForAt)
        assertTrue(context.startedAt > 0)
        assertEquals(context, holderDuringRun)
        assertEquals(2, capturedHistory.size)
        assertEquals("旧回答", capturedHistory[1].content)
        val control = capturedControl!!
        assertFalse(control.isCancelled)
        assertFalse(control.isPaused)
        assertFalse(control.isAwaitingApproval)
        assertFalse(control.hasPendingSteering)
        control.pause()
        control.resume()
        assertFalse(control.isPaused)
        assertFalse(control.steer("ignore"))
        assertFalse(control.resolveApproval("r", com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision.Approve))
        assertNull(ScheduledTaskRunContextHolder.current)
        assertNull(ScheduledTaskRunReportRegistry.consume(run.id))
        assertTrue(runner.activeTaskIds.value.isEmpty())
        val guidance = context.buildSystemGuidance(zone)
        assertTrue(guidance.contains("上次检查到 20:00"))
        assertTrue(guidance.contains("仅发现变化时通知"))
        assertTrue(guidance.contains("手动"))
        assertTrue(guidance.contains("未启用应用界面"))
    }

    @Test
    fun alertFailureLeavesRunUnnotifiedAndOnChangedNoReportDoesNotReadConsumedReport() = runBlocking {
        val saved = seed(task(delivery = ScheduledTaskDeliveryMode.ALWAYS))
        notifier.alertDelivered = false
        engine.behavior = { _, context, _, _ ->
            // 另一运行的报告不会串入本次运行
            ScheduledTaskRunReportRegistry.record("other-run", ScheduledTaskReportedOutcome(ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, "other"))
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.FAILED, message = "bad", modelLabel = "m")
        }
        runner.requestRunNow(saved.id)
        awaitIdle()
        val run = repository.listRuns(saved.id).single()
        assertEquals(ScheduledTaskRunStatus.FAILED, run.status)
        assertFalse(run.notified)
        assertEquals("bad", notifier.failures.single().second)
        // 无关运行的登记不被消费
        assertNotNull(ScheduledTaskRunReportRegistry.consume("other-run"))
        Unit
    }
}