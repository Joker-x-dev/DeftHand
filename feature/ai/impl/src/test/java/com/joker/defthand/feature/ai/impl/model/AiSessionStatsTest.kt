package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 会话累计统计测试。
 *
 * 覆盖轮数与步数口径、跨轮 Token 与耗时汇总、缓存命中率以及压缩回本估算的数据前提。
 *
 * @author Joker.X
 */
class AiSessionStatsTest {

    @Test
    fun turnsAndStepsFollowRequestCounting() {
        val entries = listOf(
            user("第一问"),
            assistant(
                stats = AiRunStats(inputTokens = 10L, outputTokens = 5L),
                tools = listOf(tool("call-1"), tool("call-2")),
            ),
            user("第二问"),
            assistant(stats = AiRunStats(inputTokens = 20L, outputTokens = 7L)),
        )

        val stats = sessionStatsOf(entries, AgentRunUsage())

        assertEquals(2, stats.turns)
        // 每轮一次首次请求，其余每次工具调用各产生一次后续请求。
        assertEquals(4, stats.steps)
    }

    @Test
    fun stepsStayConsistentWhenATurnHasNoAssistantReply() {
        val entries = listOf(
            user("第一问"),
            assistant(stats = null),
            user("第二问"),
            user("第三问"),
        )

        val stats = sessionStatsOf(entries, AgentRunUsage())

        assertEquals(3, stats.turns)
        assertEquals(3, stats.steps)
    }

    @Test
    fun tokensAndDurationsAggregateAcrossTurns() {
        val entries = listOf(
            user("第一问"),
            assistant(
                stats = AiRunStats(
                    llmMs = 800L,
                    toolMs = 200L,
                    ttftMs = 300L,
                    ttftSteps = 1,
                    decodeMs = 500L,
                    decodeTokens = 40,
                    inputTokens = 100L,
                    cachedTokens = 60L,
                    cacheWriteTokens = 20L,
                    outputTokens = 30L,
                    reasoningTokens = 10L,
                ),
            ),
            user("第二问"),
            assistant(
                stats = AiRunStats(
                    llmMs = 1_200L,
                    ttftMs = 400L,
                    ttftSteps = 2,
                    decodeMs = 1_000L,
                    decodeTokens = 80,
                    inputTokens = 300L,
                    cachedTokens = 100L,
                    outputTokens = 50L,
                ),
            ),
        )

        val stats = sessionStatsOf(entries, AgentRunUsage())

        assertEquals(2_000L, stats.llmMs)
        assertEquals(200L, stats.toolMs)
        assertEquals(700L, stats.ttftMs)
        assertEquals(3, stats.ttftSteps)
        assertEquals(233L, stats.averageTtftMs)
        assertEquals(1_500L, stats.decodeMs)
        assertEquals(120, stats.decodeTokens)
        assertEquals(80.0, stats.tokensPerSecond!!, 0.0001)
        assertEquals(400L, stats.inputTokens)
        assertEquals(160L, stats.cachedTokens)
        assertEquals(240L, stats.uncachedInputTokens)
        assertEquals(80L, stats.outputTokens)
        assertEquals(10L, stats.reasoningTokens)
        assertEquals(480L, stats.totalTokens)
    }

    @Test
    fun compactionPaybackUsesMeasuredTokens() {
        val stats = AiSessionStats(
            usageSteps = 3,
            compactionCount = 1,
            compactionSteps = 0,
            compactionInputTokens = 1_000L,
            compactionCachedTokens = 0L,
            compactionOutputTokens = 100L,
            compactionTokensBefore = 10_000,
            compactionTokensAfter = 2_000,
            postCompactionMissTokens = 1_000L,
        )

        // 一次性成本 = 0.9 × 1000 + 4 × 100 − 0.1 × 10000 = 1200；每步节省 = 8000 × 0.1 = 800。
        assertEquals(2, stats.paybackTurns)
        assertEquals(3, stats.stepsAfterCompaction)
        assertTrue(stats.paidBack)
    }

    @Test
    fun paybackStaysUnknownWithoutPostCompactionMeasurement() {
        val stats = AiSessionStats(
            usageSteps = 2,
            compactionCount = 1,
            compactionSteps = 0,
            compactionInputTokens = 1_000L,
            compactionOutputTokens = 100L,
            compactionTokensBefore = 10_000,
            compactionTokensAfter = 2_000,
        )

        assertNull(stats.paybackTurns)
        assertTrue(!stats.paidBack)
    }

    /**
     * 构造用户消息。
     *
     * @param text 输入文本
     * @return 用户消息
     * @author Joker.X
     */
    private fun user(text: String): AiChatEntry.User = AiChatEntry.User(key = text, text = text)

    /**
     * 构造助手消息。
     *
     * @param stats 本轮统计
     * @param tools 工具活动
     * @return 助手消息
     * @author Joker.X
     */
    private fun assistant(
        stats: AiRunStats?,
        tools: List<AiToolActivity> = emptyList(),
    ): AiChatEntry.Assistant = AiChatEntry.Assistant(
        key = "assistant-" + (stats?.inputTokens ?: 0L),
        body = AiAssistantBody(text = "回复", streaming = false, failed = false),
        thinking = null,
        tools = tools,
        toolSummary = null,
        status = AiAssistantStatus(phase = AiAssistantPhase.COMPLETED),
        stats = stats,
    )

    /**
     * 构造工具活动。
     *
     * @param callId 调用标识
     * @return 工具活动
     * @author Joker.X
     */
    private fun tool(callId: String): AiToolActivity = AiToolActivity(
        key = callId,
        toolName = "tap",
        summary = "ok",
        state = AiToolState.SUCCEEDED,
    )
}
