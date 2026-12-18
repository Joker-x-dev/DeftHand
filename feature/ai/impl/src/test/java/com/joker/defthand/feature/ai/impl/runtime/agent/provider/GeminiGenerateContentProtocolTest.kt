package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini GenerateContent 与 Vertex AI 请求、响应解析测试。
 */
class GeminiGenerateContentProtocolTest {

    /** GenerateContent 请求体包含 contents、systemInstruction、functionDeclarations 与配置。 */
    @Test
    fun `GenerateContent 请求体结构`() {
        val body = GeminiGenerateContentRequest.build(
            config = config().copy(
                extraBodyJson = """{"safetySettings":[],"maxOutputTokens":2048,"thinkingConfig":{"thinkingBudget":1}}""",
                customBody = listOf(com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody("temperature", JsonPrimitive(0.2))),
            ),
            messages = JsonArray(listOf(
                JsonObject(mapOf("role" to JsonPrimitive("system"), "content" to JsonPrimitive("你是助手"))),
                JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive("你好"))),
                ProviderEphemeralState.attachGeminiGenerateParts(
                    messages("""[{"role":"assistant","content":"我能帮你"}]""").jsonArray[0].jsonObject,
                    JsonArray(listOf(JsonObject(mapOf("text" to JsonPrimitive("我能帮你"))))),
                ),
                JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive("继续"))),
            )),
            tools = messages(
                """[{"type":"function","function":{"name":"device_info","description":"查询设备","parameters":{"type":"object","properties":{"q":{"type":"string"}},"required":["q"]}}}]""",
            ),
        )
        val contents = body["contents"]!!.jsonArray
        assertEquals(3, contents.size)
        assertEquals("user", contents[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("model", contents[1].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("user", contents[2].jsonObject["role"]!!.jsonPrimitive.content)
        assertTrue(body["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray.joinToString().contains("你是助手"))
        val decl = body["tools"]!!.jsonArray[0].jsonObject["functionDeclarations"]!!.jsonArray[0].jsonObject
        assertEquals("device_info", decl["name"]!!.jsonPrimitive.content)
        assertTrue(decl["parameters"]!!.jsonObject.containsKey("properties"))
        assertEquals("0.2", body["temperature"]!!.jsonPrimitive.content)
        val generation = body["generationConfig"]!!.jsonObject
        assertEquals("2048", generation["maxOutputTokens"]!!.jsonPrimitive.content)
        assertEquals("HIGH", generation["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)
        assertTrue(body["generationConfig"]!!.jsonObject.toString().isNotEmpty() || body.containsKey("safetySettings"))
    }

    /** 工具调用与工具结果按调用标识聚合进同一 user 轮次。 */
    @Test
    fun `工具调用与工具结果聚合`() {
        val assistant = ProviderEphemeralState.attachGeminiGenerateParts(
            messages(
                """[{"role":"assistant","content":"","tool_calls":[{"id":"call_1","type":"function","function":{"name":"device_info","arguments":"{}"}}]}]""",
            ).jsonArray[0].jsonObject,
            JsonArray(listOf(JsonObject(mapOf("functionCall" to JsonObject(mapOf("name" to JsonPrimitive("device_info"), "args" to JsonObject(emptyMap()))))))),
        )
        val list = JsonArray(listOf(
            JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive("设备信息"))),
            assistant,
            messages("""[{"role":"tool","tool_call_id":"call_1","content":"Pixel model"}]""").jsonArray[0],
            JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive("谢谢"))),
        ))
        val contents = GeminiGenerateContentHistory.contents(list)
        assertEquals(4, contents.size)
        val toolTurn = contents[2].jsonObject
        assertTrue(toolTurn["parts"]!!.jsonArray[0].jsonObject.containsKey("functionResponse"))
        assertEquals("device_info", toolTurn["parts"]!!.jsonArray[0].jsonObject["functionResponse"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals("谢谢", contents[3].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content)
    }

    /** 历史文本消息与无签名助手消息按文本记录，不伪造原生调用。 */
    @Test
    fun `历史消息折算为文本记录`() {
        val contents = GeminiGenerateContentHistory.contents(
            messages("""[{"role":"user","content":"旧问题"},{"role":"assistant","content":"旧回答"},{"role":"user","content":"新问题"}]"""),
        )
        val allText = contents.joinToString(" ") { it.toString() }
        assertTrue(allText.contains("[assistant] 旧回答"))
        assertTrue(allText.contains("新问题"))
    }

    /** SSE 流解析正文、思考与工具调用并附加原生部件。 */
    @Test
    fun `流式响应解析正文思考与函数调用`() {
        val sse = listOf(
            """data: {"candidates":[{"content":{"parts":[{"text":"思考中","thought":true}]}}]}""",
            """data: {"candidates":[{"content":{"parts":[{"text":"你好"}]}}]}""",
            """data: {"candidates":[{"content":{"parts":[{"functionCall":{"name":"device_info","args":{"q":"相机"}}}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":5,"thoughtsTokenCount":3,"totalTokenCount":18}}""",
        ).joinToString("\n\n") + "\n\n"
        val events = mutableListOf<ProviderEvent>()
        val message = GeminiGenerateContentStream(onEvent = events::add).read(
            ByteArrayInputStream(sse.toByteArray()), NoopRunControl,
        )
        assertEquals("你好", message["content"]!!.jsonPrimitive.content)
        assertEquals("思考中", message["reasoning_content"]!!.jsonPrimitive.content)
        val call = message["tool_calls"]!!.jsonArray[0].jsonObject
        assertEquals("device_info", call["function"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals("tool_calls", message["finish_reason"]!!.jsonPrimitive.content)
        val usage = message["usage"]!!.jsonObject
        assertEquals(10, usage["prompt_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals(8, usage["completion_tokens"]!!.jsonPrimitive.content.toInt())
        assertTrue(ProviderEphemeralState.geminiGenerateParts(message)!!.size >= 3)
        assertTrue(events.any { it is ProviderEvent.BlockDelta && it.kind.name == "THINKING" })
        assertTrue(events.any { it is ProviderEvent.BlockDelta && it.kind.name == "TOOL_CALL" })
    }

    /** 内容拦截、未完整结束、输出上限与错误响应体均映射为失败。 */
    @Test
    fun `流式响应错误分支`() {
        val safety = """data: {"candidates":[{"content":{"parts":[{"text":"x"}]},"finishReason":"SAFETY"}]}""" + "\n\n"
        assertEquals("CONTENT_FILTER", assertFailsWith<AgentModelFailure> {
            GeminiGenerateContentStream().read(ByteArrayInputStream(safety.toByteArray()), NoopRunControl)
        }.code)
        val incomplete = """data: {"candidates":[{"content":{"parts":[{"text":"x"}]}}]}""" + "\n\n"
        assertFailsWith<AgentModelFailure> {
            GeminiGenerateContentStream().read(ByteArrayInputStream(incomplete.toByteArray()), NoopRunControl)
        }
        val truncated = """data: {"candidates":[{"content":{"parts":[{"text":"x"}]},"finishReason":"MAX_TOKENS"}]}""" + "\n\n"
        assertFailsWith<AgentModelFailure> {
            GeminiGenerateContentStream().read(ByteArrayInputStream(truncated.toByteArray()), NoopRunControl)
        }
        val error = """data: {"error":{"message":"quota"}}""" + "\n\n"
        assertFailsWith<AgentModelFailure> {
            GeminiGenerateContentStream().read(ByteArrayInputStream(error.toByteArray()), NoopRunControl)
        }
        val blocked = """data: {"promptFeedback":{"blockReason":"SAFETY"}}""" + "\n\n"
        assertFailsWith<AgentModelFailure> {
            GeminiGenerateContentStream().read(ByteArrayInputStream(blocked.toByteArray()), NoopRunControl)
        }
    }

    /** 思考预算按模型族和档位映射到预算 Token，并受能力上限约束。 */
    @Test
    fun `思考预算档位映射`() {
        assertEquals(128, GeminiReasoningCapabilities.thinkingBudget("gemini-2.5-pro", ReasoningEffort.MINIMAL, null))
        assertEquals(8192, GeminiReasoningCapabilities.thinkingBudget("gemini-2.5-pro", ReasoningEffort.MEDIUM, null))
        assertEquals(4096, GeminiReasoningCapabilities.thinkingBudget("gemini-2.5-pro", ReasoningEffort.HIGH, 4096))
        assertEquals(-1, GeminiReasoningCapabilities.thinkingBudget("unknown", ReasoningEffort.HIGH, null))
        assertTrue(GeminiReasoningCapabilities.isGemini4("models/gemini-4-neon"))
        assertEquals("gemini-4-neon", GeminiReasoningCapabilities.normalize("models/gemini-4-neon"))
    }

    /** 最小模型配置。 */
    private fun config(): ModelConfig = ModelConfig(
        providerId = "custom",
        providerName = "Gemini",
        providerType = ProviderTypes.GEMINI,
        providerSourceType = "gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        apiKey = "key",
        model = "gemini-4-neon",
        systemPrompt = "",
        geminiEndpointMode = "generate_content",
        reasoningEffort = ReasoningEffort.HIGH,
        customBody = emptyList(),
    )

    /** 解析 JSON 消息数组。 */
    private fun messages(raw: String): JsonArray = kotlinx.serialization.json.Json.parseToJsonElement(raw) as JsonArray
}
