package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 任务判定测试。
 *
 * 覆盖层以「本轮是否在运行」判断通用运行态：聊天、工具调用与自动化操作都会点亮光圈并发布完成通知；
 * 纯压缩运行不产生运行态。工具是否存在只用于区分聊天与工具运行。
 *
 * @author Joker.X
 */
class AgentRunTaskGateTest {

    @Test
    fun idleSnapshotIsNotTask() {
        assertFalse(AgentRunSnapshot().taskInProgress())
        assertFalse(AgentRunSnapshot().executedTools())
    }

    @Test
    fun plainAnswerIsActiveRun() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 1,
            messages = listOf(
                AgentRunMessage.User("你好"),
                AgentRunMessage.Assistant(round = 1, text = "你好，我是妙手。", thinking = "", streaming = false),
            ),
        )
        assertTrue(snapshot.taskInProgress())
        assertFalse(snapshot.executedTools())
    }

    @Test
    fun contextCompactionIsNotTask() {
        val snapshot = AgentRunSnapshot(phase = AgentRunPhase.RUNNING, round = 1).reduce(
            AgentEvent.ContextCompaction(
                operationId = "compact-1",
                phase = AgentEvent.ContextCompaction.PHASE_COMPLETED,
                tokensBefore = 9000,
                tokensAfter = 3000,
                archiveId = "archive-1",
            ),
        )
        // 压缩是上下文操作，不是任务：既不算执行过工具，也不点亮光圈。
        val compact = snapshot.copy(isCompactRun = true)
        assertFalse(compact.taskInProgress())
        assertFalse(compact.executedTools())
    }

    @Test
    fun readOnlyToolCountsAsTask() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 1,
            messages = listOf(toolMessage("device_status", "电量 80%")),
        )
        assertTrue(snapshot.taskInProgress())
        assertTrue(snapshot.executedTools())
    }

    @Test
    fun webSearchCountsAsTask() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 1,
            messages = listOf(toolMessage("web_search", "结果 3 条")),
        )
        assertTrue(snapshot.taskInProgress())
    }

    @Test
    fun runningToolIsTask() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 2,
            runningTools = listOf(
                AgentRunningTool(
                    round = 2,
                    toolCallId = "t2",
                    name = "tap_element",
                    argsPreview = "index=3",
                    command = null,
                ),
            ),
        )
        assertTrue(snapshot.taskInProgress())
        assertTrue(snapshot.executedTools())
    }

    @Test
    fun pausedTaskStaysActive() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.PAUSED,
            round = 2,
            messages = listOf(toolMessage("swipe", "已滑动")),
        )
        assertTrue(snapshot.taskInProgress())
    }

    @Test
    fun terminalTaskIsNotActiveButRecorded() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            round = 2,
            messages = listOf(toolMessage("tap", "已点击")),
        )
        // 终态不再点亮光圈，但仍记录执行过工具，用于决定是否发布结果通知。
        assertFalse(snapshot.taskInProgress())
        assertTrue(snapshot.executedTools())
    }

    @Test
    fun pendingApprovalIsTask() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.AWAITING_APPROVAL,
            round = 2,
            pendingApprovals = listOf(
                AgentPendingApproval(
                    round = 2,
                    toolCallId = "t6",
                    toolName = "app_state_control",
                    argsPreview = "force-stop 微信",
                    requirement = LocalToolRequirement(RootRequirement.NONE),
                ),
            ),
        )
        assertTrue(snapshot.taskInProgress())
        assertTrue(snapshot.executedTools())
    }

    @Test
    fun overlaySnapshotMapsPhaseAndApproval() {
        val completed = AgentRunSnapshot(phase = AgentRunPhase.COMPLETED, round = 3)
            .toOverlaySnapshot()
        assertFalse(completed.running)
        assertEquals(AiRunOutcome.SUCCESS, completed.outcome)

        val failed = AgentRunSnapshot(phase = AgentRunPhase.FAILED, round = 3).toOverlaySnapshot()
        assertEquals(AiRunOutcome.FAILURE, failed.outcome)

        val cancelled = AgentRunSnapshot(phase = AgentRunPhase.CANCELLED).toOverlaySnapshot()
        assertEquals(AiRunOutcome.FAILURE, cancelled.outcome)

        val running = AgentRunSnapshot(phase = AgentRunPhase.RUNNING).toOverlaySnapshot()
        assertTrue(running.running)
        assertNull(running.outcome)

        val paused = AgentRunSnapshot(phase = AgentRunPhase.PAUSED).toOverlaySnapshot()
        assertTrue(paused.paused)
    }

    @Test
    fun overlaySnapshotCarriesFirstPendingApproval() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.AWAITING_APPROVAL,
            pendingApprovals = listOf(
                AgentPendingApproval(
                    round = 4,
                    toolCallId = "t7",
                    toolName = "type_text",
                    argsPreview = "text=hello",
                    requirement = LocalToolRequirement(RootRequirement.NONE),
                ),
            ),
        ).toOverlaySnapshot()
        assertEquals(4, snapshot.pendingConfirm?.step)
        assertEquals("type_text", snapshot.pendingConfirm?.description)
    }

    @Test
    fun reducerMarksTaskWhenToolStartsAndKeepsAfterFinish() {
        val started = AgentRunSnapshot().reduce(
            AgentEvent.RunStarted(initialImages = 0, initialImageBytes = 0, toolCount = 20, terminalTools = false),
        )
        // 通用运行态从 RunStarted 开始，聊天与工具运行都点亮。
        assertTrue(started.taskInProgress())

        val tapping = started.reduce(
            AgentEvent.ToolStarted(
                round = 1,
                toolCallId = "t8",
                name = "tap",
                argsPreview = "x=10,y=20",
                command = null,
            ),
        )
        assertTrue(tapping.taskInProgress())

        val finished = tapping.reduce(
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "t8",
                name = "tap",
                resultSummary = "已点击",
                success = true,
                sensitive = false,
                imageCount = 0,
                imageBytes = 0,
                command = null,
            ),
        )
        assertTrue(finished.taskInProgress())

        val done = finished.reduce(AgentEvent.RunFinished(round = 1, contentChars = 0))
        assertFalse(done.taskInProgress())
        assertTrue(done.executedTools())
    }

    @Test
    fun compactRunIsNotTaskEvenWithToolResults() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 1,
            messages = listOf(toolMessage("observe_screen", "已观察")),
            isCompactRun = true,
        )
        assertFalse(snapshot.taskInProgress())
        assertFalse(snapshot.executedTools())
    }

    @Test
    fun launchingCarriesCompactFlag() {
        assertTrue(AgentRunSnapshot().launching("压缩上下文", isCompactRun = true).isCompactRun)
        assertFalse(AgentRunSnapshot().launching("打开设置").isCompactRun)
    }

    @Test
    fun usageKeepsRunActiveWithoutTools() {
        val snapshot = AgentRunSnapshot(phase = AgentRunPhase.RUNNING, round = 1).reduce(
            AgentEvent.UsageReceived(
                round = 1,
                usage = AgentTokenUsage(inputTokens = 10, outputTokens = 20),
            ),
        )
        assertTrue(snapshot.taskInProgress())
        assertFalse(snapshot.executedTools())
    }

    /**
     * 构造一条工具结果消息。
     *
     * @param name 工具名
     * @param summary 结果摘要
     * @return 工具结果消息
     * @author Joker.X
     */
    private fun toolMessage(name: String, summary: String): AgentRunMessage.Tool = AgentRunMessage.Tool(
        round = 1,
        toolCallId = "call-" + name,
        toolName = name,
        summary = summary,
        success = true,
        sensitive = false,
        imageCount = 0,
        imageBytes = 0,
        command = null,
    )
}