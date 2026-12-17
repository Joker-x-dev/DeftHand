package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent.AssistantBlockKind
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Agent 运行事件归约测试。
 *
 * 覆盖全部 16 种运行事件到快照字段的映射、工具调用状态迁移、审批请求进入与清除、终态保护以及
 * 连续运行的起始快照重建。
 *
 * @author Joker.X
 */
class AgentRunReducerTest {

    @Test
    fun runStartedResetsRunScopedDataAndKeepsUserRequest() {
        val stale = startedSnapshot()
            .reduce(AgentEvent.UsageReceived(1, AgentTokenUsage(inputTokens = 10, outputTokens = 5)))
            .reduce(toolStarted())
            .reduce(approvalRequired())
            .reduce(AgentEvent.ModelRetryScheduled(1, 1, 3, 1_000, "RATE_LIMITED"))
            .reduce(AgentEvent.RunFailed(1, "MODEL_ERROR", "失败", true))

        val resumed = stale.reduce(runStartedEvent(toolCount = 4))

        assertEquals(AgentRunPhase.RUNNING, resumed.phase)
        assertEquals(0, resumed.round)
        assertEquals(AgentRunInfo(0, 0, 4, false), resumed.info)
        assertTrue(resumed.runningTools.isEmpty())
        assertTrue(resumed.pendingApprovals.isEmpty())
        assertEquals(0, resumed.usage.requestCount)
        assertNull(resumed.retry)
        assertNull(resumed.error)
        assertEquals(listOf(AgentRunMessage.User("打开设置")), resumed.messages)
    }

    @Test
    fun assistantDeltasFoldIntoOneMessagePerRound() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(round = 1, messageCount = 2))
            .reduce(AgentEvent.AssistantBlockStart(1, AssistantBlockKind.TEXT, 0))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "你好"))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.THINKING, 1, 3, "先看设置"))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TOOL_CALL, 2, 2, "{}"))
            .reduce(AgentEvent.AssistantReceived(1, 2, "", emptyList()))

        assertEquals(1, snapshot.round)
        assertEquals(AgentRunPhase.RUNNING, snapshot.phase)
        val assistant = snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single()
        assertEquals("你好", assistant.text)
        assertEquals("先看设置", assistant.thinking)
        assertFalse(assistant.streaming)
        assertEquals(AgentRunMessage.User("打开设置"), snapshot.messages.first())
    }

    @Test
    fun thinkingBlocksKeepSeparateDurations() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(
                AgentEvent.AssistantBlockStart(
                    round = 1,
                    kind = AssistantBlockKind.THINKING,
                    index = 0,
                    startedAtEpochMs = 1_000L,
                ),
            )
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.THINKING, 0, 3, "第一段"))
            .reduce(
                AgentEvent.AssistantBlockEnd(
                    round = 1,
                    kind = AssistantBlockKind.THINKING,
                    index = 0,
                    contentChars = 3,
                    elapsedMs = 1_200L,
                ),
            )
            .reduce(
                AgentEvent.AssistantBlockStart(
                    round = 1,
                    kind = AssistantBlockKind.THINKING,
                    index = 1,
                    startedAtEpochMs = 2_000L,
                ),
            )
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.THINKING, 1, 3, "第二段"))
            .reduce(
                AgentEvent.AssistantBlockEnd(
                    round = 1,
                    kind = AssistantBlockKind.THINKING,
                    index = 1,
                    contentChars = 3,
                    elapsedMs = 800L,
                ),
            )

        val assistant = snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single()
        assertEquals(listOf(0, 1), assistant.thinkingBlocks.map { block -> block.index })
        assertEquals(listOf("第一段", "第二段"), assistant.thinkingBlocks.map { block -> block.text })
        assertEquals(listOf(1_200L, 800L), assistant.thinkingBlocks.map { block -> block.elapsedMs })
        assertTrue(assistant.thinkingBlocks.none { block -> block.streaming })
        assertEquals("第一段第二段", assistant.thinking)
    }

    @Test
    fun thinkingBlockWithoutEndEventStaysStreamingWithoutDuration() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.THINKING, 0, 2, "思考"))

        val block = snapshot.messages
            .filterIsInstance<AgentRunMessage.Assistant>()
            .single()
            .thinkingBlocks
            .single()

        assertTrue(block.streaming)
        assertNull(block.elapsedMs)
        assertEquals("思考", block.text)
    }

    @Test
    fun assistantReceivedFillsThinkingFromProviderReasoning() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(AgentEvent.AssistantBlockStart(1, AssistantBlockKind.TEXT, 0))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "完成"))
            .reduce(AgentEvent.AssistantReceived(1, 2, "协议未流式的思考", emptyList()))

        assertEquals(
            "协议未流式的思考",
            snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single().thinking,
        )
    }

    @Test
    fun blockEndReplacesStreamedContent() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "半截"))
            .reduce(
                AgentEvent.AssistantBlockEnd(
                    round = 1,
                    kind = AssistantBlockKind.TEXT,
                    index = 0,
                    contentChars = 4,
                    replacementContent = "整体替换",
                ),
            )

        val assistant = snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single()
        assertEquals("整体替换", assistant.text)
        assertFalse(assistant.streaming)
    }

    @Test
    fun toolCallMovesFromRunningToFinishedMessage() {
        val running = startedSnapshot().reduce(toolStarted())
        assertEquals(1, running.runningTools.size)
        assertEquals("echo", running.runningTools.single().name)

        val finished = running.reduce(
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call-1",
                name = "echo",
                resultSummary = "执行完成",
                imageCount = 1,
                imageBytes = 2_048,
                success = true,
                sensitive = false,
                command = "echo hello",
            ),
        )

        assertTrue(finished.runningTools.isEmpty())
        assertEquals(
            AgentRunMessage.Tool(
                round = 1,
                toolCallId = "call-1",
                toolName = "echo",
                summary = "执行完成",
                success = true,
                sensitive = false,
                imageCount = 1,
                imageBytes = 2_048,
                command = "echo hello",
            ),
            finished.messages.last(),
        )
    }

    @Test
    fun approvalRequestPendsUntilToolStarts() {
        val pending = startedSnapshot().reduce(approvalRequired())

        assertEquals(AgentRunPhase.AWAITING_APPROVAL, pending.phase)
        assertEquals(
            AgentPendingApproval(
                round = 1,
                toolCallId = "call-1",
                toolName = "echo",
                argsPreview = "{}",
                requirement = approvalRequirement(),
            ),
            pending.pendingApprovals.single(),
        )

        val started = pending.reduce(toolStarted())
        assertTrue(started.pendingApprovals.isEmpty())
        assertEquals(AgentRunPhase.RUNNING, started.phase)
    }

    @Test
    fun approvalResolvedClearsRequestAndRestoresRunningPhase() {
        val resolved = startedSnapshot().reduce(approvalRequired()).approvalResolved("call-1")

        assertTrue(resolved.pendingApprovals.isEmpty())
        assertEquals(AgentRunPhase.RUNNING, resolved.phase)
    }

    @Test
    fun approvalResolvedOfUnknownRequestKeepsSnapshot() {
        val snapshot = startedSnapshot().reduce(approvalRequired())

        assertEquals(snapshot, snapshot.approvalResolved("call-missing"))
    }

    @Test
    fun unknownCompactionPhaseMapsToUnknown() {
        val snapshot = startedSnapshot().reduce(
            AgentEvent.ContextCompaction(operationId = "compact-1", phase = "paused"),
        )

        assertEquals(AgentCompactionPhase.UNKNOWN, assertNotNull(snapshot.compaction).phase)
    }

    @Test
    fun retryClearsAtRoundBoundary() {
        val retrying = startedSnapshot()
            .reduce(AgentEvent.ModelRetryScheduled(1, 2, 3, 1_000, "RATE_LIMITED"))

        assertEquals(
            AgentRunRetry(round = 1, attempt = 2, maxAttempts = 3, delayMs = 1_000, reasonCode = "RATE_LIMITED"),
            assertNotNull(retrying.retry),
        )
        assertNull(retrying.reduce(AgentEvent.RoundStarted(1, 2)).retry)
    }

    @Test
    fun roundFinishedSettlesStreamingMessage() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "完成"))
            .reduce(AgentEvent.RoundFinished(1, "stop"))

        val assistant = snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>().single()
        assertFalse(assistant.streaming)
    }

    @Test
    fun runFinishedEntersTerminalPhaseAndDropsLateEvents() {
        val finished = startedSnapshot()
            .reduce(toolStarted())
            .reduce(AgentEvent.RunFinished(1, 4))

        assertEquals(AgentRunPhase.COMPLETED, finished.phase)
        assertTrue(finished.runningTools.isEmpty())
        assertEquals(finished, finished.reduce(toolFinished()))
        assertEquals(finished, finished.reduce(AgentEvent.UsageReceived(1, AgentTokenUsage(inputTokens = 10))))
    }

    @Test
    fun runFailedRecordsErrorAndClearsTransientState() {
        val failed = startedSnapshot()
            .reduce(toolStarted())
            .reduce(approvalRequired())
            .reduce(AgentEvent.RunFailed(1, "MODEL_ERROR", "服务商不可用", true))

        assertEquals(AgentRunPhase.FAILED, failed.phase)
        assertEquals(AgentRunError("MODEL_ERROR", "服务商不可用", true), failed.error)
        assertTrue(failed.runningTools.isEmpty())
        assertTrue(failed.pendingApprovals.isEmpty())
    }

    @Test
    fun cancelledReleasesApprovalsAndSettlesMessages() {
        val cancelled = startedSnapshot()
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "生成中"))
            .reduce(toolStarted())
            .reduce(approvalRequired())
            .reduce(AgentEvent.Cancelled(1))

        assertEquals(AgentRunPhase.CANCELLED, cancelled.phase)
        assertTrue(cancelled.pendingApprovals.isEmpty())
        assertTrue(cancelled.runningTools.isEmpty())
        assertFalse(cancelled.messages.filterIsInstance<AgentRunMessage.Assistant>().single().streaming)
    }

    @Test
    fun cancelledSnapshotHelperIgnoresTerminalPhase() {
        val completed = startedSnapshot().reduce(AgentEvent.RunFinished(1, 2))

        assertEquals(completed, completed.cancelled())
    }

    @Test
    fun pausedPhaseIsKeptByLaterEvents() {
        val paused = startedSnapshot().paused()

        assertEquals(AgentRunPhase.PAUSED, paused.phase)
        assertEquals(AgentRunPhase.PAUSED, paused.reduce(toolStarted()).phase)
        assertEquals(AgentRunPhase.PAUSED, paused.reduce(toolFinished()).phase)
        assertEquals(AgentRunPhase.RUNNING, paused.resumed().phase)
    }

    @Test
    fun completedWritesFinalContentIntoAssistantMessage() {
        val finished = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(AgentEvent.RunFinished(1, 4))

        val completed = finished.completed("完整正文")

        val assistant = completed.messages.filterIsInstance<AgentRunMessage.Assistant>().single()
        assertEquals("完整正文", assistant.text)
        assertFalse(assistant.streaming)
        assertEquals(AgentRunPhase.COMPLETED, completed.phase)
    }

    @Test
    fun completedIgnoredAfterCancellation() {
        val cancelled = startedSnapshot().reduce(AgentEvent.Cancelled(1))

        assertEquals(cancelled, cancelled.completed("迟到的正文"))
    }

    @Test
    fun launchingRebuildsSnapshotForNextRun() {
        val previous = startedSnapshot()
            .reduce(toolStarted())
            .reduce(AgentEvent.UsageReceived(1, AgentTokenUsage(inputTokens = 10)))
            .reduce(AgentEvent.RunFinished(1, 2))

        val next = previous.launching("第二条请求")

        assertEquals(AgentRunPhase.RUNNING, next.phase)
        assertEquals(listOf(AgentRunMessage.User("第二条请求")), next.messages)
        assertTrue(next.runningTools.isEmpty())
        assertTrue(next.pendingApprovals.isEmpty())
        assertEquals(0, next.usage.requestCount)
        assertNull(next.info)
        assertNull(next.error)
    }

    /** 新一轮起始快照不继承上一轮用户消息的展示图片。 */
    @Test
    fun launchingDoesNotInheritPreviousRunImages() {
        val first = AgentRunSnapshot().launching(
            prompt = "查看截图",
            userImages = listOf("data:image/jpeg;base64,first"),
        )
        val second = first.launching("继续描述")

        assertEquals(listOf("data:image/jpeg;base64,first"), first.userImages)
        assertTrue(second.userImages.isEmpty())
    }

    /** 模型启动事件保留本轮起始快照带来的展示图片。 */
    @Test
    fun runStartedKeepsLaunchingImages() {
        val snapshot = AgentRunSnapshot()
            .launching("查看截图", userImages = listOf("data:image/png;base64,second"))
            .reduce(runStartedEvent())

        assertEquals(listOf("data:image/png;base64,second"), snapshot.userImages)
    }

    @Test
    fun launchingWithBlankPromptKeepsMessageListEmpty() {
        assertTrue(startedSnapshot().launching("   ").messages.isEmpty())
    }

    /**
     * 构造已完成启动归约的快照。
     *
     * @return 运行中的快照
     * @author Joker.X
     */
    private fun startedSnapshot(): AgentRunSnapshot =
        AgentRunSnapshot().launching("打开设置").reduce(runStartedEvent())

    /**
     * 构造工具开始事件。
     *
     * @return 工具开始事件
     * @author Joker.X
     */
    private fun toolStarted(): AgentEvent.ToolStarted = AgentEvent.ToolStarted(
        round = 1,
        toolCallId = "call-1",
        name = "echo",
        argsPreview = "{}",
    )

    /**
     * 构造工具结束事件。
     *
     * @return 工具结束事件
     * @author Joker.X
     */
    private fun toolFinished(): AgentEvent.ToolFinished = AgentEvent.ToolFinished(
        round = 1,
        toolCallId = "call-1",
        name = "echo",
        resultSummary = "执行完成",
        imageCount = 0,
        imageBytes = 0,
        success = true,
    )

    /**
     * 构造审批需求事件。
     *
     * @return 审批需求事件
     * @author Joker.X
     */
    private fun approvalRequired(): AgentEvent.ToolApprovalRequired =
        AgentEvent.ToolApprovalRequired(
            round = 1,
            toolCallId = "call-1",
            name = "echo",
            argsPreview = "{}",
            requirement = LocalToolRequirement(rootRequirement = RootRequirement.REQUIRED),
        )

    @Test
    fun toolFinishedAccumulatesToolTimeAndScreenshotPath() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(1, 1))
            .reduce(toolStarted())
            .reduce(
                AgentEvent.ToolFinished(
                    round = 1,
                    toolCallId = "call-1",
                    name = "tap",
                    resultSummary = "已点击",
                    imageCount = 0,
                    imageBytes = 0,
                    success = true,
                    elapsedMs = 1_250L,
                    screenshotPath = "ai/conv-1/call-1.jpg",
                ),
            )

        val tool = snapshot.messages.filterIsInstance<AgentRunMessage.Tool>().single()
        assertEquals("ai/conv-1/call-1.jpg", tool.screenshotPath)
        assertEquals(1_250L, snapshot.usage.toolMs)
    }

    @Test
    fun runStartedKeepsPauseIssuedDuringLaunch() {
        val paused = startedSnapshot().copy(phase = AgentRunPhase.PAUSED)
        val reduced = paused.reduce(
            AgentEvent.RunStarted(
                initialImages = 0,
                initialImageBytes = 0,
                toolCount = 0,
                terminalTools = false,
            ),
        )
        assertEquals(AgentRunPhase.PAUSED, reduced.phase)
    }
}
