package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskCapabilities
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledArchive
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledEffects
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledEngine
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledNotifier
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledTaskAlarmSync
import com.joker.defthand.feature.ai.impl.runtime.scheduler.FakeScheduledTaskDao
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskEngineOutcome
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskEngineStatus
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunContext
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunContextHolder
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunReportRegistry
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 定时任务相关工具执行器测试。
 *
 * 覆盖管理工具的查看、创建、更新、删除、立即试跑及参数校验，
 * 以及运行内记事本与交付上报工具的运行上下文约束和登记行为。
 */
class ScheduledTaskToolHandlersTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val dao = FakeScheduledTaskDao()
    private val alarm = FakeScheduledTaskAlarmSync()
    private val repository = ScheduledTaskRepository(dao, dagger.Lazy { alarm })
    private val engine = FakeScheduledEngine()
    private val archive = FakeScheduledArchive()
    private val notifier = FakeScheduledNotifier()
    private val effects = FakeScheduledEffects()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runner = ScheduledTaskRunner(repository, engine, archive, notifier, effects, alarm, scope)
    private val handler = ScheduledTasksToolHandler(
        repository = repository,
        runner = runner,
        nowMs = { now },
        defaultZone = { zone },
    )

    @AfterTest
    fun tearDown() {
        ScheduledTaskRunContextHolder.set(null)
        scope.cancel()
    }

    private val ok get() = "ok"
    private fun AgentToolOutcome.bool(key: String): Boolean = payload.getValue(key).jsonPrimitive.boolean
    private fun AgentToolOutcome.text(key: String): String = payload.getValue(key).jsonPrimitive.content
    private fun AgentToolOutcome.int(key: String): Int = payload.getValue(key).jsonPrimitive.int

    private fun call(arguments: ScheduledTasksArguments): AgentToolOutcome = runBlocking { handler.invoke(arguments) }

    private fun seedTask(id: String = "t1"): ScheduledTask = runBlocking {
        repository.saveTask(
            ScheduledTask(
                id = id,
                name = "已有任务",
                prompt = "已有指令",
                schedule = com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSchedule(
                    kind = ScheduledTaskTriggerKind.DAILY,
                    hour = 8,
                    minute = 15,
                ),
                deliveryMode = ScheduledTaskDeliveryMode.ON_CHANGE,
                sessionMode = ScheduledTaskSessionMode.DEDICATED,
                showRunningNotification = true,
                timeoutSeconds = 120,
                memo = "旧记事本",
                capabilities = ScheduledTaskCapabilities(guiTools = true),
            ),
            now,
            zone,
        )
    }

    @Test
    fun listReturnsEmptyArrayWhenNoTasks() = runBlocking {
        val outcome = call(ScheduledTasksArguments(action = "list"))
        assertTrue(outcome.bool(ok))
        assertEquals(0, outcome.payload.getValue("tasks").let { it as kotlinx.serialization.json.JsonArray }.size)
        val invalid = call(ScheduledTasksArguments(action = "explode"))
        assertFalse(invalid.bool(ok))
        assertEquals("INVALID_ARGUMENTS", invalid.text("code"))
        val blank = call(ScheduledTasksArguments())
        assertFalse(blank.bool(ok))
        assertEquals("INVALID_ARGUMENTS", blank.text("code"))
    }

    @Test
    fun listSummarizesAllTasksForModel() = runBlocking {
        seedTask()
        val outcome = call(ScheduledTasksArguments(action = "list"))
        assertTrue(outcome.bool(ok))
        val task = (outcome.payload.getValue("tasks") as kotlinx.serialization.json.JsonArray).single().jsonObject
        assertEquals("t1", task.getValue("id").jsonPrimitive.content)
        assertEquals("已有任务", task.getValue("name").jsonPrimitive.content)
        assertTrue(task.getValue("enabled").jsonPrimitive.boolean)
        assertEquals("daily", task.getValue("trigger_kind").jsonPrimitive.content)
        assertTrue(task.getValue("schedule").jsonPrimitive.content.contains("08:15"))
        assertEquals("on_change", task.getValue("delivery_mode").jsonPrimitive.content)
        assertEquals("dedicated", task.getValue("session_mode").jsonPrimitive.content)
        assertFalse(task.getValue("running").jsonPrimitive.boolean)
        assertEquals("", task.getValue("last_status").jsonPrimitive.content)
        assertEquals("", task.getValue("auto_disabled_reason").jsonPrimitive.content)
        assertTrue(task.getValue("has_memo").jsonPrimitive.boolean)
        assertEquals(repository.getTask("t1")!!.nextRunAt.toString(), task.getValue("next_run_at").jsonPrimitive.content)
        assertTrue(task.getValue("next_run").jsonPrimitive.content.isNotBlank())
    }

    @Test
    fun createDailyAppliesDefaultsAndExplicitOptions() = runBlocking {
        val outcome = call(
            ScheduledTasksArguments(
                action = "create",
                name = "  晨间摘要  ",
                prompt = "  生成摘要  ",
                triggerKind = "DAILY",
                hour = 7,
                minute = 30,
                deliveryMode = "on_change",
                sessionMode = "dedicated",
                showRunningNotification = true,
                enabled = false,
                allowGui = true,
                timeoutSeconds = 90,
            ),
        )
        assertTrue(outcome.bool(ok), outcome.payload.toString())
        val summary = outcome.payload.getValue("task").jsonObject
        assertEquals("晨间摘要", summary.getValue("name").jsonPrimitive.content)
        assertEquals("daily", summary.getValue("trigger_kind").jsonPrimitive.content)
        assertTrue(summary.getValue("schedule").jsonPrimitive.content.contains("07:30"))
        assertFalse(summary.getValue("enabled").jsonPrimitive.boolean)
        assertEquals("on_change", summary.getValue("delivery_mode").jsonPrimitive.content)
        assertEquals("dedicated", summary.getValue("session_mode").jsonPrimitive.content)
        assertTrue(summary.getValue("show_running_notification").jsonPrimitive.boolean)
        assertEquals(90, summary.getValue("timeout_seconds").jsonPrimitive.int)
        assertTrue(summary.getValue("allow_gui").jsonPrimitive.boolean)
        val saved = repository.getTask(summary.getValue("id").jsonPrimitive.content)!!
        assertEquals("生成摘要", saved.prompt)
        assertEquals(ScheduledTaskDeliveryMode.ON_CHANGE, saved.deliveryMode)
        assertEquals(ScheduledTaskSessionMode.DEDICATED, saved.sessionMode)
        assertTrue(saved.showRunningNotification)
        assertTrue(saved.capabilities.guiTools)
        assertTrue(saved.capabilities.browserTools)
        assertTrue(saved.capabilities.terminalTools)
        assertFalse(saved.capabilities.deviceActionTools)
        assertEquals(90, saved.timeoutSeconds)
        assertEquals(now, saved.createdAt)
    }

    @Test
    fun createMinimalUsesDefaultScheduleAndOptions() = runBlocking {
        val outcome = call(ScheduledTasksArguments(action = "create", name = "默认任务", prompt = "默认指令"))
        assertTrue(outcome.bool(ok), outcome.payload.toString())
        val saved = repository.allTasks().single()
        assertEquals(ScheduledTaskTriggerKind.DAILY, saved.schedule.kind)
        assertEquals(9, saved.schedule.hour)
        assertEquals(0, saved.schedule.minute)
        assertEquals(ScheduledTaskDeliveryMode.ALWAYS, saved.deliveryMode)
        assertEquals(ScheduledTaskSessionMode.ISOLATED, saved.sessionMode)
        assertFalse(saved.showRunningNotification)
        assertEquals(300, saved.timeoutSeconds)
        assertFalse(saved.capabilities.guiTools)
        assertTrue(saved.enabled)
        assertNotNull(saved.nextRunAt)
        Unit
    }

    @Test
    fun createSupportsOnceIntervalCronWeeklyWeekdays() = runBlocking {
        val once = call(ScheduledTasksArguments(action = "create", name = "一次", prompt = "p", triggerKind = "once", delayMinutes = 45))
        assertTrue(once.bool(ok), once.payload.toString())
        val onceTask = repository.allTasks().first { it.name == "一次" }
        assertEquals(ScheduledTaskTriggerKind.ONCE, onceTask.schedule.kind)
        assertEquals(now + 45 * 60_000L, onceTask.schedule.triggerAtEpochMs)
        assertEquals(now + 45 * 60_000L, onceTask.nextRunAt)

        val onceAt = call(ScheduledTasksArguments(action = "create", name = "定时", prompt = "p", triggerKind = "once", triggerAt = "2026-12-24 08:30"))
        assertTrue(onceAt.bool(ok), onceAt.payload.toString())
        val onceAtTask = repository.allTasks().first { it.name == "定时" }
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 24, 8, 30, 0, 0, zone).toInstant().toEpochMilli(),
            onceAtTask.schedule.triggerAtEpochMs,
        )

        val interval = call(ScheduledTasksArguments(action = "create", name = "间隔", prompt = "p", triggerKind = "interval", intervalMinutes = 240))
        assertTrue(interval.bool(ok), interval.payload.toString())
        assertEquals(240, repository.allTasks().first { it.name == "间隔" }.schedule.intervalMinutes)

        val cron = call(ScheduledTasksArguments(action = "create", name = "表达式", prompt = "p", triggerKind = "cron", cron = "0 9 * * 1-5"))
        assertTrue(cron.bool(ok), cron.payload.toString())
        assertEquals("0 9 * * 1-5", repository.allTasks().first { it.name == "表达式" }.schedule.cronExpression)
        assertEquals(ScheduledTaskTriggerKind.CRON, repository.allTasks().first { it.name == "表达式" }.schedule.kind)

        val weekly = call(
            ScheduledTasksArguments(action = "create", name = "每周", prompt = "p", triggerKind = "weekly", hour = 10, minute = 5, daysOfWeek = listOf(1, 3, 5)),
        )
        assertTrue(weekly.bool(ok), weekly.payload.toString())
        assertEquals(setOf(1, 3, 5), repository.allTasks().first { it.name == "每周" }.schedule.daysOfWeek)
        assertEquals(10, repository.allTasks().first { it.name == "每周" }.schedule.hour)

        val weekdays = call(ScheduledTasksArguments(action = "create", name = "工作日", prompt = "p", triggerKind = "weekdays", hour = 8, minute = 0))
        assertTrue(weekdays.bool(ok), weekdays.payload.toString())
        assertEquals(ScheduledTaskTriggerKind.WEEKDAYS, repository.allTasks().first { it.name == "工作日" }.schedule.kind)
    }

    @Test
    fun createRejectsInvalidArgumentsAndSchedule() = runBlocking {
        fun fails(args: ScheduledTasksArguments, code: String = "INVALID_ARGUMENTS") {
            val outcome = call(args)
            assertFalse(outcome.bool(ok), outcome.payload.toString())
            assertEquals(code, outcome.text("code"), outcome.payload.toString())
        }
        fails(ScheduledTasksArguments(action = "create", prompt = "p"))
        fails(ScheduledTasksArguments(action = "create", name = "n"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "yearly"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", deliveryMode = "email"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", sessionMode = "group"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "once", triggerAt = "not a date"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "once", triggerAt = "2020-01-01 00:00"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "interval", intervalMinutes = 4))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "weekly", daysOfWeek = listOf(8)))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "weekly", daysOfWeek = listOf(1, 2, 3, 4, 5), hour = 25))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "cron", cron = "bad"))
        fails(ScheduledTasksArguments(action = "create", name = "n", prompt = "p", triggerKind = "cron", cron = "0 9 31 2 *"))
        assertTrue(repository.allTasks().isEmpty())
    }

    @Test
    fun updateChangesOnlyProvidedFieldsAndPreservesOthers() = runBlocking {
        seedTask()
        val before = repository.getTask("t1")!!
        val outcome = call(
            ScheduledTasksArguments(
                action = "update",
                taskId = "t1",
                name = "  新名称  ",
                hour = 9,
                minute = 45,
                allowGui = false,
            ),
        )
        assertTrue(outcome.bool(ok), outcome.payload.toString())
        val after = repository.getTask("t1")!!
        assertEquals("新名称", after.name)
        assertEquals("已有指令", after.prompt)
        assertEquals(9, after.schedule.hour)
        assertEquals(45, after.schedule.minute)
        assertEquals(before.deliveryMode, after.deliveryMode)
        assertEquals(before.sessionMode, after.sessionMode)
        assertEquals(before.showRunningNotification, after.showRunningNotification)
        assertEquals(before.timeoutSeconds, after.timeoutSeconds)
        assertEquals(before.capabilities.copy(guiTools = false), after.capabilities)
        assertEquals("旧记事本", after.memo)
        assertTrue(after.enabled)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(now, after.updatedAt)
        // 空字符串不覆盖已有名称与指令
        val blank = call(ScheduledTasksArguments(action = "update", taskId = "t1", name = "   ", prompt = " "))
        assertTrue(blank.bool(ok), blank.payload.toString())
        assertEquals("新名称", repository.getTask("t1")!!.name)
        assertEquals("已有指令", repository.getTask("t1")!!.prompt)
    }

    @Test
    fun updateSupportsScheduleKindsDeliverySessionEnabledAndTimeout() = runBlocking {
        seedTask()
        // 修改为每周与 Cron 等
        val weekly = call(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "weekly", hour = 10, minute = 0, daysOfWeek = listOf(2, 4)))
        assertTrue(weekly.bool(ok), weekly.payload.toString())
        var task = repository.getTask("t1")!!
        assertEquals(ScheduledTaskTriggerKind.WEEKLY, task.schedule.kind)
        assertEquals(setOf(2, 4), task.schedule.daysOfWeek)
        assertEquals(10, task.schedule.hour)
        assertEquals(0, task.schedule.minute)
        val onlyDays = call(ScheduledTasksArguments(action = "update", taskId = "t1", daysOfWeek = listOf(6)))
        assertTrue(onlyDays.bool(ok), onlyDays.payload.toString())
        assertEquals(setOf(6), repository.getTask("t1")!!.schedule.daysOfWeek)
        val cron = call(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "cron", cron = "*/30 * * * *"))
        assertTrue(cron.bool(ok), cron.payload.toString())
        task = repository.getTask("t1")!!
        assertEquals(ScheduledTaskTriggerKind.CRON, task.schedule.kind)
        assertEquals("*/30 * * * *", task.schedule.cronExpression)
        val interval = call(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "interval", intervalMinutes = 90))
        assertTrue(interval.bool(ok), interval.payload.toString())
        assertEquals(90, repository.getTask("t1")!!.schedule.intervalMinutes)
        val once = call(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "once", delayMinutes = 10))
        assertTrue(once.bool(ok), once.payload.toString())
        task = repository.getTask("t1")!!
        assertEquals(ScheduledTaskTriggerKind.ONCE, task.schedule.kind)
        assertEquals(now + 10 * 60_000L, task.schedule.triggerAtEpochMs)
        val onceText = call(ScheduledTasksArguments(action = "update", taskId = "t1", triggerAt = "2026-12-25 06:00"))
        assertTrue(onceText.bool(ok), onceText.payload.toString())
        assertEquals(
            java.time.ZonedDateTime.of(2026, 12, 25, 6, 0, 0, 0, zone).toInstant().toEpochMilli(),
            repository.getTask("t1")!!.schedule.triggerAtEpochMs,
        )
        val options = call(
            ScheduledTasksArguments(
                action = "update",
                taskId = "t1",
                deliveryMode = "silent",
                sessionMode = "isolated",
                showRunningNotification = false,
                enabled = false,
                timeoutSeconds = 600,
                allowGui = false,
            ),
        )
        assertTrue(options.bool(ok), options.payload.toString())
        task = repository.getTask("t1")!!
        assertEquals(ScheduledTaskDeliveryMode.SILENT, task.deliveryMode)
        assertEquals(ScheduledTaskSessionMode.ISOLATED, task.sessionMode)
        assertFalse(task.showRunningNotification)
        assertFalse(task.enabled)
        assertNull(task.nextRunAt)
        assertEquals(600, task.timeoutSeconds)
        assertFalse(task.capabilities.guiTools)
        assertEquals(ScheduledTaskTriggerKind.ONCE, task.schedule.kind)
    }

    @Test
    fun updateRejectsMissingTaskInvalidValuesAndPastOneTime() = runBlocking {
        fun fails(args: ScheduledTasksArguments, code: String) {
            val outcome = call(args)
            assertFalse(outcome.bool(ok), outcome.payload.toString())
            assertEquals(code, outcome.text("code"), outcome.payload.toString())
        }
        fails(ScheduledTasksArguments(action = "update"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "missing", name = "x"), "NOT_FOUND")
        seedTask()
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "yearly"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", deliveryMode = "bad"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", sessionMode = "bad"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", hour = 25), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "cron", cron = "bad"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "once", triggerAt = "2020-01-01 00:00"), "INVALID_ARGUMENTS")
        fails(ScheduledTasksArguments(action = "update", taskId = "t1", triggerKind = "once"), "INVALID_ARGUMENTS")
        assertEquals("已有任务", repository.getTask("t1")!!.name)
        assertEquals(ScheduledTaskTriggerKind.DAILY, repository.getTask("t1")!!.schedule.kind)
    }

    @Test
    fun deleteRemovesTaskOrReportsMissing() = runBlocking {
        seedTask()
        val missing = call(ScheduledTasksArguments(action = "delete"))
        assertFalse(missing.bool(ok))
        assertEquals("INVALID_ARGUMENTS", missing.text("code"))
        val notFound = call(ScheduledTasksArguments(action = "delete", taskId = "missing"))
        assertFalse(notFound.bool(ok))
        assertEquals("NOT_FOUND", notFound.text("code"))
        val deleted = call(ScheduledTasksArguments(action = "delete", taskId = " t1 "))
        assertTrue(deleted.bool(ok), deleted.payload.toString())
        assertEquals("t1", deleted.text("deleted"))
        assertNull(repository.getTask("t1"))
        val again = call(ScheduledTasksArguments(action = "delete", taskId = "t1"))
        assertEquals("NOT_FOUND", again.text("code"))
    }

    @Test
    fun runNowValidatesReportsStartedAndAlreadyRunning() = runBlocking {
        val missingId = call(ScheduledTasksArguments(action = "run_now"))
        assertFalse(missingId.bool(ok))
        assertEquals("INVALID_ARGUMENTS", missingId.text("code"))
        val missingTask = call(ScheduledTasksArguments(action = "run_now", taskId = "missing"))
        assertFalse(missingTask.bool(ok))
        assertEquals("NOT_FOUND", missingTask.text("code"))
        seedTask()
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        engine.behavior = { _, _, _, _ ->
            entered.complete(Unit)
            gate.await()
            ScheduledTaskEngineOutcome(ScheduledTaskEngineStatus.COMPLETED, content = "done", modelLabel = "m")
        }
        try {
            val started = call(ScheduledTasksArguments(action = "run_now", taskId = "t1"))
            assertTrue(started.bool(ok), started.payload.toString())
            assertEquals("t1", started.text("task_id"))
            assertEquals("started", started.text("state"))
            withTimeout(5_000) { entered.await() }
            val running = call(ScheduledTasksArguments(action = "list"))
            val task = (running.payload.getValue("tasks") as kotlinx.serialization.json.JsonArray).single().jsonObject
            assertTrue(task.getValue("running").jsonPrimitive.boolean)
            val duplicate = call(ScheduledTasksArguments(action = "run_now", taskId = "t1"))
            assertFalse(duplicate.bool(ok))
            assertEquals("ALREADY_RUNNING", duplicate.text("code"))
        } finally {
            gate.complete(Unit)
            withTimeout(10_000) { while (runner.isTaskRunning("t1")) delay(10) }
        }
        assertEquals(1, engine.calls)
    }

    private fun context(runId: String = "run-42", taskId: String = "t1", memo: String = "cursor") = ScheduledTaskRunContext(
        taskId = taskId,
        taskName = "任务名称",
        runId = runId,
        triggerSource = com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource.SCHEDULE,
        deliveryMode = ScheduledTaskDeliveryMode.ON_CHANGE,
        sessionMode = ScheduledTaskSessionMode.ISOLATED,
        capabilities = ScheduledTaskCapabilities(guiTools = false),
        memo = memo,
        scheduledForAt = null,
        startedAt = now,
    )

    @Test
    fun memoHandlerRequiresRunContextAndUpdatesTaskMemo() = runBlocking {
        val memoHandler = ScheduledTaskUpdateMemoToolHandler(repository, nowMs = { now + 999 })
        seedTask()
        val noContext = memoHandler.invoke(ScheduledTaskMemoArguments("hello"))
        assertFalse(noContext.bool(ok))
        assertEquals("NO_RUN_CONTEXT", noContext.text("code"))
        ScheduledTaskRunContextHolder.set(context())
        val updated = memoHandler.invoke(ScheduledTaskMemoArguments("  checked 3 items  "))
        assertTrue(updated.bool(ok), updated.payload.toString())
        assertTrue(updated.bool("updated"))
        assertEquals(15, updated.int("length"))
        val task = repository.getTask("t1")!!
        assertEquals("checked 3 items", task.memo)
        assertEquals(now + 999, task.memoUpdatedAt)
        val tooLong = memoHandler.invoke(ScheduledTaskMemoArguments("x".repeat(ScheduledTask.MAX_MEMO_CHARS + 1)))
        assertFalse(tooLong.bool(ok))
        assertEquals("INVALID_ARGUMENTS", tooLong.text("code"))
        assertEquals("checked 3 items", repository.getTask("t1")!!.memo)
        ScheduledTaskRunContextHolder.set(context(taskId = "missing"))
        val missing = memoHandler.invoke(ScheduledTaskMemoArguments("anything"))
        assertFalse(missing.bool(ok))
        assertEquals("NOT_FOUND", missing.text("code"))
        ScheduledTaskRunContextHolder.set(context())
        val exact = memoHandler.invoke(ScheduledTaskMemoArguments("y".repeat(ScheduledTask.MAX_MEMO_CHARS)))
        assertTrue(exact.bool(ok), exact.payload.toString())
        assertEquals(ScheduledTask.MAX_MEMO_CHARS, exact.int("length"))
        assertEquals(ScheduledTask.MAX_MEMO_CHARS, repository.getTask("t1")!!.memo.length)
        // 工具只更新当前上下文的运行任务，不触碰其他任务
        val other = seedTask("other")
        ScheduledTaskRunContextHolder.set(context(taskId = "other"))
        val otherUpdated = memoHandler.invoke(ScheduledTaskMemoArguments("other memo"))
        assertTrue(otherUpdated.bool(ok))
        assertEquals("other memo", repository.getTask("other")!!.memo)
        assertEquals("y", repository.getTask("t1")!!.memo.first().toString())
        assertEquals(other.id, repository.getTask("other")!!.id)
    }

    @Test
    fun reportHandlerRequiresContextValidatesAndRecordsOutcome() = runBlocking {
        val reportHandler = ScheduledTaskReportToolHandler()
        val noContext = reportHandler.invoke(ScheduledTaskReportArguments("deliver", "summary"))
        assertFalse(noContext.bool(ok))
        assertEquals("NO_RUN_CONTEXT", noContext.text("code"))
        ScheduledTaskRunContextHolder.set(context(runId = "run-1"))
        val invalid = reportHandler.invoke(ScheduledTaskReportArguments("other", "summary"))
        assertFalse(invalid.bool(ok))
        assertEquals("INVALID_ARGUMENTS", invalid.text("code"))
        val blank = reportHandler.invoke(ScheduledTaskReportArguments("deliver", "   "))
        assertFalse(blank.bool(ok))
        assertEquals("INVALID_ARGUMENTS", blank.text("code"))
        val long = reportHandler.invoke(ScheduledTaskReportArguments("deliver", "x".repeat(301)))
        assertFalse(long.bool(ok))
        assertEquals("INVALID_ARGUMENTS", long.text("code"))
        assertNull(ScheduledTaskRunReportRegistry.consume("run-1"))
        val delivered = reportHandler.invoke(ScheduledTaskReportArguments(" DELIVER ", "  有 3 条更新  "))
        assertTrue(delivered.bool(ok), delivered.payload.toString())
        assertTrue(delivered.bool("recorded"))
        val recorded = ScheduledTaskRunReportRegistry.consume("run-1")!!
        assertEquals("有 3 条更新", recorded.summary)
        assertEquals(com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskReportedOutcome.Outcome.DELIVER, recorded.outcome)
        assertNull(ScheduledTaskRunReportRegistry.consume("run-1"))
        val noChange = reportHandler.invoke(ScheduledTaskReportArguments("no_change", "s".repeat(300)))
        assertTrue(noChange.bool(ok))
        val second = ScheduledTaskRunReportRegistry.consume("run-1")!!
        assertEquals(300, second.summary.length)
        assertEquals(com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskReportedOutcome.Outcome.NO_CHANGE, second.outcome)
        // 后一次上报覆盖前一次
        assertTrue(reportHandler.invoke(ScheduledTaskReportArguments("deliver", "first")).bool(ok))
        assertTrue(reportHandler.invoke(ScheduledTaskReportArguments("no_change", "second")).bool(ok))
        assertEquals("second", ScheduledTaskRunReportRegistry.consume("run-1")!!.summary)
        // 切换上下文后写入新的运行标识
        ScheduledTaskRunContextHolder.set(context(runId = "run-2"))
        assertTrue(reportHandler.invoke(ScheduledTaskReportArguments("deliver", "third")).bool(ok))
        assertNull(ScheduledTaskRunReportRegistry.consume("run-1"))
        assertEquals("third", ScheduledTaskRunReportRegistry.consume("run-2")!!.summary)
    }

    @Test
    fun runContextHolderClearsOnlyMatchingRunAndRegistryCanBeCleared() = runBlocking {
        val first = context(runId = "run-1")
        val second = context(runId = "run-2")
        ScheduledTaskRunContextHolder.set(first)
        ScheduledTaskRunContextHolder.clear("run-2")
        assertEquals(first, ScheduledTaskRunContextHolder.current)
        ScheduledTaskRunContextHolder.clear("run-1")
        assertNull(ScheduledTaskRunContextHolder.current)
        ScheduledTaskRunContextHolder.set(second)
        ScheduledTaskRunContextHolder.set(null)
        assertNull(ScheduledTaskRunContextHolder.current)
        val outcome = com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskReportedOutcome(
            com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskReportedOutcome.Outcome.DELIVER,
            "s",
        )
        ScheduledTaskRunReportRegistry.record("r", outcome)
        ScheduledTaskRunReportRegistry.record("r", outcome.copy(summary = "latest"))
        assertEquals("latest", ScheduledTaskRunReportRegistry.consume("r")!!.summary)
        ScheduledTaskRunReportRegistry.record("r2", outcome)
        ScheduledTaskRunReportRegistry.clear("r2")
        assertNull(ScheduledTaskRunReportRegistry.consume("r2"))
        ScheduledTaskRunReportRegistry.record("", outcome)
        assertNull(ScheduledTaskRunReportRegistry.consume(""))
    }

    @Test
    fun systemGuidanceDescribesTriggerDeliveryMemoAndGuiRules() = runBlocking {
        val base = context(memo = "last seen item 7")
        val scheduleText = base.buildSystemGuidance(zone)
        assertTrue(scheduleText.contains("任务名称"))
        assertTrue(scheduleText.contains("按计划准点自动触发"))
        assertTrue(scheduleText.contains("仅发现变化时通知"))
        assertTrue(scheduleText.contains("last seen item 7"))
        assertTrue(scheduleText.contains("scheduled_task_update_memo"))
        assertTrue(scheduleText.contains("未启用应用界面"))
        val catchUp = base.copy(
            triggerSource = com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource.MISFIRE_CATCHUP,
            deliveryMode = ScheduledTaskDeliveryMode.ALWAYS,
            memo = "",
            scheduledForAt = now,
        ).buildSystemGuidance(zone)
        assertTrue(catchUp.contains("延迟补跑"))
        assertTrue(catchUp.contains("每次完成后通知"))
        assertFalse(catchUp.contains("<scheduled_task_memo>"))
        val silentManual = base.copy(
            triggerSource = com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource.MANUAL,
            deliveryMode = ScheduledTaskDeliveryMode.SILENT,
            capabilities = base.capabilities.copy(guiTools = true),
        ).buildSystemGuidance(zone)
        assertTrue(silentManual.contains("手动点击"))
        assertTrue(silentManual.contains("静默归档"))
        assertFalse(silentManual.contains("未启用应用界面"))
        assertTrue(silentManual.contains("<scheduled_task_memo>"))
    }
}
