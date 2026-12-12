package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * 模型响应结束原因测试。
 *
 * 结束原因决定上层是否继续工具轮次，映射错误会导致工具结果丢失或空转。
 *
 * @author Joker.X
 */
class ProviderResponseTest {

    /** 各协议的自然结束取值映射为同一原因。 */
    @Test
    fun `自然结束取值映射为 END_TURN`() {
        assertEquals(AssistantStopReason.END_TURN, AssistantStopReason.fromWireValue("stop"))
        assertEquals(AssistantStopReason.END_TURN, AssistantStopReason.fromWireValue("end_turn"))
        assertEquals(AssistantStopReason.END_TURN, AssistantStopReason.fromWireValue(" STOP "))
    }

    /** 工具调用取值映射为同一原因。 */
    @Test
    fun `工具调用取值映射为 TOOL_USE`() {
        assertEquals(AssistantStopReason.TOOL_USE, AssistantStopReason.fromWireValue("tool_calls"))
        assertEquals(AssistantStopReason.TOOL_USE, AssistantStopReason.fromWireValue("tool_use"))
    }

    /** 长度与内容过滤按各自原因返回。 */
    @Test
    fun `长度与内容过滤分别映射`() {
        assertEquals(AssistantStopReason.OUTPUT_LIMIT, AssistantStopReason.fromWireValue("length"))
        assertEquals(AssistantStopReason.OUTPUT_LIMIT, AssistantStopReason.fromWireValue("max_tokens"))
        assertEquals(AssistantStopReason.CONTENT_FILTER, AssistantStopReason.fromWireValue("content_filter"))
        assertEquals(AssistantStopReason.CONTENT_FILTER, AssistantStopReason.fromWireValue("refusal"))
    }

    /** 空值与未知取值回落为未知原因。 */
    @Test
    fun `空值与未知取值回落为 UNKNOWN`() {
        assertEquals(AssistantStopReason.UNKNOWN, AssistantStopReason.fromWireValue(null))
        assertEquals(AssistantStopReason.UNKNOWN, AssistantStopReason.fromWireValue(""))
        assertEquals(AssistantStopReason.UNKNOWN, AssistantStopReason.fromWireValue("something_new"))
    }

    /** 响应从助手消息读取结束原因。 */
    @Test
    fun `响应读取助手消息的结束原因`() {
        val response = ProviderResponse(
            buildJsonObject {
                put("role", "assistant")
                put("finish_reason", "tool_calls")
            },
        )
        assertEquals(AssistantStopReason.TOOL_USE, response.stopReason)
        assertEquals("assistant", response.assistantMessage.stringValue("role"))
    }
}
