package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.AiAssistantBody
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiAssistantStatus
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.model.AiToolSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 过程弹层汇总口径测试。
 *
 * 汇总的模型耗时与操作耗时直接来自对话流统计，总耗时为两者之和；步数、完成数与推理明细
 * 必须与统计卡一致。
 *
 * @author Joker.X
 */
class AiChatProcessAdapterTest {

    @Test
    fun summaryUsesModelAndActionTimeFromStats() {
        val entry = AiChatEntry.Assistant(
            key = "assistant",
            body = AiAssistantBody(text = "完成", streaming = false, failed = false),
            thinking = null,
            tools = listOf(
                tool("tap", AiToolState.SUCCEEDED),
                tool("type_text", AiToolState.FAILED),
                tool("observe_screen", AiToolState.RUNNING),
            ),
            toolSummary = AiToolSummary(
                key = "tools",
                total = 3,
                succeeded = 1,
                failed = 1,
                running = 1,
                waitingApproval = 0,
                inputTokens = 120,
                outputTokens = 30,
                reasoningTokens = 12,
                cachedTokens = 80,
                modelMs = 9_000L,
                toolMs = 2_500L,
            ),
            status = AiAssistantStatus(
                phase = AiAssistantPhase.COMPLETED,
                toolCount = 3,
                completedToolCount = 2,
            ),
        )

        val summary = AiChatProcessAdapter.summaryOf(entry)

        assertEquals(11_500L, summary.totalMs)
        assertEquals(9_000L, summary.modelMs)
        assertEquals(2_500L, summary.actionMs)
        assertEquals(3, summary.stepCount)
        assertEquals(2, summary.actionCalls)
        assertEquals(12, summary.reasoningTokens)
        assertEquals(120, summary.inputTokens)
        assertEquals(30, summary.outputTokens)
        assertEquals(80, summary.cachedTokens)
    }

    /**
     * 构造工具活动。
     *
     * @param name 工具名
     * @param state 工具状态
     * @return 工具活动
     * @author Joker.X
     */
    private fun tool(name: String, state: AiToolState): AiToolActivity = AiToolActivity(
        key = name,
        toolName = name,
        summary = "结果",
        state = state,
    )
}
