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
import kotlinx.serialization.json.putJsonArray
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed

/**
 * OpenAI Responses 流式解析测试。
 *
 * 解析器要把增量累积为完整助手消息、把工具参数拼接为调用数组，并对缺少终态的流显式失败；
 * 终态失败与流内错误必须归类为可重试或不可重试的失败原因码。
 *
 * @author Joker.X
 */
class OpenAiResponsesStreamTest {

    /** 正文增量与终态合并为助手消息。 */
    @Test
    fun `正文增量与终态合并`() {
        val events = mutableListOf<ProviderEvent>()
        val assistant = OpenAiResponsesStream(events::add).read(
            sse(
                event {
                    put("type", "response.output_text.delta")
                    put("item_id", "msg_1")
                    put("output_index", 0)
                    put("content_index", 0)
                    put("delta", "你好")
                },
                event {
                    put("type", "response.output_text.done")
                    put("item_id", "msg_1")
                    put("output_index", 0)
                    put("content_index", 0)
                    put("text", "你好")
                },
                completed(withOutput = true, text = "你好"),
            ),
            FakeAgentRunControl(),
        )
        assertEquals("你好", assistant.stringValue("content"))
        assertEquals("stop", assistant.stringValue("finish_reason"))
        val usage = events.filterIsInstance<ProviderEvent.Usage>().lastOrNull()
        assertEquals(3, usage?.usage?.inputTokens)
        assertTrue(events.any { it is ProviderEvent.BlockDelta })
        assertTrue(events.any { it is ProviderEvent.BlockEnd })
        assertTrue(events.any { it is ProviderEvent.Usage })
    }

    /** 工具参数增量拼接为完整调用。 */
    @Test
    fun `工具参数增量拼接为完整调用`() {
        val assistant = OpenAiResponsesStream { }.read(
            sse(
                event {
                    put("type", "response.output_item.added")
                    put("output_index", 0)
                    put("item", functionCall(arguments = ""))
                },
                event {
                    put("type", "response.function_call_arguments.delta")
                    put("item_id", "item_1")
                    put("delta", "{\"city\"")
                },
                event {
                    put("type", "response.function_call_arguments.delta")
                    put("item_id", "item_1")
                    put("delta", ":\"北京\"}")
                },
                event {
                    put("type", "response.output_item.done")
                    put("output_index", 0)
                    put("item", functionCall(arguments = "{\"city\":\"北京\"}"))
                },
                completed(withOutput = false, text = ""),
            ),
            FakeAgentRunControl(),
        )
        assertEquals("tool_calls", assistant.stringValue("finish_reason"))
        val calls = requireNotNull(assistant.arrayValue("tool_calls"))
        assertEquals(1, calls.size)
        val call = calls[0] as JsonObject
        assertEquals("call_1", call.stringValue("id"))
        val function = requireNotNull(call.objectValue("function"))
        assertEquals("device_info", function.stringValue("name"))
        assertEquals("{\"city\":\"北京\"}", function.stringValue("arguments"))
    }

    /** 终态失败归类为流错误。 */
    @Test
    fun `终态失败归类为流错误`() {
        val failure = assertFailsWith<AgentModelFailure> {
            OpenAiResponsesStream { }.read(
                sse(
                    event {
                        put("type", "response.failed")
                        put(
                            "response",
                            buildJsonObject {
                                put("status", "failed")
                                put(
                                    "error",
                                    buildJsonObject {
                                        put("type", "server_error")
                                        put("message", "上游不可用")
                                    },
                                )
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

    /** 缺少终态事件时流视为未正常结束。 */
    @Test
    fun `缺少终态事件视为未正常结束`() {
        val failure = assertFailsWith<AgentModelFailure> {
            OpenAiResponsesStream { }.read(
                sse(
                    event {
                        put("type", "response.output_text.delta")
                        put("item_id", "msg_1")
                        put("output_index", 0)
                        put("delta", "你好")
                    },
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
        assertTrue(failure.retryable)
    }

    /** 没有任何事件时显式失败。 */
    @Test
    fun `没有事件时显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            OpenAiResponsesStream { }.read(sse(), FakeAgentRunControl())
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 未携带终态输出时以增量复原正文。 */
    @Test
    fun `终态输出为空时以增量复原`() {
        val assistant = OpenAiResponsesStream { }.read(
            sse(
                event {
                    put("type", "response.output_text.delta")
                    put("item_id", "msg_1")
                    put("output_index", 0)
                    put("delta", "部分")
                },
                completed(withOutput = false, text = ""),
            ),
            FakeAgentRunControl(),
        )
        assertEquals("部分", assistant.stringValue("content"))
        assertNull(ProviderEphemeralState.responsesOutputItems(assistant))
    }

    /** 构造函数调用条目。 */
    private fun functionCall(arguments: String): JsonObject = buildJsonObject {
        put("type", "function_call")
        put("id", "item_1")
        put("call_id", "call_1")
        put("name", "device_info")
        put("arguments", arguments)
    }

    /** 构造终态完成事件。 */
    private fun completed(withOutput: Boolean, text: String): String = event {
        put("type", "response.completed")
        put(
            "response",
            buildJsonObject {
                put("status", "completed")
                put(
                    "usage",
                    buildJsonObject {
                        put("input_tokens", 3)
                        put("output_tokens", 2)
                        put("total_tokens", 5)
                    },
                )
                if (withOutput) {
                    putJsonArray("output") {
                        add(
                            buildJsonObject {
                                put("type", "message")
                                put("id", "msg_1")
                                putJsonArray("content") {
                                    add(
                                        buildJsonObject {
                                            put("type", "output_text")
                                            put("text", text)
                                        },
                                    )
                                }
                            },
                        )
                    }
                } else {
                    putJsonArray("output") { }
                }
            },
        )
    }

    /** 构造单个 SSE 事件文本。 */
    private fun event(build: JsonObjectBuilder.() -> Unit): String =
        buildJsonObject(build).toString()

    /** 把事件文本拼接为 SSE 字节流。 */
    private fun sse(vararg payloads: String): InputStream =
        payloads.joinToString("") { "data: ${it.trim()}\n\n" }.byteInputStream()
}
