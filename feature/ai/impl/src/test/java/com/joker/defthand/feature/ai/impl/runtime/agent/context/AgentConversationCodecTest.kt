package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 会话编解码测试。
 *
 * 覆盖会话消息与 Provider 消息往返、工具调用解析、摘要输入文本与会话列表持久化。
 *
 * @author Joker.X
 */
class AgentConversationCodecTest {

    /** 会话消息与 Provider 消息往返保留结构字段。 */
    @Test
    fun `会话消息与 Provider 消息往返保留字段`() {
        val message = ConversationMessage(
            role = AgentMessageRoles.ASSISTANT,
            content = "调用工具",
            reasoningContent = "需要确认",
            toolCallsJson = """[{"id":"call-1","type":"function","function":{"name":"tap","arguments":"{}"}}]""",
            contextSummary = true,
            compactedUserTurns = 2,
            summaryThroughUserTurn = 3,
            messageId = "m-1",
            compactionArchiveId = "fold-op-1-1",
        )
        val decoded = AgentConversationCodec.fromProviderMessage(
            AgentConversationCodec.toProviderMessage(message),
        )
        assertEquals(message, decoded)
    }

    /** 工具调用解析返回标识、名称与参数。 */
    @Test
    fun `工具调用解析返回名称与参数`() {
        val calls = AgentConversationCodec.parseToolCalls(
            contextToolCallAssistant("call-1", "swipe"),
        )
        assertEquals(1, calls.size)
        assertEquals("call-1", calls.first().id)
        assertEquals("swipe", calls.first().name)
        assertEquals("{}", calls.first().argumentsJson)
    }

    /** 摘要输入文本包含角色、工具调用与工具结果。 */
    @Test
    fun `摘要输入文本包含工具结果`() {
        val text = AgentConversationCodec.summaryTranscript(
            listOf(
                contextUser("打开应用"),
                contextToolCallAssistant("call-1"),
                contextToolResult("call-1", "完成"),
            ),
        )
        assertTrue(text.contains("用户：打开应用"))
        assertTrue(text.contains("调用工具"))
        assertTrue(text.contains("工具结果（tap）：完成"))
    }

    /** 会话消息列表编解码往返。 */
    @Test
    fun `会话消息列表编解码往返`() {
        val messages = listOf(contextUser("你好"), contextAssistant("回答"))
        assertEquals(
            messages,
            AgentConversationCodec.decode(AgentConversationCodec.encode(messages)),
        )
        assertTrue(AgentConversationCodec.decode("").isEmpty())
    }
}
