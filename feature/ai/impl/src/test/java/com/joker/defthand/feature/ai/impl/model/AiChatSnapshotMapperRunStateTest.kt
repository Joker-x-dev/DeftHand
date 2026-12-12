package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * 运行状态行的消息映射测试。
 *
 * 覆盖「思考正文尚未到达也要有状态行」「结束后不残留空条目」与「历史轮次不加状态行」三条约束，
 * 保证思考状态行与运行阶段同步。
 *
 * @author Joker.X
 */
class AiChatSnapshotMapperRunStateTest {

    @Test
    fun activeRunWithoutContentKeepsStatusRow() {
        // 第二轮提问已发出、思考正文尚未到达：仍要产出助手条目，界面才有「思考中」状态行。
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("第一轮"),
                AgentRunMessage.Assistant(round = 1, text = "", thinking = "", streaming = false),
                AgentRunMessage.User("第二轮"),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 4L, turnOffset = 1)

        // 第一轮只有空助手消息，映射时被丢弃；第二轮保留用户消息与空助手条目，共三条。
        assertEquals(3, entries.size)
        val assistant = assertIs<AiChatEntry.Assistant>(entries[2])
        assertEquals("", assistant.body.text)
        assertEquals("run-4-turn-1-assistant", assistant.key)
        assertTrue(assistant.status.traceExpected)
        assertTrue(assistant.hasTrace)
        assertTrue(assistant.hasVisibleContent)
        assertTrue(assistant.status.phase in setOf(AiAssistantPhase.THINKING, AiAssistantPhase.WORKING))
    }

    @Test
    fun settledRunWithoutContentDropsStatusRow() {
        // 运行结束后仍无任何内容时不再保留空条目，避免状态行残留在消息流尾部。
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.CANCELLED,
            messages = listOf(AgentRunMessage.User("被取消的提问")),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 5L)

        assertEquals(1, entries.size)
        assertIs<AiChatEntry.User>(entries.single())
    }

    @Test
    fun historicalTurnWithoutThinkingHasNoStatusRow() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("第一轮"),
                AgentRunMessage.Assistant(round = 1, text = "第一答", thinking = "", streaming = false),
                AgentRunMessage.User("第二轮"),
            ),
        )

        val entries = AiChatSnapshotMapper.map(snapshot, runToken = 6L)

        val firstAssistant = assertIs<AiChatEntry.Assistant>(entries[1])
        assertFalse(firstAssistant.status.traceExpected)
        assertFalse(firstAssistant.hasTrace)
        assertTrue(firstAssistant.hasVisibleContent)
        val secondAssistant = assertIs<AiChatEntry.Assistant>(entries[3])
        assertTrue(secondAssistant.hasTrace)
    }
}
