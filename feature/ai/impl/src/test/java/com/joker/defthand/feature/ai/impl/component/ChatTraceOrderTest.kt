package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 过程时间线与状态行测试。
 *
 * 覆盖思考与工具按发生顺序混排、同序号时的稳定顺序、状态行阶段切换与累计耗时。
 *
 * @author Joker.X
 */
class ChatTraceOrderTest {

    @Test
    fun thinkingAndToolsMergeByOrder() {
        val entries = listOf(thinking("t1", order = 0), thinking("t2", order = 5))
        val tools = listOf(tool("tool1", order = 2))

        val steps = mergeTraceSteps(entries = entries, tools = tools)

        assertEquals(3, steps.size)
        assertEquals("thinking:t1", steps[0].label())
        assertEquals("tool:tool1", steps[1].label())
        assertEquals("thinking:t2", steps[2].label())
    }

    @Test
    fun equalOrderKeepsThinkingFirst() {
        val steps = mergeTraceSteps(
            entries = listOf(thinking("t1", order = 3)),
            tools = listOf(tool("tool1", order = 3)),
        )

        assertEquals("thinking:t1", steps[0].label())
        assertEquals("tool:tool1", steps[1].label())
    }

    @Test
    fun statusKindFollowsPhase() {
        assertEquals(TraceStatusKind.RUNNING, traceStatusKind(AiAssistantPhase.THINKING, active = true))
        assertEquals(TraceStatusKind.RUNNING, traceStatusKind(AiAssistantPhase.WORKING, active = true))
        assertEquals(TraceStatusKind.PAUSED, traceStatusKind(AiAssistantPhase.PAUSED, active = true))
        assertEquals(TraceStatusKind.DONE, traceStatusKind(AiAssistantPhase.COMPLETED, active = false))
        assertEquals(TraceStatusKind.FAILED, traceStatusKind(AiAssistantPhase.FAILED, active = false))
        assertEquals(TraceStatusKind.CANCELLED, traceStatusKind(AiAssistantPhase.CANCELLED, active = false))
    }

    @Test
    fun runControlsExposePauseToggle() {
        val running = com.joker.defthand.feature.ai.impl.component.AiRunControls(
            phase = com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase.RUNNING,
        )
        val paused = com.joker.defthand.feature.ai.impl.component.AiRunControls(
            phase = com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase.PAUSED,
        )

        // 输入框停止按钮据此在暂停与继续之间切换，两侧状态都可触达。
        org.junit.Assert.assertTrue(running.isActive)
        org.junit.Assert.assertFalse(running.isPaused)
        org.junit.Assert.assertTrue(paused.isActive)
        org.junit.Assert.assertTrue(paused.isPaused)
    }

    /**
     * 构造思考条目。
     *
     * @param key 标识
     * @param order 出现顺序
     * @param elapsedMs 耗时
     * @return 思考条目
     * @author Joker.X
     */
    private fun thinking(key: String, order: Int, elapsedMs: Long? = null): AiThinkingEntry =
        AiThinkingEntry(
            key = key,
            index = order,
            text = "思考",
            streaming = false,
            elapsedMs = elapsedMs,
            order = order,
        )

    /**
     * 构造工具活动。
     *
     * @param key 标识
     * @param order 出现顺序
     * @return 工具活动
     * @author Joker.X
     */
    private fun tool(key: String, order: Int): AiToolActivity = AiToolActivity(
        key = key,
        toolName = "tap",
        summary = "",
        state = AiToolState.SUCCEEDED,
        order = order,
    )

    /**
     * 步骤的稳定标识。
     *
     * @return 标识
     * @author Joker.X
     */
    private fun ChatTraceStep.label(): String = when (this) {
        is ChatTraceStep.Thinking -> "thinking:" + entry.key
        is ChatTraceStep.Tool -> "tool:" + activity.key
    }
}
