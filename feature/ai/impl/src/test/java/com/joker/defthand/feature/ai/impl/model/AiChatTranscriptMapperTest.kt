package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageStatuses
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunError
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentThinkingBlock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed

/**
 * 运行快照与消息表之间的双向转换测试。
 *
 * 覆盖行生成（类型、顺序号、工具字段、用量挂载、失败提示）、历史还原（轮次聚合、思考合并、
 * 工具活动与统计重建）以及落库后重新读取的一致性。
 *
 * @author Joker.X
 */
class AiChatTranscriptMapperTest {

    /**
     * 空快照不产生任何消息行。
     */
    @Test
    fun emptySnapshotProducesNoRows() {
        assertTrue(
            AiChatTranscriptMapper.toRows("conv", 0, AgentRunSnapshot()).isEmpty(),
        )
    }

    /**
     * 用户、助手与工具消息各占一行，顺序号从起始值连续递增。
     */
    @Test
    fun messagesBecomeRowsWithConsecutiveIndexes() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            round = 1,
            messages = listOf(
                AgentRunMessage.User("打开蓝牙"),
                AgentRunMessage.Assistant(round = 1, text = "正在打开", thinking = "先看开关", streaming = false),
                AgentRunMessage.Tool(
                    round = 1,
                    toolCallId = "call-1",
                    toolName = "tap",
                    summary = "已点击",
                    success = true,
                    sensitive = false,
                    imageCount = 1,
                    imageBytes = 2048,
                    command = "adb shell input tap 1 2",
                ),
            ),
        )

        val rows = AiChatTranscriptMapper.toRows("conv", 5, snapshot)

        assertEquals(listOf(5, 6, 7), rows.map { it.sortIndex })
        assertEquals(
            listOf(AiMessageTypes.USER, AiMessageTypes.ASSISTANT, AiMessageTypes.TOOL),
            rows.map { it.type },
        )
        assertEquals("打开蓝牙", rows[0].content)
        assertEquals("正在打开", rows[1].content)
        assertEquals("先看开关", rows[1].reasoningContent)
        val tool = rows[2]
        assertEquals("call-1", tool.toolCallId)
        assertEquals("tap", tool.toolName)
        assertEquals("succeeded", tool.toolStatus)
        assertEquals("已点击", tool.resultSummary)
        assertEquals("adb shell input tap 1 2", tool.content)
        assertEquals(1, tool.imageCount)
        assertEquals("conv#5", rows[0].id)
        assertEquals("conv#7", tool.id)
    }

    /**
     * 流式中的助手消息以流式状态落库。
     */
    @Test
    fun streamingAssistantRowKeepsStreamingStatus() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.Assistant(round = 1, text = "正在", thinking = "", streaming = true),
            ),
        )

        assertEquals(
            AiMessageStatuses.STREAMING,
            AiChatTranscriptMapper.toRows("conv", 0, snapshot).single().status,
        )
    }

    /**
     * 运行失败时补一条系统提示行，提示码与说明分别落列。
     */
    @Test
    fun failedRunAppendsSystemNotice() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.FAILED,
            messages = listOf(AgentRunMessage.User("打开设置")),
            error = AgentRunError(code = "MODEL_ERROR", message = "服务商返回错误", retryable = false),
        )

        val rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot)

        assertEquals(2, rows.size)
        assertEquals(AiMessageTypes.SYSTEM_NOTICE, rows[1].type)
        assertEquals(AiChatTranscriptMapper.NOTICE_RUN_FAILED, rows[1].content)
        assertEquals("服务商返回错误", rows[1].resultSummary)
    }

    /**
     * 累计用量挂到最后一条助手正文行，历史回看可重建统计。
     */
    @Test
    fun usageIsAttachedToLastAssistantRow() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("你好"),
                AgentRunMessage.Assistant(round = 1, text = "第一段", thinking = "", streaming = false),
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
                ),
                AgentRunMessage.Assistant(round = 2, text = "第二段", thinking = "", streaming = false),
            ),
            usage = AgentRunUsage(
                contextTokens = 1024,
                requestCount = 2,
                inputTokens = 300L,
                outputTokens = 120L,
                cachedTokens = 64L,
                llmMs = 1500L,
                toolMs = 200L,
            ),
        )

        val rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot)

        val lastAssistant = rows.last { row -> row.type == AiMessageTypes.ASSISTANT }
        assertEquals(1024, lastAssistant.contextTokens)
        assertEquals(300, lastAssistant.inputTokens)
        assertEquals(120, lastAssistant.outputTokens)
        assertEquals(64, lastAssistant.cachedTokens)
        assertEquals(1500L, lastAssistant.llmMs)
        assertEquals(200L, lastAssistant.toolMs)
        assertNull(rows.first { row -> row.type == AiMessageTypes.ASSISTANT }.inputTokens)
    }

    /**
     * 空历史还原为空消息列表。
     */
    @Test
    fun emptyRowsProduceNoEntries() {
        assertTrue(AiChatTranscriptMapper.toEntries("conv", emptyList()).isEmpty())
    }

    /**
     * 历史行按轮次还原：用户消息与助手气泡成对出现，思考与工具合并进同一气泡。
     */
    @Test
    fun rowsRestoreTurnsWithThinkingAndTools() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("打开蓝牙"),
                AgentRunMessage.Assistant(round = 1, text = "正在打开", thinking = "先看开关", streaming = false),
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
                ),
                AgentRunMessage.User("再关掉"),
                AgentRunMessage.Assistant(round = 2, text = "已关闭", thinking = "", streaming = false),
            ),
        )

        val entries = AiChatTranscriptMapper.toEntries(
            conversationId = "conv",
            rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot),
        )

        assertEquals(4, entries.size)
        val firstUser = assertIs<AiChatEntry.User>(entries[0])
        assertEquals("打开蓝牙", firstUser.text)
        val firstAssistant = assertIs<AiChatEntry.Assistant>(entries[1])
        assertEquals("正在打开", firstAssistant.body.text)
        assertEquals("先看开关", firstAssistant.thinkingEntries.single().text)
        assertEquals(1, firstAssistant.tools.size)
        assertEquals("tap", firstAssistant.tools.single().toolName)
        assertEquals(AiToolState.SUCCEEDED, firstAssistant.tools.single().state)
        assertEquals(1, assertNotNull(firstAssistant.toolSummary).completed)
        assertEquals(AiAssistantPhase.COMPLETED, firstAssistant.status.phase)
        assertTrue(firstAssistant.hasDetails)

        val secondUser = assertIs<AiChatEntry.User>(entries[2])
        assertEquals("再关掉", secondUser.text)
        val secondAssistant = assertIs<AiChatEntry.Assistant>(entries[3])
        assertEquals("已关闭", secondAssistant.body.text)
        assertNull(secondAssistant.thinking)
        assertTrue(secondAssistant.tools.isEmpty())
    }

    /**
     * 历史消息一律按已结束渲染，不保留流式光标。
     */
    @Test
    fun thinkingBlocksPersistWithElapsedSecondsAndRestore() {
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

        val rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot)
        val thinkingRows = rows.filter { row -> row.type == AiMessageTypes.THINKING }

        assertEquals(listOf("第一段", "第二段"), thinkingRows.map { row -> row.content })
        assertEquals(listOf(1, 0), thinkingRows.map { row -> row.elapsedSeconds })
        assertEquals(AiMessageStatuses.DONE, thinkingRows.first().status)
        // 思考行在助手行之前写入，保证历史还原顺序与流式顺序一致。
        assertTrue(rows.indexOf(thinkingRows.first()) < rows.indexOfFirst { it.type == AiMessageTypes.ASSISTANT })

        val assistant = AiChatTranscriptMapper.toEntries("conv", rows)
            .filterIsInstance<AiChatEntry.Assistant>()
            .single()

        assertEquals(listOf("第一段", "第二段"), assistant.thinkingEntries.map { entry -> entry.text })
        assertEquals(listOf(1_000L, 0L), assistant.thinkingEntries.map { entry -> entry.elapsedMs })
        assertEquals(2, assistant.thinking?.count)
        assertTrue(assistant.thinkingEntries.none { entry -> entry.streaming })
    }

    @Test
    fun toolScreenshotPathPersistsAndRestores() {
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

        val rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot)
        val toolRow = rows.single { row -> row.type == AiMessageTypes.TOOL }
        assertEquals("ai/conv-1/call-1.jpg", toolRow.imagePath)

        val assistant = AiChatTranscriptMapper.toEntries("conv", rows)
            .filterIsInstance<AiChatEntry.Assistant>()
            .single()
        assertEquals("ai/conv-1/call-1.jpg", assistant.tools.single().imagePath)
    }

    @Test
    fun restoredMessagesAreSettled() {
        val rows = AiChatTranscriptMapper.toRows(
            conversationId = "conv",
            fromSortIndex = 0,
            snapshot = AgentRunSnapshot(
                phase = AgentRunPhase.RUNNING,
                messages = listOf(
                    AgentRunMessage.User("你好"),
                    AgentRunMessage.Assistant(round = 1, text = "世界", thinking = "", streaming = true),
                ),
            ),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatTranscriptMapper.toEntries("conv", rows)[1])

        assertTrue(!assistant.body.streaming)
        assertTrue(!assistant.body.failed)
    }

    /**
     * 失败提示还原为气泡上的错误说明，运行阶段标记为失败。
     */
    @Test
    fun failedNoticeRestoresErrorMessage() {
        val rows = AiChatTranscriptMapper.toRows(
            conversationId = "conv",
            fromSortIndex = 0,
            snapshot = AgentRunSnapshot(
                phase = AgentRunPhase.FAILED,
                messages = listOf(
                    AgentRunMessage.User("打开设置"),
                    AgentRunMessage.Assistant(round = 1, text = "", thinking = "", streaming = false),
                ),
                error = AgentRunError(code = "MODEL_ERROR", message = "服务商返回错误", retryable = false),
            ),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatTranscriptMapper.toEntries("conv", rows)[1])

        assertEquals("服务商返回错误", assistant.error)
        assertEquals(AiAssistantPhase.FAILED, assistant.status.phase)
        assertTrue(assistant.body.failed)
    }

    /**
     * 每轮用量分别落库，重新进入会话后各轮统计保持原值。
     */
    @Test
    fun perTurnUsageSurvivesReloadWithoutOverwritingEarlierTurns() {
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

        val rows = AiChatTranscriptMapper.toRows("conv", 0, snapshot)
        val assistantRows = rows.filter { row -> row.type == AiMessageTypes.ASSISTANT }
        assertEquals(100, assistantRows[0].inputTokens)
        assertEquals(800L, assistantRows[0].llmMs)
        assertEquals(300, assistantRows[1].inputTokens)
        assertEquals(1_500L, assistantRows[1].llmMs)

        val entries = AiChatTranscriptMapper.toEntries("conv", rows)
        val first = assertNotNull(assertIs<AiChatEntry.Assistant>(entries[1]).stats)
        val second = assertNotNull(assertIs<AiChatEntry.Assistant>(entries[3]).stats)
        assertEquals(800L, first.llmMs)
        assertEquals(100L, first.inputTokens)
        assertEquals(1_500L, second.llmMs)
        assertEquals(300L, second.inputTokens)
    }

    /**
     * 用量行在还原时重建运行统计。
     */
    @Test
    fun restoredUsageBecomesRunStats() {
        val rows = AiChatTranscriptMapper.toRows(
            conversationId = "conv",
            fromSortIndex = 0,
            snapshot = AgentRunSnapshot(
                phase = AgentRunPhase.COMPLETED,
                messages = listOf(
                    AgentRunMessage.User("你好"),
                    AgentRunMessage.Assistant(round = 1, text = "世界", thinking = "", streaming = false),
                ),
                usage = AgentRunUsage(inputTokens = 100L, outputTokens = 50L, llmMs = 800L),
            ),
        )

        val assistant = assertIs<AiChatEntry.Assistant>(AiChatTranscriptMapper.toEntries("conv", rows)[1])
        val stats = assertNotNull(assistant.stats)

        assertEquals(100L, stats.inputTokens)
        assertEquals(50L, stats.outputTokens)
        assertEquals(800L, stats.llmMs)
    }
}
