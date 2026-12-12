package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunError
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunningTool
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentThinkingBlock
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentThinkingTimingSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 运行快照到消息模型的转换测试。
 *
 * 覆盖轮次聚合、流式键稳定性、思考与工具详情、运行工具与审批、失败状态以及用量映射。
 *
 * @author Joker.X
 */
class AiChatSnapshotMapperTest {

    @Test
    fun emptySnapshotMapsToEmptyList() {
        assertTrue(AiChatSnapshotMapper.map(AgentRunSnapshot(), runToken = 1L).isEmpty())
    }

    @Test
    fun userAndStreamingAssistantProduceTwoEntries() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("打开设置"),
                AgentRunMessage.Assistant(round = 1, text = "正在打开", thinking = "", streaming = true),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 3L)

        val user = assertIs<AiChatEntry.User>(entries[0])
        assertEquals("打开设置", user.text)
        val assistant = assertIs<AiChatEntry.Assistant>(entries[1])
        assertEquals("run-3-turn-0-assistant", assistant.key)
        assertEquals("正在打开", assistant.body.text)
        assertTrue(assistant.body.streaming)
        assertNull(assistant.thinking)
        assertNull(assistant.toolSummary)
        assertFalse(assistant.hasDetails)
    }

    @Test
    fun thinkingBlocksBecomeSeparateEntriesWithDurations() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("想一想"),
                AgentRunMessage.Assistant(
                    round = 1,
                    text = "完成",
                    thinking = "第一段第二段",
                    streaming = false,
                    thinkingBlocks = listOf(
                        AgentThinkingBlock(index = 0, text = "第一段", streaming = false, elapsedMs = 1_200L),
                        AgentThinkingBlock(index = 1, text = "第二段", streaming = false, elapsedMs = 800L),
                    ),
                ),
            ),
        )

        val assistant = AiChatSnapshotMapper.map(snapshot, 1L)
            .filterIsInstance<AiChatEntry.Assistant>()
            .single()

        assertEquals(2, assistant.thinking?.count)
        assertEquals(listOf("第一段", "第二段"), assistant.thinkingEntries.map { entry -> entry.text })
        assertEquals(listOf(1_200L, 800L), assistant.thinkingEntries.map { entry -> entry.elapsedMs })
        assertTrue(assistant.thinkingEntries.all { entry -> !entry.streaming })
        assertEquals(AiThinkingTimingSource.Runtime, assistant.thinkingEntries.first().timingSource)
    }

    @Test
    fun thinkingAndToolsBecomeDetails() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("打开设置"),
                AgentRunMessage.Assistant(round = 1, text = "", thinking = "先找到设置入口", streaming = false),
                AgentRunMessage.Tool(
                    round = 1,
                    toolCallId = "call-1",
                    toolName = "tap",
                    summary = "已点击设置",
                    success = true,
                    sensitive = false,
                    imageCount = 0,
                    imageBytes = 0,
                    command = null,
                ),
            ),
            usage = AgentRunUsage(inputTokens = 120L, outputTokens = 30L, llmMs = 900L),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatSnapshotMapper.map(snapshot, 1L)[1])

        assertTrue(assistant.hasDetails)
        assertTrue(assistant.hasStatus)
        assertEquals("先找到设置入口", assistant.thinkingEntries.single().text)
        assertEquals(1, assistant.tools.size)
        assertEquals(AiToolState.SUCCEEDED, assistant.tools.single().state)
        assertEquals(1, assertNotNull(assistant.toolSummary).total)
        assertEquals("run-1-turn-0-thinking", assistant.thinking?.key)
        assertEquals("run-1-turn-0-tool-call-1", assistant.tools.single().key)
    }

    @Test
    fun toolScreenshotPathBecomesActivityImagePath() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("点一下"),
                AgentRunMessage.Tool(
                    round = 1,
                    toolCallId = "call-1",
                    toolName = "tap",
                    summary = "已点击",
                    success = true,
                    sensitive = false,
                    imageCount = 0,
                    imageBytes = 0,
                    command = null,
                    screenshotPath = "ai/conv-1/call-1.jpg",
                ),
            ),
        )

        val assistant = AiChatSnapshotMapper.map(snapshot, 1L)
            .filterIsInstance<AiChatEntry.Assistant>()
            .single()

        assertEquals("ai/conv-1/call-1.jpg", assistant.tools.single().imagePath)
    }

    @Test
    fun runningToolsAndApprovalsJoinLastTurn() {
        val approval = AgentPendingApproval(
            round = 1,
            toolCallId = "call-approval",
            toolName = "set_setting",
            argsPreview = "{}",
            requirement = LocalToolRequirement(RootRequirement.NONE),
        )
        val running = AgentRunningTool(
            round = 1,
            toolCallId = "call-running",
            name = "tap",
            argsPreview = "{\"x\":1}",
            command = null,
        )
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.AWAITING_APPROVAL,
            messages = listOf(
                AgentRunMessage.User("打开设置"),
                AgentRunMessage.Assistant(round = 1, text = "", thinking = "需要确认", streaming = false),
            ),
            runningTools = listOf(running),
            pendingApprovals = listOf(approval),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatSnapshotMapper.map(snapshot, 2L)[1])

        assertEquals(2, assistant.tools.size)
        assertEquals(AiToolState.RUNNING, assistant.tools.first().state)
        assertEquals(AiToolState.WAITING_APPROVAL, assistant.tools.last().state)
        assertEquals(AiAssistantPhase.AWAITING_APPROVAL, assistant.status.phase)
        assertEquals(2, assistant.status.runningToolCount)
    }

    @Test
    fun failedRunExposesErrorAndFailurePhase() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.FAILED,
            messages = listOf(
                AgentRunMessage.User("打开设置"),
                AgentRunMessage.Assistant(round = 1, text = "", thinking = "无法继续", streaming = false),
            ),
            error = AgentRunError(code = "MODEL_ERROR", message = "模型请求失败", retryable = true),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatSnapshotMapper.map(snapshot, 4L)[1])

        assertTrue(assistant.body.failed)
        assertEquals("模型请求失败", assistant.error)
        assertEquals(AiAssistantPhase.FAILED, assistant.status.phase)
    }

    @Test
    fun keysStayStableAcrossStreamingUpdates() {
        val first = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("你好"),
                AgentRunMessage.Assistant(round = 1, text = "你", thinking = "", streaming = true),
            ),
        )
        val second = first.copy(
            messages = listOf(
                AgentRunMessage.User("你好"),
                AgentRunMessage.Assistant(round = 1, text = "你好", thinking = "", streaming = true),
            ),
        )

        val firstEntries = AiChatSnapshotMapper.map(first, runToken = 8L)
        val secondEntries = AiChatSnapshotMapper.map(second, runToken = 8L)

        assertEquals(firstEntries.map { it.key }, secondEntries.map { it.key })
        assertEquals("你好", assertIs<AiChatEntry.Assistant>(secondEntries[1]).body.text)
    }

    @Test
    fun historicalTurnStaysCompleted() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("第一轮"),
                AgentRunMessage.Assistant(round = 1, text = "第一轮完成", thinking = "", streaming = false),
                AgentRunMessage.User("第二轮"),
                AgentRunMessage.Assistant(round = 2, text = "处理中", thinking = "", streaming = true),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, 5L)

        val firstAssistant = assertIs<AiChatEntry.Assistant>(entries[1])
        val secondAssistant = assertIs<AiChatEntry.Assistant>(entries[3])
        assertEquals(AiAssistantPhase.COMPLETED, firstAssistant.status.phase)
        assertFalse(firstAssistant.body.streaming)
        assertEquals(AiAssistantPhase.WORKING, secondAssistant.status.phase)
        assertTrue(secondAssistant.body.streaming)
    }

    @Test
    fun usageMapsToRunStatsFromRoundUsage() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("你好"),
                AgentRunMessage.Assistant(
                    round = 1,
                    text = "你好",
                    thinking = "",
                    streaming = false,
                    usage = AgentTokenUsage(
                        contextTokens = 18_000,
                        inputTokens = 1_200,
                        outputTokens = 300,
                        reasoningTokens = 80,
                        cachedTokens = 900,
                        cacheWriteTokens = 40,
                        llmMs = 2_500L,
                        toolMs = 300L,
                    ),
                ),
            ),
            usage = AgentRunUsage(
                contextTokens = 18_000,
                requestCount = 2,
                inputTokens = 1_200L,
                outputTokens = 300L,
                reasoningTokens = 80L,
                cachedTokens = 900L,
                cacheWriteTokens = 40L,
                llmMs = 2_500L,
                toolMs = 300L,
            ),
        )

        val stats = assertNotNull(
            assertIs<AiChatEntry.Assistant>(AiChatSnapshotMapper.map(snapshot, 6L)[1]).stats,
        )

        assertEquals(2_500L, stats.llmMs)
        assertEquals(300L, stats.toolMs)
        assertEquals(1_200L, stats.inputTokens)
        assertEquals(300L, stats.outputTokens)
        assertEquals(900L, stats.cachedTokens)
        assertEquals(18_000, stats.contextTokens)
        assertEquals(1, stats.requestCount)
        assertNull(stats.ttftMs)
        assertNull(stats.tokensPerSecond)
    }

    @Test
    fun eachTurnKeepsItsOwnStatsInsteadOfTheLatestRound() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("第一问"),
                AgentRunMessage.Assistant(
                    round = 1,
                    text = "第一答",
                    thinking = "",
                    streaming = false,
                    usage = AgentTokenUsage(inputTokens = 100, outputTokens = 20, llmMs = 800L),
                ),
                AgentRunMessage.User("第二问"),
                AgentRunMessage.Assistant(
                    round = 2,
                    text = "第二答",
                    thinking = "",
                    streaming = false,
                    usage = AgentTokenUsage(inputTokens = 300, outputTokens = 40, llmMs = 1_500L),
                ),
            ),
            usage = AgentRunUsage(inputTokens = 400L, outputTokens = 60L, llmMs = 2_300L),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, 8L)
        val first = assertNotNull(assertIs<AiChatEntry.Assistant>(entries[1]).stats)
        val second = assertNotNull(assertIs<AiChatEntry.Assistant>(entries[3]).stats)

        assertEquals(800L, first.llmMs)
        assertEquals(100L, first.inputTokens)
        assertEquals(1_500L, second.llmMs)
        assertEquals(300L, second.inputTokens)
    }

    @Test
    fun nonImageAttachmentsAppendToPrompt() {
        val prompt = listOf(
            AiComposerAttachment.File("file", "notes.txt", "content://notes"),
            AiComposerAttachment.Folder("folder", "docs", "content://docs"),
            AiComposerAttachment.Path("path", "log.txt", "/sdcard/log.txt"),
        ).withPrompt("查看附件")

        assertTrue(prompt.contains("notes.txt"))
        assertTrue(prompt.contains("content://notes"))
        assertTrue(prompt.contains("docs"))
        assertTrue(prompt.contains("/sdcard/log.txt"))
    }
}
