package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBody
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Anthropic Messages 请求体构造测试。
 *
 * Messages 端点要求系统指令单独成字段、工具结果与用户补充落在同一条 user 消息内、
 * 工具声明使用 input_schema；投影错误会让工具回合被接口拒绝。
 *
 * @author Joker.X
 */
class AnthropicMessagesRequestTest {

    /** 系统指令单独成字段并带缓存断点。 */
    @Test
    fun `系统指令单独成字段并带缓存断点`() {
        val body = AnthropicMessagesRequest.build(
            config = config(),
            messages = messages(
                """
                [{"role":"system","content":"你是助手"},{"role":"user","content":"你好"}]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        assertEquals("model-a", body.stringValue("model"))
        assertEquals(4_096, body.intValue("max_tokens"))
        assertEquals(true, body.booleanValue("stream"))
        val system = requireNotNull(body.arrayValue("system"))
        assertEquals(1, system.size)
        val block = system[0] as JsonObject
        assertEquals("text", block.stringValue("type"))
        assertEquals("你是助手", block.stringValue("text"))
        assertEquals("ephemeral", block.objectValue("cache_control")?.stringValue("type"))
        val projected = requireNotNull(body.arrayValue("messages"))
        assertEquals(1, projected.size)
        assertEquals(AgentMessageRoles.USER, (projected[0] as JsonObject).stringValue("role"))
    }

    /** 工具结果与后续用户补充合并为同一条 user 消息。 */
    @Test
    fun `工具结果与用户补充合并为同一消息`() {
        val body = AnthropicMessagesRequest.build(
            config = config(),
            messages = messages(
                """
                [
                  {"role":"user","content":"查看设备"},
                  {"role":"assistant","content":"","tool_calls":[
                    {"id":"call_1","type":"function","function":{"name":"device_info","arguments":"{}"}}
                  ]},
                  {"role":"tool","tool_call_id":"call_1","content":"可用"},
                  {"role":"user","content":"继续"}
                ]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        val projected = requireNotNull(body.arrayValue("messages"))
        assertEquals(3, projected.size)
        val assistant = projected[1] as JsonObject
        assertEquals(AgentMessageRoles.ASSISTANT, assistant.stringValue("role"))
        val toolUse = requireNotNull(assistant.arrayValue("content"))[0] as JsonObject
        assertEquals("tool_use", toolUse.stringValue("type"))
        assertEquals("call_1", toolUse.stringValue("id"))
        assertEquals("device_info", toolUse.stringValue("name"))
        val merged = projected[2] as JsonObject
        assertEquals(AgentMessageRoles.USER, merged.stringValue("role"))
        val mergedBlocks = requireNotNull(merged.arrayValue("content"))
        assertEquals(2, mergedBlocks.size)
        assertEquals("tool_result", (mergedBlocks[0] as JsonObject).stringValue("type"))
        assertEquals("call_1", (mergedBlocks[0] as JsonObject).stringValue("tool_use_id"))
        assertEquals("继续", (mergedBlocks[1] as JsonObject).stringValue("text"))
    }

    /** 工具声明使用 input_schema 并移除顶层组合关键字。 */
    @Test
    fun `工具声明移除顶层组合关键字`() {
        val body = AnthropicMessagesRequest.build(
            config = config(),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = messages(
                """
                [{"type":"function","function":{"name":"device_info","description":"查询设备",
                  "parameters":{"type":"object","properties":{},"required":[],
                    "oneOf":[{"type":"object","required":[]}]}}}]
                """,
            ),
        )
        val tools = requireNotNull(body.arrayValue("tools"))
        assertEquals(1, tools.size)
        val tool = tools[0] as JsonObject
        assertEquals("device_info", tool.stringValue("name"))
        assertNull(tool.objectValue("parameters"))
        val schema = requireNotNull(tool.objectValue("input_schema"))
        assertEquals("object", schema.stringValue("type"))
        assertNull(schema.arrayValue("oneOf"))
        assertEquals("ephemeral", tool.objectValue("cache_control")?.stringValue("type"))
    }

    /** 思考档位映射为自适应思考字段。 */
    @Test
    fun `思考档位映射为自适应思考字段`() {
        val body = AnthropicMessagesRequest.build(
            config = config(
                reasoningEffort = ReasoningEffort.LOW,
                reasoningCapabilities = ModelReasoningCapabilities(
                    supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                    canDisable = true,
                ),
            ),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = JsonArray(emptyList()),
        )
        val thinking = requireNotNull(body.objectValue("thinking"))
        assertEquals("adaptive", thinking.stringValue("type"))
        assertEquals("summarized", thinking.stringValue("display"))
        assertEquals("low", body.objectValue("output_config")?.stringValue("effort"))
    }

    /** 关闭思考时写入禁用标记。 */
    @Test
    fun `关闭思考写入禁用标记`() {
        val body = AnthropicMessagesRequest.build(
            config = config(
                reasoningEffort = ReasoningEffort.OFF,
                reasoningCapabilities = ModelReasoningCapabilities(canDisable = true),
            ),
            messages = messages("""[{"role":"user","content":"你好"}]"""),
            tools = JsonArray(emptyList()),
        )
        assertEquals("disabled", body.objectValue("thinking")?.stringValue("type"))
        assertNull(body.objectValue("output_config"))
    }

    /** 当前轮的助手消息原样回放签名块。 */
    @Test
    fun `当前轮助手消息回放签名块`() {
        val body = AnthropicMessagesRequest.build(
            config = config(),
            messages = messages(
                """
                [
                  {"role":"user","content":"查"},
                  {"role":"assistant","content":"","_anthropic_content_blocks":[
                    {"type":"thinking","thinking":"推理","signature":"sig"},
                    {"type":"tool_use","id":"call_1","name":"device_info","input":{}}
                  ]},
                  {"role":"tool","tool_call_id":"call_1","content":"可用"}
                ]
                """,
            ),
            tools = JsonArray(emptyList()),
        )
        val projected = requireNotNull(body.arrayValue("messages"))
        val assistant = projected[1] as JsonObject
        val blocks = requireNotNull(assistant.arrayValue("content"))
        assertEquals(2, blocks.size)
        val thinking = blocks[0] as JsonObject
        assertEquals("thinking", thinking.stringValue("type"))
        assertEquals("sig", thinking.stringValue("signature"))
        assertEquals("tool_use", (blocks[1] as JsonObject).stringValue("type"))
    }

    /** 压缩请求不允许自定义请求体覆盖工具声明。 */
    @Test
    fun `压缩请求保护协议字段`() {
        val body = AnthropicMessagesRequest.build(
            config = config(
                extraBodyJson = "",
                customBody = listOf(
                    ProviderCustomBody(key = "tools", value = buildJsonArray { }),
                    ProviderCustomBody(key = "temperature", value = JsonPrimitive(0.2)),
                ),
            ),
            messages = messages("""[{"role":"user","content":"总结"}]"""),
            tools = messages(
                """
                [{"type":"function","function":{"name":"device_info","description":"查询设备",
                  "parameters":{"type":"object"}}}]
                """,
            ),
            purpose = ProviderRequestPurpose.COMPACTION,
        )
        assertTrue(body.toString().contains("temperature"))
        assertEquals(1, requireNotNull(body.arrayValue("tools")).size)
    }

    /** 解析消息数组。 */
    private fun messages(raw: String): JsonArray = Json.parseToJsonElement(raw).jsonArray

    /** 构造只带必要字段的模型配置。 */
    private fun config(
        extraBodyJson: String = "",
        reasoningEffort: ReasoningEffort? = null,
        reasoningCapabilities: ModelReasoningCapabilities? = null,
        customBody: List<ProviderCustomBody> = emptyList(),
    ): ModelConfig = ModelConfig(
        providerType = ProviderTypes.ANTHROPIC,
        baseUrl = "https://api.anthropic.com",
        apiKey = "key",
        model = "model-a",
        systemPrompt = "你是模型",
        extraBodyJson = extraBodyJson,
        reasoningEffort = reasoningEffort,
        reasoningCapabilities = reasoningCapabilities,
        customBody = customBody,
    )
}
