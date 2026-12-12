package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.FakeAgentRunControl
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed

/**
 * 手动压缩的可见反馈测试。
 *
 * 手动压缩必须始终下发可渲染的压缩事件：没有可折叠内容时下发失败事件并带上「无需压缩」原因码，
 * 成功时下发完成事件并带折叠编号；界面据此区分执行、跳过与失败三种结局。
 *
 * @author Joker.X
 */
class AgentContextSessionCompactFeedbackTest {

    /** 没有可折叠内容时强制压缩：先下发开始事件，再下发无需压缩的失败事件。 */
    @Test
    fun `没有可折叠内容时下发开始与无需压缩事件`() {
        val session = newContextSession()
        session.begin("op-1")
        session.append(contextUser(contextLongText("用户 ")))
        val events = mutableListOf<AgentEvent>()

        val result = session.compact(
            config = contextConfig(contextWindow = null),
            sessionId = "session-1",
            runControl = FakeAgentRunControl(),
            force = true,
            onEvent = { event -> events += event },
        )

        assertTrue(result is AgentContextCompactionResult.Unchanged)
        assertEquals(AgentContextCompactor.REASON_NOT_COMPACTABLE, result.reasonCode)
        val phases = events.filterIsInstance<AgentEvent.ContextCompaction>().map { event -> event.phase }
        assertEquals(
            listOf(
                AgentEvent.ContextCompaction.PHASE_STARTED,
                AgentEvent.ContextCompaction.PHASE_FAILED,
            ),
            phases,
        )
        assertEquals(
            AgentContextCompactor.REASON_NOT_COMPACTABLE,
            events.filterIsInstance<AgentEvent.ContextCompaction>().last().reasonCode,
        )
    }

    /** 长会话强制压缩：下发开始与完成事件，完成事件带折叠编号与压缩后 Token。 */
    @Test
    fun `长会话强制压缩下发开始与完成事件`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(3) { index ->
            session.append(contextUser(contextLongText("用户 " + index + " ")))
            session.append(contextAssistant(contextLongText("回答 " + index + " ")))
        }
        val events = mutableListOf<AgentEvent>()

        val result = session.compact(
            config = contextConfig(contextWindow = null),
            sessionId = "session-1",
            runControl = FakeAgentRunControl(),
            force = true,
            onEvent = { event -> events += event },
        )

        assertTrue(result is AgentContextCompactionResult.Compacted)
        val compactionEvents = events.filterIsInstance<AgentEvent.ContextCompaction>()
        assertEquals(
            listOf(
                AgentEvent.ContextCompaction.PHASE_STARTED,
                AgentEvent.ContextCompaction.PHASE_COMPLETED,
            ),
            compactionEvents.map { event -> event.phase },
        )
        val completed = compactionEvents.last()
        assertTrue(completed.archiveId.isNotBlank())
        assertTrue((completed.tokensAfter ?: Int.MAX_VALUE) <= (completed.tokensBefore ?: 0))
    }
}
