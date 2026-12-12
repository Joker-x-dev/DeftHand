package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * 工具批次中断恢复测试。
 *
 * 覆盖完整历史原样保留、悬空调用补齐、补齐结果紧随批次与末尾批次补齐。
 *
 * @author Joker.X
 */
class AgentToolBatchRecoveryTest {

    @Test
    fun completeHistoryIsReturnedUnchanged() {
        val history = listOf(
            ConversationMessage(role = AgentMessageRoles.USER, content = "打开设置"),
            toolCallAssistant("call-a", "echo_a"),
            ConversationMessage(role = AgentMessageRoles.TOOL, content = "{\"ok\":true}", toolCallId = "call-a"),
        )
        assertEquals(history, AgentToolBatchRecovery.completeInterrupted(history))
    }

    @Test
    fun danglingCallsAreFilledInDeclarationOrder() {
        val history = listOf(
            ConversationMessage(role = AgentMessageRoles.USER, content = "打开设置"),
            toolCallAssistant("call-a", "echo_a", "call-b", "echo_b"),
            ConversationMessage(role = AgentMessageRoles.TOOL, content = "{\"ok\":true}", toolCallId = "call-a"),
        )
        val recovered = AgentToolBatchRecovery.completeInterrupted(history)

        assertEquals(
            listOf(
                AgentMessageRoles.USER,
                AgentMessageRoles.ASSISTANT,
                AgentMessageRoles.TOOL,
                AgentMessageRoles.TOOL,
            ),
            recovered.map { message -> message.role },
        )
        assertEquals(listOf("call-a", "call-b"), recovered.drop(2).map { message -> message.toolCallId })
        val interrupted = recovered.last().content
        assertTrue(interrupted.contains(AgentToolBatchRecovery.CODE_INTERRUPTED))
        assertTrue(interrupted.contains("\"ok\":false"))
    }

    @Test
    fun batchIsClosedBeforeFollowingUserMessage() {
        val history = listOf(
            ConversationMessage(role = AgentMessageRoles.USER, content = "打开设置"),
            toolCallAssistant("call-a", "echo_a", "call-b", "echo_b"),
            ConversationMessage(role = AgentMessageRoles.USER, content = "补充要求"),
        )
        val recovered = AgentToolBatchRecovery.completeInterrupted(history)

        assertEquals(
            listOf(
                AgentMessageRoles.USER,
                AgentMessageRoles.ASSISTANT,
                AgentMessageRoles.TOOL,
                AgentMessageRoles.TOOL,
                AgentMessageRoles.USER,
            ),
            recovered.map { message -> message.role },
        )
        assertEquals("补充要求", recovered.last().content)
    }

    /**
     * 构造发起工具调用的助手消息。
     *
     * @param idsAndNames 调用标识与工具名交替出现
     * @return 助手消息
     * @author Joker.X
     */
    private fun toolCallAssistant(vararg idsAndNames: String): ConversationMessage =
        ConversationMessage(
            role = AgentMessageRoles.ASSISTANT,
            toolCallsJson = buildJsonArray {
                idsAndNames.toList().chunked(2).forEach { pair ->
                    add(
                        buildJsonObject {
                            put("id", pair[0])
                            put("type", "function")
                            put(
                                "function",
                                buildJsonObject {
                                    put("name", pair[1])
                                    put("arguments", "{}")
                                },
                            )
                        },
                    )
                }
            }.toString(),
        )

    /**
     * 构造单次工具调用的助手消息。
     *
     * @param id 调用标识
     * @param name 工具名
     * @return 助手消息
     * @author Joker.X
     */
    private fun toolCallAssistant(
        id: String,
        name: String,
    ): ConversationMessage = ConversationMessage(
        role = AgentMessageRoles.ASSISTANT,
        toolCallsJson = buildJsonArray {
            add(
                buildJsonObject {
                    put("id", id)
                    put("type", "function")
                    put(
                        "function",
                        buildJsonObject {
                            put("name", name)
                            put("arguments", "{}")
                        },
                    )
                },
            )
        }.toString(),
    )
}
