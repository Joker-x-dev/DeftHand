package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message

/**
 * OpenAI 请求消息投影测试。
 *
 * 系统指令合并与内部标记剔除直接决定模型能否收到完整约束，重复工具标识会导致请求被拒。
 *
 * @author Joker.X
 */
class OpenAiRequestMessagesTest {

    /** 多条系统指令合并为单条前置消息。 */
    @Test
    fun `系统指令合并为单条前置消息`() {
        val source = JsonArray(
            listOf(
                message("system", "第一段"),
                message("user", "你好"),
                message("system", "第二段"),
            ),
        )
        val projected = OpenAiRequestMessages.forChatCompletions(source)
        assertEquals(2, projected.size)
        val system = projected[0].jsonObject
        assertEquals("system", system.stringValue("role"))
        assertEquals("第一段\n\n第二段", system.stringValue("content"))
        val user = projected[1].jsonObject
        assertEquals("你好", user.stringValue("content"))
    }

    /** 内部标记字段不进入请求体。 */
    @Test
    fun `内部标记字段不进入请求体`() {
        val source = JsonArray(
            listOf(
                buildJsonObject {
                    put("role", "user")
                    put("content", "你好")
                    put("_eta_message_id", "message-1")
                    put("_eta_context_summary", true)
                },
            ),
        )
        val projected = OpenAiRequestMessages.forChatCompletions(source)
        val message = projected[0].jsonObject
        assertEquals("你好", message.stringValue("content"))
        assertFalse(message.containsKey("_eta_message_id"))
        assertFalse(message.containsKey("_eta_context_summary"))
    }

    /** 请求副本内的重复工具标识被修复。 */
    @Test
    fun `请求副本内的重复工具标识被修复`() {
        val source = JsonArray(
            listOf(
                assistantWithCall("call_1"),
                toolResult("call_1"),
                assistantWithCall("call_1"),
                toolResult("call_1"),
            ),
        )
        val projected = OpenAiRequestMessages.forChatCompletions(source)
        val firstId = projected.callId(0)
        val secondId = projected.callId(2)
        assertEquals("call_1", firstId)
        assertTrue(secondId != null && secondId != "call_1")
        assertEquals(secondId, projected.resultCallId(3))
    }

    /** 构造指定角色与正文的消息。 */
    private fun message(role: String, content: String): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    /** 构造带单个工具调用的助手消息。 */
    private fun assistantWithCall(id: String): JsonObject = buildJsonObject {
        put("role", "assistant")
        put("content", "")
        putJsonArray("tool_calls") {
            add(
                buildJsonObject {
                    put("id", id)
                    put("type", "function")
                    putJsonObject("function") {
                        put("name", "tap")
                        put("arguments", "{}")
                    }
                },
            )
        }
    }

    /** 构造工具结果消息。 */
    private fun toolResult(id: String): JsonObject = buildJsonObject {
        put("role", "tool")
        put("tool_call_id", id)
        put("content", "ok")
    }

    /** 读取指定消息的工具调用标识。 */
    private fun JsonArray.callId(index: Int): String? =
        this[index].jsonObject["tool_calls"]?.jsonArray?.get(0)?.jsonObject?.get("id")?.toString()?.trim('"')

    /** 读取指定消息的工具结果关联标识。 */
    private fun JsonArray.resultCallId(index: Int): String? =
        this[index].jsonObject["tool_call_id"]?.toString()?.trim('"')
}
