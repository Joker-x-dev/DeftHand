package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.FakeAgentRunControl
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 上下文会话测试。
 *
 * 覆盖自动压缩阈值、窗口未知与自动压缩关闭时的降级、强制压缩、用量估算回退、补充指令统计与摘要失败降级。
 *
 * @author Joker.X
 */
class AgentContextSessionTest {

    /** 窗口占用达到触发比例时触发自动压缩。 */
    @Test
    fun `窗口占用达到比例时触发自动压缩`() {
        val session = newContextSession()
        session.begin("op-1")
        session.observeContextTokens(849)
        assertFalse(session.needsCompaction(contextConfig(contextWindow = 1_000)))
        session.observeContextTokens(850)
        assertTrue(session.needsCompaction(contextConfig(contextWindow = 1_000)))
    }

    /** 窗口占用比例在窗口未知时不提供。 */
    @Test
    fun `窗口未知时不提供占用比例`() {
        val session = newContextSession()
        session.begin("op-1")
        session.observeContextTokens(500)
        assertEquals(0.5, session.contextUsageRatio(contextConfig(contextWindow = 1_000)))
        assertNull(session.contextUsageRatio(contextConfig(contextWindow = null)))
    }

    /** 自动压缩关闭时高度占用也不触发。 */
    @Test
    fun `自动压缩关闭时高度占用也不触发`() {
        val session = newContextSession()
        session.begin("op-1")
        session.observeContextTokens(999)
        assertFalse(
            session.needsCompaction(
                contextConfig(contextWindow = 1_000, autoCompactionEnabled = false),
            ),
        )
    }

    /** 窗口未知时关闭自动压缩，对话继续。 */
    @Test
    fun `窗口未知时关闭自动压缩`() {
        val session = newContextSession()
        session.begin("op-1")
        session.observeContextTokens(1_000_000)
        val config = contextConfig(contextWindow = null)
        assertFalse(session.needsCompaction(config))
        val result = session.compact(config, "session-1", FakeAgentRunControl())
        assertTrue(result is AgentContextCompactionResult.Unchanged)
        assertEquals(
            AgentContextSession.REASON_BELOW_THRESHOLD,
            result.reasonCode,
        )
    }

    /** 窗口未知时仍可强制压缩。 */
    @Test
    fun `窗口未知时仍可强制压缩`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(3) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        val result = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        )
        assertTrue(result is AgentContextCompactionResult.Compacted)
        assertEquals(1, session.messages().count { message -> message.contextSummary })
        assertTrue(session.snapshot() != null)
    }

    /** 用户轮数不足保留轮数时自动压缩保持原文。 */
    @Test
    fun `保留轮次不足时自动压缩保持原文`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(2) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        session.observeContextTokens(999)
        val result = session.compact(
            contextConfig(contextWindow = 1_000),
            "session-1",
            FakeAgentRunControl(),
        )
        assertTrue(result is AgentContextCompactionResult.Unchanged)
        assertEquals(
            AgentContextCompactor.REASON_NOT_COMPACTABLE,
            result.reasonCode,
        )
        assertEquals(4, session.messages().size)
    }

    /** 服务商未上报用量时按本地估算计算窗口占用。 */
    @Test
    fun `未上报用量时按本地估算计算占用`() {
        val estimator = AgentContextTokenEstimator()
        val session = newContextSession()
        session.begin("op-1")
        session.append(contextUser("你好"))
        session.append(contextAssistant("你好，有什么可以帮忙"))
        assertEquals(estimator.estimate(session.allMessages()), session.contextTokens())
        session.observeContextTokens(42)
        assertEquals(42, session.contextTokens())
    }

    /** 补充指令计入已消费用户轮数与补充数量。 */
    @Test
    fun `补充指令计入消费统计`() {
        val session = newContextSession()
        session.begin("op-1")
        session.append(contextUser("初始请求"))
        session.appendSupplement(contextUser("补充指令"))
        val snapshot = session.checkpoint()
        assertEquals(2, snapshot.consumedUserTurns)
        assertEquals(1, snapshot.consumedSupplementCount)
        assertEquals(0, snapshot.coveredUserTurns)
    }

    /** 摘要失败时保留原上下文并返回失败码。 */
    @Test
    fun `摘要失败时保留原上下文`() {
        val session = newContextSession(
            FakeContextProviderClient(failure = IllegalStateException("请求失败")),
        )
        session.begin("op-1")
        repeat(3) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        val before = session.messages()
        val events = mutableListOf<AgentEvent>()
        val result = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
            onEvent = { event -> events += event },
        )
        assertTrue(result is AgentContextCompactionResult.Failed)
        assertEquals(
            AgentContextSummarizer.REASON_FAILED,
            result.reasonCode,
        )
        assertEquals(before, session.messages())
        assertNull(session.snapshot())
        assertEquals(
            listOf(
                AgentEvent.ContextCompaction.PHASE_STARTED,
                AgentEvent.ContextCompaction.PHASE_FAILED,
            ),
            events.filterIsInstance<AgentEvent.ContextCompaction>().map { event -> event.phase },
        )
    }
}
