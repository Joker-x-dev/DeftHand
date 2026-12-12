package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent.AssistantBlockKind
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 运行耗时实测器测试。
 *
 * 覆盖模型耗时、首字延迟与解码耗时的测量，验证后续轮次不会改写已上报的耗时，以及工具耗时
 * 只归集到随后的用量上报。
 *
 * @author Joker.X
 */
class AgentRunTimingTest {

    /** 可控时钟。 */
    private var now = 0L

    /** 被测实测器。 */
    private val timing = AgentRunTiming { now }

    @Test
    fun measuresModelFirstTokenAndDecodeDurations() {
        timing.enrich(AgentEvent.RoundStarted(round = 1, messageCount = 1))
        now = 120L
        timing.enrich(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "你好"))
        now = 900L

        val measured = reportedUsage(round = 1, usage = AgentTokenUsage(inputTokens = 10, outputTokens = 5))

        assertEquals(900L, measured.llmMs)
        assertEquals(120L, measured.ttftMs)
        assertEquals(1, measured.ttftSteps)
        assertEquals(780L, measured.decodeMs)
        assertEquals(5, measured.decodeTokens)
    }

    @Test
    fun laterRoundKeepsEarlierRoundMeasurements() {
        timing.enrich(AgentEvent.RoundStarted(round = 1, messageCount = 1))
        now = 100L
        timing.enrich(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "第一轮"))
        now = 400L
        val first = reportedUsage(round = 1, usage = AgentTokenUsage(outputTokens = 3))

        now = 1_000L
        timing.enrich(AgentEvent.RoundStarted(round = 2, messageCount = 1))
        now = 1_100L
        timing.enrich(AgentEvent.AssistantBlockDelta(2, AssistantBlockKind.TEXT, 0, 2, "第二轮"))
        now = 1_600L
        val second = reportedUsage(round = 2, usage = AgentTokenUsage(outputTokens = 4))

        assertEquals(400L, first.llmMs)
        assertEquals(100L, first.ttftMs)
        assertEquals(300L, first.decodeMs)
        assertEquals(600L, second.llmMs)
        assertEquals(100L, second.ttftMs)
        assertEquals(500L, second.decodeMs)
    }

    @Test
    fun toolDurationIsAttachedToFollowingUsageReport() {
        timing.enrich(AgentEvent.RoundStarted(round = 1, messageCount = 1))
        now = 10L
        timing.enrich(
            AgentEvent.ToolStarted(round = 1, toolCallId = "call-1", name = "tap", argsPreview = "{}"),
        )
        now = 110L
        timing.enrich(
            AgentEvent.ToolFinished(
                round = 1,
                toolCallId = "call-1",
                name = "tap",
                resultSummary = "ok",
                imageCount = 0,
                imageBytes = 0,
                success = true,
            ),
        )
        now = 250L

        val measured = reportedUsage(round = 1, usage = AgentTokenUsage(inputTokens = 5))

        assertEquals(100L, measured.toolMs)
        assertEquals(250L, measured.llmMs)
        // 没有正文或思考分片时不臆造首字延迟。
        assertNull(measured.ttftMs)
        assertNull(measured.decodeMs)
    }

    @Test
    fun unreportedTimingStaysUnknownWithoutTokens() {
        timing.enrich(AgentEvent.RoundStarted(round = 1, messageCount = 1))
        now = 80L
        timing.enrich(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.THINKING, 0, 2, "思考"))
        now = 200L

        val measured = reportedUsage(round = 1, usage = AgentTokenUsage(llmMs = 999L))

        // 服务商已上报的耗时优先，不被实测值覆盖。
        assertEquals(999L, measured.llmMs)
        assertEquals(80L, measured.ttftMs)
        assertEquals(120L, measured.decodeMs)
    }

    /**
     * 送出一条用量事件并返回补全后的用量。
     *
     * @param round 轮次
     * @param usage 原始用量
     * @return 补全耗时后的用量
     * @author Joker.X
     */
    private fun reportedUsage(round: Int, usage: AgentTokenUsage): AgentTokenUsage {
        val event = timing.enrich(AgentEvent.UsageReceived(round, usage))
        return (event as AgentEvent.UsageReceived).usage
    }
}
