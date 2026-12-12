package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import java.io.InputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Anthropic Messages 流式解析测试。
 *
 * 解析器要区分正文、思考与工具参数块，要求消息与内容块都正常结束，
 * 并对工具回合缺少思考签名、流内错误等失败给出稳定原因码。
 *
 * @author Joker.X
 */
class AnthropicMessagesStreamTest {

    /** 正文与思考分别累积并合并用量。 */
    @Test
    fun `正文与思考分别累积`() {
        val events = mutableListOf<ProviderEvent>()
        val assistant = AnthropicMessagesStream(events::add).read(
            sse(
                event {
                    put("type", "message_start")
                    put(
                        "message",
                        buildJsonObject {
                            put(
                                "usage",
                                buildJsonObject {
                                    put("input_tokens", 10)
                                    put("cache_read_input_tokens", 2)
                                },
                            )
                        },
                    )
                },
                textBlock(index = 0),
                textDelta(index = 0, text = "你好"),
                blockStop(index = 0),
                thinkingBlock(index = 1),
                thinkingDelta(index = 1, thinking = "推理"),
                signatureDelta(index = 1, signature = "sig"),
                blockStop(index = 1),
                messageDelta(stopReason = "end_turn", outputTokens = 5),
                event { put("type", "message_stop") },
            ),
            FakeAgentRunControl(),
        )
        assertEquals("你好", assistant.stringValue("content"))
        assertEquals("推理", assistant.stringValue("reasoning_content"))
        assertEquals("end_turn", assistant.stringValue("finish_reason"))
        val usage = requireNotNull(assistant.objectValue("usage"))
        assertEquals(5, usage.intValue("output_tokens"))
        assertEquals(10, usage.intValue("input_tokens"))
        assertEquals(2, usage.intValue("cached_tokens"))
        assertTrue(events.any { it is ProviderEvent.Usage })
        assertTrue(events.any { it is ProviderEvent.BlockEnd })
    }

    /** 工具参数片段拼接为完整调用。 */
    @Test
    fun `工具参数片段拼接为完整调用`() {
        val assistant = AnthropicMessagesStream { }.read(
            sse(
                event {
                    put("type", "content_block_start")
                    put("index", 0)
                    put(
                        "content_block",
                        buildJsonObject {
                            put("type", "tool_use")
                            put("id", "call_1")
                            put("name", "device_info")
                        },
                    )
                },
                event {
                    put("type", "content_block_delta")
                    put("index", 0)
                    put(
                        "delta",
                        buildJsonObject {
                            put("type", "input_json_delta")
                            put("partial_json", "1")
                        },
                    )
                },
                event {
                    put("type", "content_block_delta")
                    put("index", 0)
                    put(
                        "delta",
                        buildJsonObject {
                            put("type", "input_json_delta")
                            put("partial_json", "2")
                        },
                    )
                },
                blockStop(index = 0),
                messageDelta(stopReason = "tool_use", outputTokens = 1),
                event { put("type", "message_stop") },
            ),
            FakeAgentRunControl(),
        )
        assertEquals("tool_use", assistant.stringValue("finish_reason"))
        val calls = requireNotNull(assistant.arrayValue("tool_calls"))
        assertEquals(1, calls.size)
        val call = calls[0] as JsonObject
        assertEquals("call_1", call.stringValue("id"))
        assertEquals("12", call.objectValue("function")?.stringValue("arguments"))
    }

    /** 工具回合缺少思考签名时显式失败。 */
    @Test
    fun `工具回合缺少思考签名显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            AnthropicMessagesStream { }.read(
                sse(
                    thinkingBlock(index = 0),
                    blockStop(index = 0),
                    event {
                        put("type", "content_block_start")
                        put("index", 1)
                        put(
                            "content_block",
                            buildJsonObject {
                                put("type", "tool_use")
                                put("id", "call_1")
                                put("name", "device_info")
                            },
                        )
                    },
                    blockStop(index = 1),
                    messageDelta(stopReason = "tool_use", outputTokens = 1),
                    event { put("type", "message_stop") },
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 缺少消息结束事件时流视为未正常结束。 */
    @Test
    fun `缺少消息结束事件视为未正常结束`() {
        val failure = assertFailsWith<AgentModelFailure> {
            AnthropicMessagesStream { }.read(
                sse(textBlock(index = 0), blockStop(index = 0)),
                FakeAgentRunControl(),
            )
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 内容块未结束时显式失败。 */
    @Test
    fun `内容块未结束时显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            AnthropicMessagesStream { }.read(
                sse(
                    textBlock(index = 0),
                    textDelta(index = 0, text = "未完成"),
                    event { put("type", "message_stop") },
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 流内错误归类为可重试失败。 */
    @Test
    fun `过载错误归类为可重试失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            AnthropicMessagesStream { }.read(
                sse(
                    event {
                        put("type", "error")
                        put(
                            "error",
                            buildJsonObject {
                                put("type", "overloaded_error")
                                put("message", "服务繁忙")
                            },
                        )
                    },
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("PROVIDER_STREAM_ERROR", failure.code)
        assertTrue(failure.retryable)
    }

    /** 正文块开始时内容为空，不产生错误。 */
    @Test
    fun `空正文块正常结束`() {
        val assistant = AnthropicMessagesStream { }.read(
            sse(
                textBlock(index = 0),
                blockStop(index = 0),
                messageDelta(stopReason = "end_turn", outputTokens = 0),
                event { put("type", "message_stop") },
            ),
            FakeAgentRunControl(),
        )
        assertEquals("", assistant.stringValue("content"))
        assertNull(assistant.arrayValue("tool_calls"))
    }

    /** 构造正文块开始事件。 */
    private fun textBlock(index: Int): String = event {
        put("type", "content_block_start")
        put("index", index)
        put(
            "content_block",
            buildJsonObject {
                put("type", "text")
                put("text", "")
            },
        )
    }

    /** 构造思考块开始事件。 */
    private fun thinkingBlock(index: Int): String = event {
        put("type", "content_block_start")
        put("index", index)
        put(
            "content_block",
            buildJsonObject {
                put("type", "thinking")
                put("thinking", "")
                put("signature", "")
            },
        )
    }

    /** 构造正文增量事件。 */
    private fun textDelta(index: Int, text: String): String = event {
        put("type", "content_block_delta")
        put("index", index)
        put(
            "delta",
            buildJsonObject {
                put("type", "text_delta")
                put("text", text)
            },
        )
    }

    /** 构造思考增量事件。 */
    private fun thinkingDelta(index: Int, thinking: String): String = event {
        put("type", "content_block_delta")
        put("index", index)
        put(
            "delta",
            buildJsonObject {
                put("type", "thinking_delta")
                put("thinking", thinking)
            },
        )
    }

    /** 构造思考签名增量事件。 */
    private fun signatureDelta(index: Int, signature: String): String = event {
        put("type", "content_block_delta")
        put("index", index)
        put(
            "delta",
            buildJsonObject {
                put("type", "signature_delta")
                put("signature", signature)
            },
        )
    }

    /** 构造内容块结束事件。 */
    private fun blockStop(index: Int): String = event {
        put("type", "content_block_stop")
        put("index", index)
    }

    /** 构造消息增量事件。 */
    private fun messageDelta(stopReason: String, outputTokens: Int): String = event {
        put("type", "message_delta")
        put(
            "delta",
            buildJsonObject { put("stop_reason", stopReason) },
        )
        put(
            "usage",
            buildJsonObject { put("output_tokens", outputTokens) },
        )
    }

    /** 构造单个 SSE 事件文本。 */
    private fun event(build: JsonObjectBuilder.() -> Unit): String =
        buildJsonObject(build).toString()

    /** 把事件文本拼接为 SSE 字节流。 */
    private fun sse(vararg payloads: String): InputStream =
        payloads.joinToString("") { "data: ${it.trim()}\n\n" }.byteInputStream()
}
