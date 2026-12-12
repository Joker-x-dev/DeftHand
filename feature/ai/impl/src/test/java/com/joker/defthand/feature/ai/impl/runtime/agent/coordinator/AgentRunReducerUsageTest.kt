package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent.AssistantBlockKind
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 运行用量归约测试。
 *
 * 覆盖每轮用量归属、连续轮次互不覆盖与压缩请求的单独累计。
 *
 * @author Joker.X
 */
class AgentRunReducerUsageTest {

    @Test
    fun usageIsRecordedOnItsOwnRoundWithoutOverwritingEarlierRounds() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.RoundStarted(round = 1, messageCount = 1))
            .reduce(AgentEvent.AssistantBlockDelta(1, AssistantBlockKind.TEXT, 0, 2, "第一轮"))
            .reduce(
                AgentEvent.UsageReceived(
                    round = 1,
                    usage = AgentTokenUsage(inputTokens = 100, outputTokens = 20, llmMs = 800),
                ),
            )
            .reduce(AgentEvent.RoundStarted(round = 2, messageCount = 1))
            .reduce(AgentEvent.AssistantBlockDelta(2, AssistantBlockKind.TEXT, 0, 2, "第二轮"))
            .reduce(
                AgentEvent.UsageReceived(
                    round = 2,
                    usage = AgentTokenUsage(inputTokens = 300, outputTokens = 40, llmMs = 1_500),
                ),
            )

        val assistants = snapshot.messages.filterIsInstance<AgentRunMessage.Assistant>()
        assertEquals(2, assistants.size)
        assertEquals(800L, assistants[0].usage?.llmMs)
        assertEquals(100, assistants[0].usage?.inputTokens)
        assertEquals(1_500L, assistants[1].usage?.llmMs)
        assertEquals(300, assistants[1].usage?.inputTokens)
        // 运行累计仍为两次上报之和。
        assertEquals(2_300L, snapshot.usage.llmMs)
        assertEquals(400L, snapshot.usage.inputTokens)
        assertEquals(2, snapshot.usage.steps)
    }

    @Test
    fun completedCompactionAccumulatesSessionCompactionUsage() {
        val compacted = startedSnapshot()
            .reduce(
                AgentEvent.UsageReceived(
                    round = 1,
                    usage = AgentTokenUsage(inputTokens = 2_000, cachedTokens = 0, outputTokens = 20),
                ),
            )
            .reduce(
                AgentEvent.ContextCompaction(
                    operationId = "compact-1",
                    phase = AgentEvent.ContextCompaction.PHASE_COMPLETED,
                    tokensBefore = 10_000,
                    tokensAfter = 2_000,
                    archiveId = "archive-1",
                    usage = AgentTokenUsage(inputTokens = 900, cachedTokens = 100, outputTokens = 50),
                ),
            )
            .reduce(
                AgentEvent.UsageReceived(
                    round = 2,
                    usage = AgentTokenUsage(inputTokens = 300, cachedTokens = 0, outputTokens = 10),
                ),
            )

        assertEquals(1, compacted.usage.compactionCount)
        assertEquals(900L, compacted.usage.compactionInputTokens)
        assertEquals(100L, compacted.usage.compactionCachedTokens)
        assertEquals(50L, compacted.usage.compactionOutputTokens)
        assertEquals(10_000, compacted.usage.compactionTokensBefore)
        assertEquals(2_000, compacted.usage.compactionTokensAfter)
        assertTrue(compacted.usage.compactionUsageReported)
        assertEquals(300L, compacted.usage.postCompactionMissTokens)
        assertEquals(300L, compacted.usage.prefixMissTokens)
    }

    @Test
    fun failedCompactionDoesNotAccumulateUsage() {
        val failed = startedSnapshot().reduce(
            AgentEvent.ContextCompaction(
                operationId = "compact-1",
                phase = AgentEvent.ContextCompaction.PHASE_FAILED,
                tokensBefore = 10_000,
                reasonCode = "CONTEXT_COMPACTION_FAILED",
                usage = AgentTokenUsage(inputTokens = 900),
            ),
        )

        assertEquals(0, failed.usage.compactionCount)
        assertEquals(0L, failed.usage.compactionInputTokens)
    }

    @Test
    fun usageAccumulatesAcrossReports() {
        val snapshot = startedSnapshot()
            .reduce(AgentEvent.UsageReceived(1, AgentTokenUsage(contextTokens = 100, inputTokens = 10, outputTokens = 3)))
            .reduce(
                AgentEvent.UsageReceived(
                    round = 2,
                    usage = AgentTokenUsage(
                        contextTokens = 200,
                        inputTokens = 20,
                        outputTokens = 4,
                        reasoningTokens = 6,
                        cachedTokens = 8,
                        cacheWriteTokens = 9,
                        llmMs = 300,
                        toolMs = 40,
                    ),
                ),
            )

        assertEquals(
            AgentRunUsage(
                contextTokens = 200,
                steps = 2,
                requestCount = 2,
                inputTokens = 30,
                outputTokens = 7,
                reasoningTokens = 6,
                cachedTokens = 8,
                cacheWriteTokens = 9,
                llmMs = 300,
                toolMs = 40,
            ),
            snapshot.usage,
        )
    }

    @Test
    fun compactionRecordsPhaseWithoutMixingRunUsage() {
        val snapshot = startedSnapshot().reduce(
            AgentEvent.ContextCompaction(
                operationId = "compact-1",
                phase = AgentEvent.ContextCompaction.PHASE_COMPLETED,
                tokensBefore = 900,
                tokensAfter = 120,
                archiveId = "archive-1",
                usage = AgentTokenUsage(inputTokens = 900, requestKind = AgentTokenUsage.REQUEST_KIND_COMPACTION),
            ),
        )

        val compaction = assertNotNull(snapshot.compaction)
        assertEquals(AgentCompactionPhase.COMPLETED, compaction.phase)
        assertEquals(900, compaction.tokensBefore)
        assertEquals(120, compaction.tokensAfter)
        assertEquals("archive-1", compaction.archiveId)
        assertNotNull(compaction.usage)
        // 压缩请求的用量单列，不与对话用量累计
        assertEquals(0, snapshot.usage.requestCount)
    }

    /**
     * 构造已完成启动归约的快照。
     *
     * @return 运行中的快照
     * @author Joker.X
     */
    private fun startedSnapshot(): AgentRunSnapshot =
        AgentRunSnapshot().launching("打开设置").reduce(
            AgentEvent.RunStarted(
                initialImages = 0,
                initialImageBytes = 0,
                toolCount = 0,
                terminalTools = false,
            ),
        )
}
