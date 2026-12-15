package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.ai.api.runtime.AiUsage
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import java.util.concurrent.CancellationException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.cancelled

/**
 * 端侧 Provider 客户端测试。
 *
 * 锁定响应归一化、流式事件顺序、思考增量、文本工具调用与失败映射：端侧引擎不支持结构化工具调用，
 * 客户端必须把模型输出的 JSON 还原成云端一致的 tool_calls，同时不把普通正文伪造成工具调用。
 *
 * @author Joker.X
 */
class LocalAgentProviderClientTest {

    /** 协议类型与能力声明。 */
    @Test
    fun `端侧协议不声明工具调用能力`() {
        val client = LocalAgentProviderClient(FakeLocalAgentEngine())
        assertEquals(ProviderTypes.LOCAL, client.providerType)
        assertEquals(AgentEndpointKind.LOCAL, client.capabilities.endpointKind)
        assertFalse(client.capabilities.streamingToolCalls)
        assertFalse(client.capabilities.parallelToolCalls)
        assertFalse(client.capabilities.strictTools)
        assertFalse(client.capabilities.toolResultImages)
        assertTrue(client.capabilities.imageInput)
    }

    /** 工具声明不参与请求，响应也不含工具调用。 */
    @Test
    fun `工具声明不进入端侧请求`() {
        val engine = FakeLocalAgentEngine(AiResponse.Success("直接回答"))
        val client = LocalAgentProviderClient(engine)
        val response = client.complete(
            request(user("你好"), toolsPublished = true),
            FakeAgentRunControl(),
        )
        assertNull(response.assistantMessage["tool_calls"])
        assertEquals("直接回答", response.assistantMessage.stringValue("content"))
        assertEquals(AssistantStopReason.END_TURN, response.stopReason)
    }

    /** 发布的工具声明作为原生工具交给端侧引擎，且由主循环执行而非引擎自动执行。 */
    @Test
    fun `工具声明作为原生工具交给端侧引擎`() {
        val engine = FakeLocalAgentEngine(AiResponse.Success("直接回答"))
        val client = LocalAgentProviderClient(engine)
        client.complete(request(user("你好"), toolsPublished = true), FakeAgentRunControl())
        assertEquals(1, engine.lastNativeTools.size)
        assertTrue(engine.lastNativeTools.single().descriptionJson.contains("\"name\":\"tap\""))
        assertFalse(engine.lastAutomaticToolCalling)
        assertEquals(1, engine.chatCount)
    }

    /** 正文以单块增量下发并正常结束。 */
    @Test
    fun `正文以单块增量下发`() {
        val engine = FakeLocalAgentEngine(AiResponse.Success("端侧回答"))
        val client = LocalAgentProviderClient(engine)
        val events = mutableListOf<ProviderEvent>()
        val response = client.complete(
            request(user("你好")),
            FakeAgentRunControl(),
            events::add,
        )
        assertEquals(listOf("你好"), engine.lastMessages.map { it.content })
        assertEquals(
            listOf(
                ProviderEvent.RequestStarted,
                ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, 0),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, 0, "端侧回答"),
                ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.TEXT, 0, content = "端侧回答"),
                ProviderEvent.Completed("stop"),
            ),
            events,
        )
        assertEquals(AgentEvent.AssistantBlockKind.TEXT, (events[1] as ProviderEvent.BlockStart).kind)
        assertEquals(AssistantStopReason.END_TURN, response.stopReason)
        assertEquals(AgentMessageRoles.ASSISTANT, response.assistantMessage.stringValue("role"))
    }

    /** 引擎历史包含合并后的系统指令。 */
    @Test
    fun `引擎历史包含合并后的系统指令`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        client.complete(
            request(
                system("角色约束"),
                system("工具清单"),
                user("你好"),
            ),
            FakeAgentRunControl(),
        )
        assertEquals(
            listOf(
                AiRole.System to "角色约束\n\n工具清单",
                AiRole.User to "你好",
            ),
            engine.lastMessages.map { it.role to it.content },
        )
    }

    /** 预加载先于推理执行，且不重建引擎。 */
    @Test
    fun `预加载先于推理执行`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        client.complete(request(user("你好")), FakeAgentRunControl())
        client.complete(request(user("再来一次")), FakeAgentRunControl())
        assertEquals(2, engine.preloadCount)
        assertEquals(2, engine.chatCount)
        assertEquals(0, engine.releaseCount)
    }

    /** 本轮截图传给端侧引擎。 */
    @Test
    fun `本轮截图传给端侧引擎`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        client.complete(request(userWithImage("看图")), FakeAgentRunControl())
        assertEquals("QUJD", engine.lastImageBase64)
    }

    /** 推理失败提升为不可重试的模型失败。 */
    @Test
    fun `推理失败提升为模型失败`() {
        val client = LocalAgentProviderClient(
            FakeLocalAgentEngine(AiResponse.Failure("端侧模型未下载：Gemma")),
        )
        val failure = assertFailsWith<AgentModelFailure> {
            client.complete(request(user("你好")), FakeAgentRunControl())
        }
        assertEquals("LOCAL_INFERENCE_FAILED", failure.code)
        assertFalse(failure.retryable)
        assertEquals("端侧模型未下载：Gemma", failure.message)
    }

    /** 空结果提升为模型失败。 */
    @Test
    fun `空结果提升为模型失败`() {
        val client = LocalAgentProviderClient(
            FakeLocalAgentEngine(AiResponse.Empty("本地模型返回空内容")),
        )
        val failure = assertFailsWith<AgentModelFailure> {
            client.complete(request(user("你好")), FakeAgentRunControl())
        }
        assertEquals("LOCAL_EMPTY_RESPONSE", failure.code)
        assertEquals("本地模型返回空内容", failure.message)
    }

    /** 取消运行时不触及引擎。 */
    @Test
    fun `取消后不调用端侧引擎`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        assertFailsWith<CancellationException> {
            client.complete(request(user("你好")), FakeAgentRunControl(cancelled = true))
        }
        assertEquals(0, engine.preloadCount)
        assertEquals(0, engine.chatCount)
    }

    /** 引擎上报的用量投影为 Provider 事件。 */
    @Test
    fun `用量随成功响应下发`() {
        val engine = FakeLocalAgentEngine(
            AiResponse.Success("回答", AiUsage(inputTokens = 12, outputTokens = 6, cachedTokens = 2)),
        )
        val client = LocalAgentProviderClient(engine)
        val events = mutableListOf<ProviderEvent>()
        client.complete(request(user("你好")), FakeAgentRunControl(), events::add)
        val usage = events.filterIsInstance<ProviderEvent.Usage>().single()
        assertEquals(12, usage.usage.inputTokens)
        assertEquals(6, usage.usage.outputTokens)
        assertEquals(2, usage.usage.cachedTokens)
    }

    /** 正文分片按流式事件下发。 */
    @Test
    fun `正文分片逐段下发`() {
        val engine = FakeLocalAgentEngine(AiResponse.Success("你好"))
        engine.deltas = listOf("你" to "", "好" to "")
        val client = LocalAgentProviderClient(engine)
        val events = mutableListOf<ProviderEvent>()
        client.complete(request(user("你好")), FakeAgentRunControl(), events::add)
        assertEquals(
            listOf(
                ProviderEvent.RequestStarted,
                ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, 0),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, 0, "你"),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, 0, "好"),
                ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.TEXT, 0, content = "你好"),
                ProviderEvent.Completed("stop"),
            ),
            events,
        )
    }

    /** 思考增量按思考块下发。 */
    @Test
    fun `思考分片按思考块下发`() {
        val engine = FakeLocalAgentEngine(AiResponse.Success("答案"))
        engine.deltas = listOf("" to "先想", "" to "一下", "答案" to "")
        val client = LocalAgentProviderClient(engine)
        val events = mutableListOf<ProviderEvent>()
        client.complete(request(user("你好")), FakeAgentRunControl(), events::add)
        assertEquals(
            listOf(
                ProviderEvent.RequestStarted,
                ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.THINKING, 0),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.THINKING, 0, "先想"),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.THINKING, 0, "一下"),
                ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, 0),
                ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, 0, "答案"),
                ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.THINKING, 0, content = "先想一下"),
                ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.TEXT, 0, content = "答案"),
                ProviderEvent.Completed("stop"),
            ),
            events,
        )
    }

    /** 文本工具调用还原成云端一致的 tool_calls。 */
    @Test
    fun `文本工具调用还原为结构化调用`() {
        val engine = FakeLocalAgentEngine(
            AiResponse.Success("{\"tool_calls\":[{\"name\":\"tap_element\",\"arguments\":{\"index\":1}}]}"),
        )
        engine.deltas = listOf("{\"tool_calls\":[{\"name\":\"tap_element\"" to "")
        val client = LocalAgentProviderClient(engine)
        val events = mutableListOf<ProviderEvent>()
        val response = client.complete(request(user("打开设置"), toolsPublished = true), FakeAgentRunControl(), events::add)
        val calls = response.assistantMessage["tool_calls"] as JsonArray
        assertEquals(1, calls.size)
        assertEquals(AssistantStopReason.TOOL_USE, response.stopReason)
        assertEquals("", response.assistantMessage.stringValue("content"))
        assertTrue(events.any { event ->
            event is ProviderEvent.BlockStart && event.kind == AgentEvent.AssistantBlockKind.TOOL_CALL
        })
        // 工具调用候选在输出结束前不产生正文块，避免 JSON 闪现在界面上。
        assertFalse(events.any { event ->
            event is ProviderEvent.BlockStart && event.kind == AgentEvent.AssistantBlockKind.TEXT
        })
    }

    /** 对话请求沿用模型设置，不强制覆盖思考开关。 */
    @Test
    fun `对话请求沿用模型思考设置`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        client.complete(request(user("你好")), FakeAgentRunControl())
        assertNull(engine.lastEnableThinking)
    }

    /** 辅助请求关闭思考。 */
    @Test
    fun `标题请求关闭思考`() {
        val engine = FakeLocalAgentEngine()
        val client = LocalAgentProviderClient(engine)
        client.complete(
            request(user("标题"), purpose = ProviderRequestPurpose.TITLE_GENERATION),
            FakeAgentRunControl(),
        )
        assertEquals(false, engine.lastEnableThinking)
    }

    /** 构造一条协议无关请求。 */
    private fun request(
        vararg messages: JsonObject,
        toolsPublished: Boolean = false,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): ProviderRequest = ProviderRequest(
        config = ModelConfig(
            providerId = "local",
            providerName = "端侧模型",
            providerType = ProviderTypes.LOCAL,
            baseUrl = "",
            apiKey = "",
            model = "gemma",
            systemPrompt = "",
        ),
        messages = JsonArray(messages.toList()),
        tools = if (toolsPublished) {
            JsonArray(
                listOf(
                    buildJsonObject {
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", "tap")
                            putJsonObject("parameters") { put("type", "object") }
                        }
                    },
                ),
            )
        } else {
            JsonArray(emptyList())
        },
        purpose = purpose,
    )

    /** 构造系统消息。 */
    private fun system(text: String): JsonObject = buildJsonObject {
        put("role", AgentMessageRoles.SYSTEM)
        put("content", text)
    }

    /** 构造用户消息。 */
    private fun user(text: String): JsonObject = buildJsonObject {
        put("role", AgentMessageRoles.USER)
        put("content", text)
    }

    /** 构造携带内联截图的用户消息。 */
    private fun userWithImage(text: String): JsonObject = buildJsonObject {
        put("role", AgentMessageRoles.USER)
        put(
            "content",
            buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", text) })
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        putJsonObject("image_url") { put("url", "data:image/jpeg;base64,QUJD") }
                    },
                )
            },
        )
    }
}
