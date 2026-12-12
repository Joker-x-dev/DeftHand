package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * OpenAI Responses 请求体构造测试。
 *
 * Responses 端点的消息与工具结构都与 Chat Completions 不同，投影错误会让工具回合无法继续；
 * 托管联网开关与压缩用途还决定工具集合与调用策略。
 *
 * @author Joker.X
 */
class OpenAiResponsesRequestTest {

    /** 系统指令收敛为顶层 instructions，工具结果表达为 function_call_output。 */
    @Test
    fun `系统指令与工具结果投影正确`() {
        val body = OpenAiResponsesRequest.build(
            config = config(),
            messages = messages(
                """
                [
                  {"role":"system","content":"你是 DeftHand"},
                  {"role":"user","content":"查看设备"},
                  {"role":"assistant","content":"","tool_calls":[
                    {"id":"call_1","type":"function","function":{"name":"device_info","arguments":"{}"}}
                  ]},
                  {"role":"tool","tool_call_id":"call_1","content":"设备可用"}
                ]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        assertEquals("你是 DeftHand", body.stringValue("instructions"))
        assertEquals(true, body.booleanValue("stream"))
        assertEquals(false, body.booleanValue("store"))
        assertFalse("messages" in body)
        val input = requireNotNull(body.arrayValue("input"))
        assertEquals(3, input.size)
        val user = input[0] as JsonObject
        assertEquals("message", user.stringValue("type"))
        assertEquals(AgentMessageRoles.USER, user.stringValue("role"))
        val call = input[1] as JsonObject
        assertEquals("function_call", call.stringValue("type"))
        assertEquals("call_1", call.stringValue("call_id"))
        assertEquals("device_info", call.stringValue("name"))
        assertEquals("{}", call.stringValue("arguments"))
        val output = input[2] as JsonObject
        assertEquals("function_call_output", output.stringValue("type"))
        assertEquals("call_1", output.stringValue("call_id"))
        assertEquals("设备可用", output.stringValue("output"))
    }

    /** 工具声明去除 function 外层包装，启用托管联网时追加托管搜索工具。 */
    @Test
    fun `工具声明扁平化并追加托管搜索`() {
        val tools = messages(
            """
            [
              {"type":"function","function":{"name":"device_info","description":"查询设备",
                "parameters":{"type":"object","properties":{},"required":[]}}},
              {"type":"function","function":{"name":"web_search","description":"搜索",
                "parameters":{"type":"object"}}}
            ]
            """,
        )
        val body = OpenAiResponsesRequest.build(
            config = config(hostedWebSearchEnabled = true),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = tools,
        )
        val converted = requireNotNull(body.arrayValue("tools"))
        assertEquals(2, converted.size)
        val function = converted[0] as JsonObject
        assertEquals("function", function.stringValue("type"))
        assertEquals("device_info", function.stringValue("name"))
        assertNull(function.objectValue("function"))
        assertEquals(false, function.booleanValue("strict"))
        // 托管联网开启后自建搜索工具被移除，改由服务端托管搜索承担。
        val hosted = converted[1] as JsonObject
        assertEquals("web_search", hosted.stringValue("type"))
    }

    /** 未启用托管联网时工具声明不追加搜索工具。 */
    @Test
    fun `未启用托管联网不追加搜索工具`() {
        val body = OpenAiResponsesRequest.build(
            config = config(),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = messages(
                """
                [{"type":"function","function":{"name":"web_search","description":"搜索",
                  "parameters":{"type":"object"}}}]
                """,
            ),
        )
        val converted = requireNotNull(body.arrayValue("tools"))
        assertEquals(1, converted.size)
        assertEquals("web_search", (converted[0] as JsonObject).stringValue("name"))
        assertEquals("auto", body.stringValue("tool_choice"))
    }

    /** 上下文压缩请求保留工具声明但禁止调用。 */
    @Test
    fun `压缩请求禁止调用工具`() {
        val body = OpenAiResponsesRequest.build(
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
        assertEquals("none", body.stringValue("tool_choice"))
    }

    /** 多模态正文投影为 input_text 与 input_image 部件。 */
    @Test
    fun `多模态正文投影为输入部件`() {
        val body = OpenAiResponsesRequest.build(
            config = config(),
            messages = messages(
                """
                [{"role":"user","content":[
                  {"type":"text","text":"看截图"},
                  {"type":"image_url","image_url":{"url":"https://example.com/a.png"}}
                ]}]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        val content = requireNotNull(((body.arrayValue("input") ?: JsonArray(emptyList()))[0] as JsonObject).arrayValue("content"))
        assertEquals(2, content.size)
        assertEquals("input_text", (content[0] as JsonObject).stringValue("type"))
        assertEquals("看截图", (content[0] as JsonObject).stringValue("text"))
        val image = content[1] as JsonObject
        assertEquals("input_image", image.stringValue("type"))
        assertEquals("https://example.com/a.png", image.stringValue("image_url"))
    }

    /** 原生输出条目整体回放，保证工具调用链与前一轮一致。 */
    @Test
    fun `原生输出条目整体回放`() {
        val body = OpenAiResponsesRequest.build(
            config = config(),
            messages = messages(
                """
                [{"role":"assistant","content":"",
                  "_responses_output_items":[
                    {"type":"function_call","id":"fc_1","call_id":"call_1","name":"device_info","arguments":"{}"}
                  ]}]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        val input = requireNotNull(body.arrayValue("input"))
        assertEquals(1, input.size)
        val item = input[0] as JsonObject
        assertEquals("function_call", item.stringValue("type"))
        assertEquals("fc_1", item.stringValue("id"))
    }

    /** 额外请求体不是合法 JSON 对象时显式失败。 */
    @Test
    fun `非法额外请求体显式失败`() {
        val failure = assertFailsWith<AgentModelFailure> {
            OpenAiResponsesRequest.build(
                config = config(extraBodyJson = "[1,2]"),
                messages = messages("""[{"role":"user","content":"你好"}]"""),
                tools = JsonArray(emptyList()),
            )
        }
        assertEquals("INVALID_EXTRA_BODY", failure.code)
        assertFalse(failure.retryable)
    }

    /** 合法额外请求体覆盖协议字段。 */
    @Test
    fun `额外请求体覆盖协议字段`() {
        val body = OpenAiResponsesRequest.build(
            config = config(extraBodyJson = """{"temperature":0.2}"""),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = JsonArray(emptyList()),
        )
        assertTrue(body.toString().contains("temperature"))
        assertEquals("你是模型", body.stringValue("instructions"))
    }

    /** 解析消息数组。 */
    private fun messages(raw: String): JsonArray = Json.parseToJsonElement(raw).jsonArray

    /** 构造只带必要字段的模型配置。 */
    private fun config(
        extraBodyJson: String = "",
        hostedWebSearchEnabled: Boolean = false,
    ): ModelConfig = ModelConfig(
        providerType = ProviderTypes.OPENAI_COMPATIBLE,
        baseUrl = "https://api.openai.com/v1",
        apiKey = "key",
        model = "gpt-5",
        systemPrompt = "你是模型",
        extraBodyJson = extraBodyJson,
        hostedWebSearchEnabled = hostedWebSearchEnabled,
    )
}
