package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 子代理步进跟踪测试。
 *
 * 核对工具调用计数、当前动作、思考与工具步骤状态、输出回收与终态：运行结束后快照进入终态，
 * 失败时保留部分输出，取消与失败区分。
 *
 * @author Joker.X
 */
class SubagentStepTrackerTest {

    /** 构造待测跟踪器。 */
    private fun tracker(): SubagentStepTracker = SubagentStepTracker(
        subagentId = "sub-1",
        profileName = "explore",
        description = "检索证据",
        task = "找出崩溃日志中的异常堆栈",
    )

    /** 工具调用次数与步骤状态随事件推进。 */
    @Test
    fun `工具调用计数与步骤终态`() {
        val tracker = tracker()
        tracker.onEvent(AgentEvent.RunStarted(0, 0, 3, false))
        tracker.onEvent(AgentEvent.RoundStarted(1, 2))
        tracker.onEvent(
            AgentEvent.ToolStarted(1, "call-1", "grep_files", "{\"query\":\"crash\"}"),
        )
        assertEquals(1, tracker.toolCallCount())
        assertEquals("调用 grep_files", tracker.snapshot().currentAction)

        tracker.onEvent(
            AgentEvent.ToolFinished(1, "call-1", "grep_files", "命中 2 行", 0, 0, success = true),
        )
        val step = tracker.snapshot().steps.first { item -> item.kind == SubagentStepKind.TOOL }
        assertEquals(SubagentStepStatus.SUCCESS, step.status)
        assertTrue(step.detail.contains("命中 2 行"))
    }

    /** 思考增量聚合到同一步骤并累计 Token。 */
    @Test
    fun `思考步骤与用量累计`() {
        val tracker = tracker()
        tracker.onEvent(
            AgentEvent.AssistantBlockDelta(1, AgentEvent.AssistantBlockKind.THINKING, 0, 2, "先看"),
        )
        tracker.onEvent(
            AgentEvent.AssistantBlockDelta(1, AgentEvent.AssistantBlockKind.THINKING, 0, 2, "日志"),
        )
        tracker.onEvent(
            AgentEvent.AssistantBlockEnd(
                round = 1,
                kind = AgentEvent.AssistantBlockKind.THINKING,
                index = 0,
                contentChars = 2,
            ),
        )
        tracker.onEvent(AgentEvent.UsageReceived(1, AgentTokenUsage(inputTokens = 12, outputTokens = 7)))
        val snapshot = tracker.snapshot()
        val thinking = snapshot.steps.single()
        assertEquals("先看日志", thinking.detail)
        assertEquals(SubagentStepStatus.SUCCESS, thinking.status)
        assertEquals(12, snapshot.inputTokens)
        assertEquals(7, snapshot.outputTokens)
        assertNull(snapshot.error)
    }

    /** 完成时写入输出并进入终态。 */
    @Test
    fun `完成时写入输出`() {
        val tracker = tracker()
        tracker.onEvent(AgentEvent.RoundStarted(1, 2))
        tracker.onEvent(AgentEvent.RunFinished(1, 4))
        tracker.markCompleted("结论正文")
        val snapshot = tracker.snapshot()
        assertEquals(SubagentStatus.COMPLETED, snapshot.status)
        assertEquals("结论正文", snapshot.output)
        assertTrue(snapshot.finished)
        assertTrue(snapshot.currentAction.contains("完成"))
    }

    /** 失败时保留部分输出并记录原因。 */
    @Test
    fun `失败保留部分输出`() {
        val tracker = tracker()
        tracker.onEvent(AgentEvent.RoundStarted(1, 2))
        tracker.onEvent(
            AgentEvent.AssistantBlockDelta(1, AgentEvent.AssistantBlockKind.TEXT, 0, 2, "已经找到"),
        )
        tracker.onEvent(AgentEvent.RunFailed(1, "MODEL_FAILED", "服务商返回错误", retryable = true))
        val snapshot = tracker.snapshot()
        assertEquals(SubagentStatus.FAILED, snapshot.status)
        assertEquals("服务商返回错误", snapshot.error)
        assertTrue(snapshot.output.contains("已经找到"))
    }

    /** 取消状态与失败状态可区分。 */
    @Test
    fun `取消与失败可区分`() {
        val tracker = tracker()
        tracker.onEvent(AgentEvent.Cancelled(1))
        assertEquals(SubagentStatus.CANCELLED, tracker.status())
        tracker.markCancelled()
        assertEquals(SubagentStatus.CANCELLED, tracker.snapshot().status)
    }

    /** 步骤数量与详情长度受上限约束。 */
    @Test
    fun `步骤与详情受长度上限约束`() {
        val tracker = tracker()
        val longDetail = "x".repeat(5_000)
        repeat(80) { index ->
            tracker.onEvent(AgentEvent.ToolStarted(index, "call-" + index, "read_file", longDetail))
        }
        val snapshot = tracker.snapshot()
        assertEquals(48, snapshot.steps.size)
        assertTrue(snapshot.steps.all { step -> step.detail.length <= 2_000 })
        assertEquals(80, snapshot.toolCalls)
    }
}
