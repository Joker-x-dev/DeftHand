package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import java.io.InputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed

/**
 * Gemini Interactions 流式解析测试。
 *
 * 响应以步骤为单元，正文、思考、函数调用与托管搜索都按序号累积；完成事件只决定终态，
 * 未知输出类型、缺失参数、步骤未结束与预算终态都必须显式失败。
 *
 * @author Joker.X
 */
class GeminiInteractionsStreamTest {

    /** 正文步骤累积为完整回答。 */
    @Test
    fun `正文步骤累积为完整回答`() {
        val events = mutableListOf<ProviderEvent>()
        val assistant = GeminiInteractionsStream(events::add).read(
            sse(
                stepStart(index = 0, build = modelOutputStep("你")),
                stepDelta(
                    index = 0,
                    build = {
                        put("type", "text")
                        put("text", "好")
                    },
                ),
                stepStop(index = 0),
                interactionCompleted(status = "completed", usage = true),
            ),
            FakeAgentRunControl(),
        )
        assertEquals("你好", assistant.stringValue("content"))
        assertEquals("stop", assistant.stringValue("finish_reason"))
        val usage = events.filterIsInstance<ProviderEvent.Usage>().lastOrNull()
        assertEquals(5, usage?.usage?.contextTokens)
        assertNotNull(ProviderEphemeralState.geminiSteps(assistant))
        assertTrue(events.any { it is ProviderEvent.BlockEnd })
    }

    /** 函数参数增量拼接为完整调用。 */
    @Test
    fun `函数参数增量拼接为完整调用`() {
        val assistant = GeminiInteractionsStream(onEvent = {}).read(
            sse(
                stepStart(
                    index = 0,
                    build = {
                        put("type", "function_call")
                        put("id", "call_1")
                        put("name", "device_info")
                    },
                ),
                stepDelta(
                    index = 0,
                    build = {
                        put("type", "arguments_delta")
                        put("arguments", "{\"a\"")
                    },
                ),
                stepDelta(
                    index = 0,
                    build = {
                        put("type", "arguments_delta")
                        put("arguments", ":1}")
                    },
                ),
                stepStop(index = 0),
                interactionCompleted(status = "requires_action", usage = false),
            ),
            FakeAgentRunControl(),
        )
        assertEquals("tool_calls", assistant.stringValue("finish_reason"))
        val calls = requireNotNull(assistant.arrayValue("tool_calls"))
        assertEquals(1, calls.size)
        val call = calls[0] as JsonObject
        assertEquals("call_1", call.stringValue("id"))
        assertEquals("device_info", call.objectValue("function")?.stringValue("name"))
        assertEquals("{\"a\":1}", call.objectValue("function")?.stringValue("arguments"))
    }

    /** 要求执行工具但没有函数调用时显式失败。 */
    @Test
    fun `要求执行工具但无调用显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            GeminiInteractionsStream(onEvent = {}).read(
                sse(interactionCompleted(status = "requires_action", usage = false)),
                FakeAgentRunControl(),
            )
        }
        assertEquals("GEMINI_STREAM_INVALID", failure.code)
    }

    /** 未知输出类型显式失败。 */
    @Test
    fun `未知输出类型显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            GeminiInteractionsStream(onEvent = {}).read(
                sse(
                    stepStart(
                        index = 0,
                        build = {
                            put("type", "unknown_output")
                            putJsonArray("content") { }
                        },
                    ),
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("GEMINI_UNSUPPORTED_OUTPUT", failure.code)
    }

    /** 缺少完成事件时显式失败。 */
    @Test
    fun `缺少完成事件显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            GeminiInteractionsStream(onEvent = {}).read(sse("[DONE]"), FakeAgentRunControl())
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 预算终态不可重试。 */
    @Test
    fun `预算终态不可重试`() {
        val failure = assertFailsWith<AgentModelFailure> {
            GeminiInteractionsStream(onEvent = {}).read(
                sse(
                    stepStart(index = 0, build = modelOutputStep("部分")),
                    stepStop(index = 0),
                    interactionCompleted(status = "incomplete", usage = false),
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("MODEL_OUTPUT_LIMIT", failure.code)
        assertFalse(failure.retryable)
    }

    /** 步骤未结束时显式失败。 */
    @Test
    fun `步骤未结束显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            GeminiInteractionsStream(onEvent = {}).read(
                sse(
                    stepStart(index = 0, build = modelOutputStep("未完成")),
                    interactionCompleted(status = "completed", usage = false),
                ),
                FakeAgentRunControl(),
            )
        }
        assertEquals("STREAM_INCOMPLETE", failure.code)
    }

    /** 构造正文步骤对象。 */
    private fun modelOutputStep(text: String): JsonObjectBuilder.() -> Unit = {
        put("type", "model_output")
        putJsonArray("content") {
            add(
                buildJsonObject {
                    put("type", "text")
                    put("text", text)
                },
            )
        }
    }

    /** 构造步骤开始事件。 */
    private fun stepStart(index: Int, build: JsonObjectBuilder.() -> Unit): String = event {
        put("event_type", "step.start")
        put("index", index)
        put("step", buildJsonObject(build))
    }

    /** 构造步骤增量事件。 */
    private fun stepDelta(index: Int, build: JsonObjectBuilder.() -> Unit): String = event {
        put("event_type", "step.delta")
        put("index", index)
        put("delta", buildJsonObject(build))
    }

    /** 构造步骤结束事件。 */
    private fun stepStop(index: Int): String = event {
        put("event_type", "step.stop")
        put("index", index)
    }

    /** 构造交互终态事件。 */
    private fun interactionCompleted(status: String, usage: Boolean): String = event {
        put("event_type", "interaction.completed")
        put(
            "interaction",
            buildJsonObject {
                put("status", status)
                if (usage) {
                    put(
                        "usage",
                        buildJsonObject {
                            put("total_tokens", 5)
                            put("total_input_tokens", 3)
                            put("total_output_tokens", 2)
                        },
                    )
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
