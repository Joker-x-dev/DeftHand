package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 消息轮次序号映射测试。
 *
 * 运行快照与消息表还原都必须写入同一套轮次序号，动作回调才能定位整轮。
 *
 * @author Joker.X
 */
class AiChatTurnIndexTest {

    @Test
    fun snapshotMapperAssignsTurnIndexToUserAndAssistant() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("第一问"),
                AgentRunMessage.Assistant(round = 1, text = "第一答", thinking = "", streaming = false),
                AgentRunMessage.User("第二问"),
                AgentRunMessage.Assistant(round = 2, text = "第二答", thinking = "", streaming = true),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 3L)
        val users = entries.filterIsInstance<AiChatEntry.User>()
        val assistants = entries.filterIsInstance<AiChatEntry.Assistant>()

        assertEquals(listOf(0, 1), users.map { it.turnIndex })
        assertEquals(listOf(0, 1), assistants.map { it.turnIndex })
    }

    @Test
    fun snapshotMapperOffsetsTurnIndexByHistoryTurns() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("第三问"),
                AgentRunMessage.Assistant(round = 1, text = "第三答", thinking = "", streaming = false),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 9L, turnOffset = 2)

        assertEquals(2, entries.filterIsInstance<AiChatEntry.User>().single().turnIndex)
        assertEquals(2, entries.filterIsInstance<AiChatEntry.Assistant>().single().turnIndex)
    }

    @Test
    fun snapshotMapperCountsThinkingSegments() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.COMPLETED,
            messages = listOf(
                AgentRunMessage.User("想一想"),
                AgentRunMessage.Assistant(round = 1, text = "", thinking = "先看页面", streaming = false),
                AgentRunMessage.Assistant(round = 2, text = "好了", thinking = "再点按钮", streaming = false),
            ),
        )

        val assistant = AiChatSnapshotMapper.map(snapshot, runToken = 1L)
            .filterIsInstance<AiChatEntry.Assistant>()
            .single()

        assertEquals(2, assistant.thinking?.count)
        assertEquals(
            listOf("先看页面", "再点按钮"),
            assistant.thinkingEntries.map { entry -> entry.text },
        )
    }

    @Test
    fun historyMapperRestoresTurnIndexAndThinkingCount() {
        val rows = listOf(
            row(sortIndex = 0, type = AiMessageTypes.USER, content = "第一问"),
            row(sortIndex = 1, type = AiMessageTypes.THINKING, content = "第一段思考"),
            row(sortIndex = 2, type = AiMessageTypes.THINKING, content = "第二段思考"),
            row(sortIndex = 3, type = AiMessageTypes.ASSISTANT, content = "第一答"),
            row(sortIndex = 4, type = AiMessageTypes.USER, content = "第二问"),
            row(sortIndex = 5, type = AiMessageTypes.ASSISTANT, content = "第二答"),
        )

        val entries = AiChatTranscriptMapper.toEntries("conv", rows)
        val users = entries.filterIsInstance<AiChatEntry.User>()
        val assistants = entries.filterIsInstance<AiChatEntry.Assistant>()

        assertEquals(listOf(0, 1), users.map { it.turnIndex })
        assertEquals(listOf(0, 1), assistants.map { it.turnIndex })
        assertEquals(2, assistants.first().thinking?.count)
        assertNull(assistants.last().thinking)
        assertNotNull(assistants.first().thinking)
    }

    /**
     * 构造一条历史消息行。
     *
     * @param sortIndex 顺序号
     * @param type 消息类型
     * @param content 正文
     * @return 消息行
     * @author Joker.X
     */
    private fun row(sortIndex: Int, type: String, content: String): AiMessageEntity = AiMessageEntity(
        id = "conv#" + sortIndex,
        conversationId = "conv",
        sortIndex = sortIndex,
        type = type,
        content = content,
        createdAt = 1L,
    )
}
