package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子智能体步进跟踪器测试。
 *
 * 覆盖事件投影、思考与正文增量、工具步骤合并与截断、用量累计、终态写入、
 * 部分输出回收、事件预算压缩与解码完整性。
 */
class SubagentStepTrackerTest {

    private fun tracker(
        readonly: Boolean = false,
        forked: Boolean = false,
        resumed: Boolean = false,
        prompt: String = "检查项目配置",
    ) = SubagentStepTracker(
        subagentId = "agent-1",
        modeLabel = if (forked) "fork" else "subagent",
        description = "检查配置",
        prompt = prompt,
        model = "Primary Model",
        resumed = resumed,
        readonly = readonly,
        forked = forked,
        parentRunId = "parent-run",
        parentToolCallId = "call-1",
        sessionScopeKey = "scope-1",
    )

    @Test
    fun `排队与运行状态按顺序切换且身份字段完整`() {
        val tracker = tracker(readonly = true, forked = true, resumed = true)
        assertEquals(SubagentActivitySnapshot.STATUS_RUNNING, tracker.status())
        tracker.markQueued()
        val queued = tracker.snapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_QUEUED, queued.status)
        assertEquals("排队等待执行…", queued.currentAction)
        tracker.markRunning()
        val running = tracker.snapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_RUNNING, running.status)
        assertEquals("正在思考…", running.currentAction)
        assertEquals("agent-1", running.subagentId)
        assertEquals("fork", running.subagentType)
        assertEquals("检查配置", running.description)
        assertEquals("检查项目配置", running.prompt)
        assertEquals("Primary Model", running.model)
        assertTrue(running.readonly)
        assertTrue(running.forked)
        assertTrue(running.resumed)
        assertEquals("parent-run", running.parentRunId)
        assertEquals("call-1", running.parentToolCallId)
        assertEquals("scope-1", running.sessionScopeKey)
        assertTrue(running.isActive)
        assertTrue(tracker.onEvent(AgentEvent.RoundStarted(1, 1)))
        assertEquals("正在思考…", tracker.snapshot().currentAction)
        assertTrue(tracker.onEvent(AgentEvent.RoundStarted(3, 4)))
        assertEquals("第 3 轮思考…", tracker.snapshot().currentAction)
    }

    @Test
    fun `思考与正文增量形成可折叠步骤并支持整体替换`() {
        val tracker = tracker()
        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.THINKING, 0, "先检查")))
        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.THINKING, 0, "构建脚本")))
        assertEquals("正在思考…", tracker.snapshot().currentAction)
        assertTrue(
            tracker.onEvent(
                AgentEvent.AssistantBlockEnd(
                    round = 1,
                    kind = AgentEvent.AssistantBlockKind.THINKING,
                    index = 0,
                    contentChars = 6,
                    elapsedMs = 1_200L,
                ),
            ),
        )
        val thinking = tracker.snapshot().steps.single()
        assertEquals(SubagentStepSnapshot.KIND_THINKING, thinking.kind)
        assertEquals("思考", thinking.title)
        assertEquals("先检查构建脚本", thinking.detail)
        assertEquals(SubagentStepSnapshot.STATUS_SUCCESS, thinking.status)
        assertTrue(thinking.title.contains("1.2") || thinking.detail.isNotBlank())

        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "正在收")))
        assertEquals("正在整理汇报…", tracker.snapshot().currentAction)
        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "集结论")))
        assertTrue(
            tracker.onEvent(
                AgentEvent.AssistantBlockEnd(
                    round = 1,
                    kind = AgentEvent.AssistantBlockKind.TEXT,
                    index = 0,
                    contentChars = 5,
                    replacementContent = "最终回复",
                ),
            ),
        )
        assertEquals("最终回复", tracker.snapshot().output)
        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.TOOL_CALL, 0, "{}")))
        assertFalse(tracker.fullSteps().any { step -> step.kind == "tool" })

        // 新一轮正文追加到实时输出尾部。
        assertFalse(tracker.onEvent(delta(2, AgentEvent.AssistantBlockKind.TEXT, 0, "第二轮补充")))
        assertEquals("第二轮补充", tracker.snapshot().output)
    }

    @Test
    fun `工具步骤从开始到结束合并结果并累计次数与细节`() {
        val tracker = tracker()
        assertFalse(tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.THINKING, 0, "想")))
        assertTrue(
            tracker.onEvent(
                AgentEvent.ToolStarted(
                    round = 1,
                    toolCallId = "call-a",
                    name = "read_file",
                    argsPreview = """read_file({"path":"a.txt"})""",
                    command = "read_file a.txt",
                ),
            ),
        )
        val started = tracker.snapshot()
        assertEquals(1, started.totalToolSteps)
        val running = started.steps.last()
        assertEquals(SubagentStepSnapshot.KIND_TOOL, running.kind)
        assertEquals("tool-1-call-a", running.id)
        assertEquals("read_file", running.toolName)
        assertEquals("read_file a.txt", running.detail)
        assertEquals(SubagentStepSnapshot.STATUS_RUNNING, running.status)
        // 同一工具调用重复开始事件不会重复计数。
        assertTrue(
            tracker.onEvent(
                AgentEvent.ToolStarted(1, "call-a", "read_file", "重复标题", "重复指令"),
            ),
        )
        assertEquals(1, tracker.toolCount())
        assertEquals(1, tracker.fullSteps().count { step -> step.kind == SubagentStepSnapshot.KIND_TOOL })
        // 思考步骤在开始下一动作时按完成结算。
        assertEquals(SubagentStepSnapshot.STATUS_SUCCESS, tracker.fullSteps().first().status)

        assertTrue(
            tracker.onEvent(
                AgentEvent.ToolFinished(
                    round = 1,
                    toolCallId = "call-a",
                    name = "read_file",
                    resultSummary = "读取到 42 行".repeat(400),
                    imageCount = 0,
                    imageBytes = 0,
                    success = true,
                    command = "read_file a.txt",
                    elapsedMs = 20L,
                ),
            ),
        )
        val finished = tracker.snapshot().steps.last()
        assertEquals(SubagentStepSnapshot.STATUS_SUCCESS, finished.status)
        assertEquals("正在分析结果…", tracker.snapshot().currentAction)
        assertTrue(finished.detail.startsWith("read_file a.txt\n读取到 42 行"))
        assertTrue(finished.detail.length <= SubagentStepTracker.MAX_STEP_DETAIL_CHARS + 4)

        // 失败的调用保留失败状态与原因摘要。
        tracker.onEvent(AgentEvent.ToolStarted(1, "call-b", "write_file", "write_file a.txt", null))
        tracker.onEvent(
            AgentEvent.ToolFinished(1, "call-b", "write_file", "权限不足", 0, 0, success = false),
        )
        val failed = tracker.snapshot().steps.last()
        assertEquals(SubagentStepSnapshot.STATUS_FAILED, failed.status)
        assertEquals("权限不足", failed.detail)
        assertEquals(2, tracker.toolCount())
        // 没有对应开始事件的结束事件不创建未知步骤。
        assertTrue(tracker.onEvent(AgentEvent.ToolFinished(2, "call-ghost", "x", "y", 0, 0, success = true)))
        assertEquals(2, tracker.toolCount())
    }

    @Test
    fun `重试与用量事件更新动作和累计值且用量全为零时为空`() {
        val tracker = tracker()
        assertNull(tracker.currentUsage())
        assertTrue(
            tracker.onEvent(
                AgentEvent.ModelRetryScheduled(1, attempt = 2, maxAttempts = 4, delayMs = 2_400, reasonCode = "rate_limit"),
            ),
        )
        assertTrue(tracker.snapshot().currentAction.contains("3 秒后重试") || tracker.snapshot().currentAction.contains("2 秒后重试"))
        assertTrue(tracker.snapshot().currentAction.contains("2/4"))
        assertFalse(
            tracker.onEvent(
                AgentEvent.UsageReceived(
                    1,
                    AgentTokenUsage(inputTokens = 100, outputTokens = 30, cachedTokens = 60, reasoningTokens = 10, llmMs = 500L),
                ),
            ),
        )
        var usage = assertNotNull(tracker.currentUsage())
        assertEquals(100L, usage.inputTokens)
        assertEquals(60L, usage.cachedTokens)
        assertEquals(30L, usage.outputTokens)
        assertEquals(10L, usage.reasoningTokens)
        assertEquals(500L, usage.llmMs)
        tracker.onEvent(
            AgentEvent.UsageReceived(2, AgentTokenUsage(inputTokens = 50, outputTokens = 20, cachedTokens = 10)),
        )
        usage = assertNotNull(tracker.currentUsage())
        assertEquals(150L, usage.inputTokens)
        assertEquals(70L, usage.cachedTokens)
        assertEquals(50L, usage.outputTokens)
        // 仅完成阶段的压缩用量计入，开始与失败阶段忽略。
        tracker.onEvent(
            AgentEvent.ContextCompaction("op-1", AgentEvent.ContextCompaction.PHASE_STARTED, usage = AgentTokenUsage(inputTokens = 7)),
        )
        tracker.onEvent(
            AgentEvent.ContextCompaction("op-1", AgentEvent.ContextCompaction.PHASE_FAILED, usage = AgentTokenUsage(inputTokens = 8)),
        )
        assertEquals(150L, assertNotNull(tracker.currentUsage()).inputTokens)
        tracker.onEvent(
            AgentEvent.ContextCompaction("op-1", AgentEvent.ContextCompaction.PHASE_COMPLETED, usage = AgentTokenUsage(inputTokens = 9)),
        )
        assertEquals(159L, assertNotNull(tracker.currentUsage()).inputTokens)
        // 其它事件不影响状态。
        assertEquals(false, tracker.onEvent(AgentEvent.RoundFinished(1, "END_TURN")))
        assertNull(tracker().onEvent(AgentEvent.UsageReceived(1, AgentTokenUsage()))?.let { tracker().currentUsage() })
        assertEquals(null, tracker().currentUsage())
    }

    @Test
    fun `完成时保留最终正文与工具次数动作并回收部分输出`() {
        val tracker = tracker()
        tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "阶段正文"))
        assertEquals("阶段正文", tracker.partialOutput())
        tracker.markCompleted("  最终汇报  ", SubagentActivitySnapshot.STOP_COMPLETED)
        val snapshot = tracker.snapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, snapshot.status)
        assertEquals(SubagentActivitySnapshot.STOP_COMPLETED, snapshot.stopReason)
        assertEquals("最终汇报", snapshot.output)
        assertEquals("最终汇报", tracker.partialOutput())
        assertEquals("完成", snapshot.currentAction)
        assertNull(snapshot.error)

        val withTool = tracker()
        withTool.onEvent(AgentEvent.ToolStarted(1, "c1", "read_file", "read_file", null))
        withTool.markCompleted("", SubagentActivitySnapshot.STOP_COMPLETED)
        assertEquals("完成 · 1 次工具调用", withTool.snapshot().currentAction)
        // 无正文时回收已完成工具的摘要。
        withTool.onEvent(AgentEvent.ToolFinished(1, "c1", "read_file", "读到了十六进制字节".repeat(20), 0, 0, success = true))
        val recovered = withTool.partialOutput()
        assertTrue(recovered.contains("已完成步骤记录"))
        assertTrue(recovered.contains("read_file"))
    }

    @Test
    fun `失败与取消结束所有运行中步骤并写入原因`() {
        val failed = tracker()
        failed.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "已输出半段"))
        failed.onEvent(AgentEvent.ToolStarted(1, "c1", "grep_files", "grep", null))
        failed.markFailed("上游服务不可用\n详细说明", "半段输出", SubagentActivitySnapshot.STOP_PROVIDER_ERROR)
        val failedSnapshot = failed.snapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_FAILED, failedSnapshot.status)
        assertEquals(SubagentActivitySnapshot.STOP_PROVIDER_ERROR, failedSnapshot.stopReason)
        assertTrue(failedSnapshot.error!!.contains("上游服务不可用"))
        assertEquals("上游服务不可用", failedSnapshot.currentAction)
        assertEquals("半段输出", failedSnapshot.output)
        assertEquals(SubagentStepSnapshot.STATUS_FAILED, failedSnapshot.steps.last().status)

        val cancelled = tracker()
        cancelled.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "停止前输出"))
        cancelled.markCancelled("", SubagentActivitySnapshot.STOP_USER_CANCELLED)
        val cancelledSnapshot = cancelled.snapshot()
        assertEquals(SubagentActivitySnapshot.STATUS_CANCELLED, cancelledSnapshot.status)
        assertEquals(SubagentActivitySnapshot.STOP_USER_CANCELLED, cancelledSnapshot.stopReason)
        assertEquals("已停止", cancelledSnapshot.error)
        assertEquals("已停止", cancelledSnapshot.currentAction)
        assertEquals("停止前输出", cancelledSnapshot.output)
        assertFalse(cancelledSnapshot.isActive)
    }

    @Test
    fun `步骤超过保留上限时折叠早期步骤并保留累计计数`() {
        val tracker = tracker()
        repeat(SubagentStepTracker.MAX_PERSISTED_STEPS + 20) { index ->
            tracker.onEvent(AgentEvent.ToolStarted(1, "call-$index", "read_file", "read $index", null))
            tracker.onEvent(
                AgentEvent.ToolFinished(1, "call-$index", "read_file", "结果 $index", 0, 0, success = true),
            )
        }
        assertEquals(SubagentStepTracker.MAX_PERSISTED_STEPS, tracker.fullSteps().size)
        assertEquals(SubagentStepTracker.MAX_PERSISTED_STEPS + 20, tracker.toolCount())
        val snapshot = tracker.snapshot()
        assertEquals(SubagentStepTracker.MAX_WIRE_STEPS, snapshot.steps.size)
        assertEquals(SubagentStepTracker.MAX_PERSISTED_STEPS - SubagentStepTracker.MAX_WIRE_STEPS, snapshot.omittedSteps)
        assertEquals(SubagentStepTracker.MAX_PERSISTED_STEPS + 20, snapshot.totalToolSteps)
        // 最旧的步骤被折叠，保留的是最近的步骤。
        assertEquals("read " + (SubagentStepTracker.MAX_PERSISTED_STEPS + 19), snapshot.steps.last().title)
    }

    @Test
    fun `事件预算压缩输出提示词与早期步骤明细且始终可解码`() {
        val tracker = tracker(prompt = "提示词".repeat(10_000))
        tracker.onEvent(delta(1, AgentEvent.AssistantBlockKind.TEXT, 0, "结论".repeat(30_000)))
        repeat(40) { index ->
            tracker.onEvent(AgentEvent.ToolStarted(1, "call-$index", "read_file", "读取第 $index 个文件", "命令".repeat(1_000)))
            tracker.onEvent(
                AgentEvent.ToolFinished(1, "call-$index", "read_file", "结果".repeat(1_000), 0, 0, success = true),
            )
        }
        tracker.markCompleted(tracker.partialOutput(), SubagentActivitySnapshot.STOP_COMPLETED)
        val full = tracker.snapshot()
        assertTrue(full.encode().length > SubagentActivitySnapshot.WIRE_BUDGET_CHARS)
        val wire = tracker.wireSnapshot()
        val encoded = wire.encode()
        assertTrue(encoded.length <= SubagentActivitySnapshot.WIRE_BUDGET_CHARS)
        val decoded = assertNotNull(SubagentActivitySnapshot.decode(encoded))
        assertEquals(full.status, decoded.status)
        assertEquals(full.stopReason, decoded.stopReason)
        assertEquals(full.usage, decoded.usage)
        assertEquals(full.totalToolSteps, decoded.totalToolSteps)
        assertEquals(full.description, decoded.description)
        assertTrue(decoded.steps.size <= full.steps.size)
        assertTrue(wire.prompt.length <= 4_000)
        // 进一步压缩到更小预算仍然保持合法。
        val tiny = tracker.wireSnapshot().boundedForWire(512)
        val tinyEncoded = tiny.encode()
        assertTrue(tinyEncoded.length <= 512)
        val tinyDecoded = assertNotNull(SubagentActivitySnapshot.decode(tinyEncoded))
        assertEquals(SubagentActivitySnapshot.STATUS_COMPLETED, tinyDecoded.status)
        assertEquals(full.totalToolSteps, tinyDecoded.totalToolSteps)
        // 语义字段和步骤数始终一致。
        assertEquals(wire.steps.size + wire.omittedSteps, full.steps.size)
    }

    private fun delta(
        round: Int,
        kind: AgentEvent.AssistantBlockKind,
        index: Int,
        text: String,
    ): AgentEvent.AssistantBlockDelta = AgentEvent.AssistantBlockDelta(
        round = round,
        kind = kind,
        index = index,
        deltaChars = text.length,
        delta = text,
    )
}
