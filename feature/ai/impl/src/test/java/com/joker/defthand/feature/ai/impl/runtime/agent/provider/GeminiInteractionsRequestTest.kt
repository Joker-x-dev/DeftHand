package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.browser.history

/**
 * Gemini Interactions 请求体构造测试。
 *
 * Interactions 端点以步骤数组表达输入，系统指令单独成字段；历史对话与工具链需要折算为
 * 文本记录，工具选择与思考档位由运行配置决定。
 *
 * @author Joker.X
 */
class GeminiInteractionsRequestTest {

    /** 系统指令单独成字段并去除模型标识前缀。 */
    @Test
    fun `系统指令单独成字段并去除模型前缀`() {
        val body = GeminiInteractionsRequest.build(
            config = config(model = "models/gemini-3-pro"),
            messages = messages(
                """
                [{"role":"system","content":"你是助手"},{"role":"user","content":"你好"}]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        assertEquals("gemini-3-pro", body.stringValue("model"))
        assertEquals("你是助手", body.stringValue("system_instruction"))
        assertEquals(true, body.booleanValue("stream"))
        assertEquals(false, body.booleanValue("store"))
        assertNull(body.arrayValue("tools"))
    }

    /** 历史对话与工具链折算为文本记录。 */
    @Test
    fun `历史对话折算为文本记录`() {
        val body = GeminiInteractionsRequest.build(
            config = config(),
            messages = messages(
                """
                [
                  {"role":"user","content":"你好"},
                  {"role":"assistant","content":"收到"},
                  {"role":"tool","tool_call_id":"call_1","content":"可用"}
                ]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        val input = requireNotNull(body.arrayValue("input"))
        assertEquals(2, input.size)
        val first = input[0] as JsonObject
        assertEquals("user_input", first.stringValue("type"))
        val history = input[1] as JsonObject
        assertEquals("user_input", history.stringValue("type"))
        val text = requireNotNull(history.arrayValue("content"))[0] as JsonObject
        assertTrue(text.stringValue("text").orEmpty().contains("[assistant]"))
        assertTrue(text.stringValue("text").orEmpty().contains("[tool]"))
    }

    /** 工具声明转换并追加托管搜索工具。 */
    @Test
    fun `工具声明转换并追加托管搜索`() {
        val body = GeminiInteractionsRequest.build(
            config = config(hostedWebSearchEnabled = true),
            messages = messages("""[{"role":"user","content":"搜索"}]"""),
            tools = messages(
                """
                [{"type":"function","function":{"name":"device_info","description":"查询设备",
                  "parameters":{"type":"object","properties":{},"required":[]}}}]
                """,
            ),
        )
        val tools = requireNotNull(body.arrayValue("tools"))
        assertEquals(2, tools.size)
        assertEquals("device_info", (tools[0] as JsonObject).stringValue("name"))
        assertEquals("google_search", (tools[1] as JsonObject).stringValue("type"))
        val generation = requireNotNull(body.objectValue("generation_config"))
        assertEquals("validated", generation.stringValue("tool_choice"))
    }

    /** 思考档位写入生成配置。 */
    @Test
    fun `思考档位写入生成配置`() {
        val body = GeminiInteractionsRequest.build(
            config = config(reasoningEffort = ReasoningEffort.LOW),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = JsonArray(emptyList()),
        )
        val generation = requireNotNull(body.objectValue("generation_config"))
        assertEquals("low", generation.stringValue("thinking_level"))
        assertEquals("auto", generation.stringValue("thinking_summaries"))
    }

    /** 不支持关闭思考的端点把关闭请求按默认处理。 */
    @Test
    fun `关闭思考按默认档位处理`() {
        val body = GeminiInteractionsRequest.build(
            config = config(reasoningEffort = ReasoningEffort.OFF),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = JsonArray(emptyList()),
        )
        val generation = requireNotNull(body.objectValue("generation_config"))
        assertNull(generation.stringValue("thinking_level"))
        assertEquals("auto", generation.stringValue("thinking_summaries"))
    }

    /** 协议不支持的思考档位显式失败。 */
    @Test
    fun `不支持思考档位显式失败`() {
        assertFailsWith<IllegalArgumentException> {
            GeminiInteractionsRequest.build(
                config = config(reasoningEffort = ReasoningEffort.XHIGH),
                messages = messages("""[{"role":"user","content":"你好"}]"""),
                tools = JsonArray(emptyList()),
            )
        }
    }

    /** 压缩请求保留工具声明但禁止调用。 */
    @Test
    fun `压缩请求禁止调用工具`() {
        val body = GeminiInteractionsRequest.build(
            config = config(),
            messages = messages("""[{"role":"user","content":"总结"}]"""),
            tools = messages(
                """
                [{"type":"function","function":{"name":"device_info","description":"查询设备",
                  "parameters":{"type":"object"}}}]
                """,
            ),
            purpose = ProviderRequestPurpose.COMPACTION,
        )
        val generation = requireNotNull(body.objectValue("generation_config"))
        assertEquals("none", generation.stringValue("tool_choice"))
        assertEquals(1, requireNotNull(body.arrayValue("tools")).size)
    }

    /** 解析消息数组。 */
    private fun messages(raw: String): JsonArray = Json.parseToJsonElement(raw).jsonArray

    /** 构造只带必要字段的模型配置。 */
    private fun config(
        model: String = "gemini-3-pro",
        reasoningEffort: ReasoningEffort? = null,
        hostedWebSearchEnabled: Boolean = false,
    ): ModelConfig = ModelConfig(
        providerType = ProviderTypes.GEMINI,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        apiKey = "key",
        model = model,
        systemPrompt = "你是模型",
        hostedWebSearchEnabled = hostedWebSearchEnabled,
        reasoningEffort = reasoningEffort,
    )
}
