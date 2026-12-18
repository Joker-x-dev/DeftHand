package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.FakeAgentRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequestPurpose
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 上下文压缩测试。
 *
 * 覆盖最近轮次保留、归档标识递增、摘要请求语义、工具交换边界与摘要失败降级。
 *
 * @author Joker.X
 */
class AgentContextCompactorTest {

    /** 保留最近两轮原文，其余折叠为上下文摘要。 */
    @Test
    fun `保留最近两轮原文并生成归档摘要`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(4) { index ->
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
        val plan = result.plan
        val messages = session.messages()
        assertEquals(5, messages.size)
        val summary = messages.first()
        assertTrue(summary.contextSummary)
        assertEquals(2, summary.compactedUserTurns)
        assertEquals(2, plan.outcome.coveredUserTurns)
        assertEquals(summary.compactionArchiveId, plan.outcome.archiveId)
        assertTrue(summary.compactionArchiveId.startsWith("fold-op-1-"))
        assertTrue(summary.content.contains("摘要正文"))
        assertTrue(messages[1].content.startsWith("用户 2 "))
        assertTrue(messages[3].content.startsWith("用户 3 "))
    }

    /** 连续压缩时归档序号单调递增。 */
    @Test
    fun `连续压缩时归档序号递增`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(4) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        val first = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        ) as AgentContextCompactionResult.Compacted
        repeat(2) { index ->
            session.append(contextUser(contextLongText("后续用户 $index ")))
            session.append(contextAssistant(contextLongText("后续回答 $index ")))
        }
        val second = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        ) as AgentContextCompactionResult.Compacted
        assertTrue(first.plan.outcome.archiveId.endsWith("-1"))
        assertTrue(second.plan.outcome.archiveId.endsWith("-2"))
    }

    /** 摘要请求使用压缩用途且不携带工具。 */
    @Test
    fun `摘要请求使用压缩用途且不携带工具`() {
        val client = FakeContextProviderClient()
        val session = newContextSession(client)
        session.begin("op-1")
        repeat(3) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        )
        val request = requireNotNull(client.lastRequest)
        assertEquals(ProviderRequestPurpose.COMPACTION, request.purpose)
        assertTrue(request.tools.isEmpty())
        assertTrue(request.effectiveTools.isEmpty())
        assertEquals(2, request.messages.size)
    }

    /** 工具交换未完成时不折叠当前批次。 */
    @Test
    fun `工具交换未完成时不折叠当前批次`() {
        val session = newContextSession()
        session.begin("op-1")
        session.append(contextUser("执行操作"))
        session.append(contextToolCallAssistant("call-1"))
        val result = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        )
        assertTrue(result is AgentContextCompactionResult.Unchanged)
        assertEquals(
            AgentContextCompactor.REASON_NOT_COMPACTABLE,
            result.reasonCode,
        )
        assertEquals(2, session.messages().size)
    }

    /** 摘要失败返回失败码且不改动原文。 */
    @Test
    fun `摘要失败返回失败码`() {
        val session = newContextSession(
            FakeContextProviderClient(failure = IllegalStateException("请求失败")),
        )
        session.begin("op-1")
        repeat(3) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        val before = session.messages()
        val result = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
        )
        assertTrue(result is AgentContextCompactionResult.Failed)
        assertEquals(
            AgentContextSummarizer.REASON_FAILED,
            result.reasonCode,
        )
        assertEquals(before, session.messages())
    }

    /** 真正确认压缩后把可续接子智能体索引附在摘要正文末尾。 */
    @Test
    fun `压缩摘要附带子智能体索引`() {
        val session = newContextSession()
        session.begin("op-1")
        repeat(4) { index ->
            session.append(contextUser(contextLongText("用户 $index ")))
            session.append(contextAssistant(contextLongText("回答 $index ")))
        }
        val digest = "<subagents>\n- build-fix (full, completed, tools=3): 修复构建\n</subagents>"
        val result = session.compact(
            contextConfig(contextWindow = null),
            "session-1",
            FakeAgentRunControl(),
            force = true,
            subagentsDigest = digest,
        )
        assertTrue(result is AgentContextCompactionResult.Compacted)
        val content = session.messages().first().content
        assertTrue(content.contains("摘要正文"))
        assertTrue(content.contains("resume"))
        assertTrue(content.contains(digest))
        assertTrue(content.indexOf("摘要正文") < content.indexOf(digest))
    }
}
