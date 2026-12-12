package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentContextSnapshot
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.Test

/**
 * 上下文快照编解码测试。
 *
 * 覆盖字段往返、版本校验、标识校验与空文本处理。
 *
 * @author Joker.X
 */
class AgentContextSnapshotCodecTest {

    /** 快照编解码器。 */
    private val codec = AgentContextSnapshotCodec()

    /** 编解码往返保留消息与计数。 */
    @Test
    fun `快照编解码往返保留字段`() {
        val snapshot = AgentContextSnapshot(
            operationId = "op-1",
            messages = listOf(
                ConversationMessage(
                    role = AgentMessageRoles.USER,
                    content = "用户请求",
                    messageId = "m-1",
                ),
                ConversationMessage(
                    role = AgentMessageRoles.ASSISTANT,
                    content = "摘要正文",
                    contextSummary = true,
                    compactedUserTurns = 2,
                    summaryThroughUserTurn = 3,
                    messageId = "summary-1",
                    compactionArchiveId = "fold-op-1-1",
                ),
            ),
            coveredUserTurns = 2,
            consumedUserTurns = 3,
            consumedSupplementCount = 1,
            consumedTranscriptMessages = 9,
        )
        val decoded = codec.decode(codec.encode(snapshot))
        assertEquals(snapshot, decoded)
    }

    /** 拒绝不支持的快照版本。 */
    @Test
    fun `拒绝不支持的快照版本`() {
        assertFailsWith<IllegalArgumentException> {
            codec.decode("""{"version":99,"operationId":"op","messages":[]}""")
        }
        assertFailsWith<IllegalArgumentException> {
            codec.encode(
                AgentContextSnapshot(operationId = "op", messages = emptyList()).copy(version = 2),
            )
        }
    }

    /** 拒绝缺少运行操作标识的快照。 */
    @Test
    fun `拒绝缺少运行操作标识的快照`() {
        assertFailsWith<IllegalArgumentException> {
            codec.decode("""{"version":1,"operationId":"","messages":[]}""")
        }
    }

    /** 空文本解码为空快照。 */
    @Test
    fun `空文本解码为空快照`() {
        assertNull(codec.decode(null))
        assertNull(codec.decode("  "))
    }
}
