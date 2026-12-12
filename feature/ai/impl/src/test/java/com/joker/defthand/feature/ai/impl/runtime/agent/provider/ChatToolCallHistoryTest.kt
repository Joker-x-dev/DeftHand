package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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

/**
 * 工具调用标识修复测试。
 *
 * 协议要求一次工具交换的标识唯一且成对出现，历史标识重复会让服务端整轮拒绝请求。
 *
 * @author Joker.X
 */
class ChatToolCallHistoryTest {

    /** 收集助手工具调用与工具结果的标识。 */
    @Test
    fun `收集助手调用与结果标识`() {
        val messages = JsonArray(
            listOf(
                assistantWithCall("call_1"),
                toolResult("call_1"),
                toolResult("call_2"),
            ),
        )
        assertEquals(setOf("call_1", "call_2"), ChatToolCallHistory.referencedIds(messages))
    }

    /** 重复批次重新分配标识并同步结果。 */
    @Test
    fun `重复批次重新分配标识并同步结果`() {
        val messages = JsonArray(
            listOf(
                assistantWithCall("call_1"),
                toolResult("call_1"),
                assistantWithCall("call_1"),
                toolResult("call_1"),
            ),
        )
        val repaired = ChatToolCallHistory.repairCompleteBatches(messages)
        val firstId = repaired.callId(0)
        val secondId = repaired.callId(2)
        assertEquals("call_1", firstId)
        assertNotEquals("call_1", secondId)
        assertEquals(secondId, repaired.resultCallId(3))
        assertEquals(2, ChatToolCallHistory.referencedIds(repaired).size)
    }

    /** 批次完整时不改变标识。 */
    @Test
    fun `无重复时不改变标识`() {
        val messages = JsonArray(
            listOf(
                assistantWithCall("call_1"),
                toolResult("call_1"),
            ),
        )
        val repaired = ChatToolCallHistory.repairCompleteBatches(messages)
        assertEquals("call_1", repaired.callId(0))
        assertEquals("call_1", repaired.resultCallId(1))
    }

    /** 缺少工具结果的批次保持原样。 */
    @Test
    fun `缺少工具结果的批次保持原样`() {
        val messages = JsonArray(
            listOf(
                assistantWithCall("call_1"),
                assistantWithCall("call_1"),
            ),
        )
        val repaired = ChatToolCallHistory.repairCompleteBatches(messages)
        assertEquals("call_1", repaired.callId(0))
        assertEquals("call_1", repaired.callId(1))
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
