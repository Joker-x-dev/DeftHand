package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.runtime.AiRole
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 端侧引擎消息投影测试。
 *
 * 锁定角色折算、系统提示合并、工具轮次降级与本轮截图的提取规则：这些规则决定端侧模型收到的上下文，
 * 折算错误会让模型丢失历史或重复携带图片。
 *
 * @author Joker.X
 */
class LocalProviderMessagesTest {

    /** 多条系统提示合并为一条系统指令。 */
    @Test
    fun `多条系统提示合并为单条系统指令`() {
        val messages = JsonArray(
            listOf(
                message(AgentMessageRoles.SYSTEM, "角色约束"),
                message(AgentMessageRoles.SYSTEM, "工具清单"),
                message(AgentMessageRoles.USER, "你好"),
            ),
        )
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(2, result.size)
        assertEquals(AiRole.System, result.first().role)
        assertEquals("角色约束\n\n工具清单", result.first().content)
        assertEquals(AiRole.User, result.last().role)
    }

    /** 用户与助手正文按角色原样投影。 */
    @Test
    fun `用户与助手正文按角色投影`() {
        val messages = JsonArray(
            listOf(
                message(AgentMessageRoles.USER, "打开设置"),
                message(AgentMessageRoles.ASSISTANT, "已打开"),
                message(AgentMessageRoles.USER, "下一步"),
            ),
        )
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(
            listOf(AiRole.User, AiRole.Assistant, AiRole.User),
            result.map { it.role },
        )
        assertEquals(listOf("打开设置", "已打开", "下一步"), result.map { it.content })
    }

    /** 工具结果降级为用户角色的文本轮次。 */
    @Test
    fun `工具结果降级为文本轮次`() {
        val messages = JsonArray(listOf(message(AgentMessageRoles.TOOL, "执行成功")))
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(1, result.size)
        assertEquals(AiRole.User, result.single().role)
        assertEquals("工具结果：执行成功", result.single().content)
    }

    /** 只有工具调用的助手消息按文本折叠进历史。 */
    @Test
    fun `只有工具调用的助手消息折叠为文本`() {
        val messages = JsonArray(listOf(assistantWithToolCalls(content = "", name = "tap", args = "{\"x\":1}")))
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(1, result.size)
        assertEquals(AiRole.Assistant, result.single().role)
        assertEquals(
            "{\"tool_calls\":[{\"name\":\"tap\",\"arguments\":{\"x\":1}}]}",
            result.single().content,
        )
    }


    /** 工具结果按调用标识还原工具名。 */
    @Test
    fun `工具结果按调用标识还原工具名`() {
        val assistant = buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", "")
            put(
                "tool_calls",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("id", "call_1")
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", "tap_element")
                                put("arguments", "{\"index\":1}")
                            }
                        },
                    )
                },
            )
        }
        val tool = buildJsonObject {
            put("role", AgentMessageRoles.TOOL)
            put("tool_call_id", "call_1")
            put("content", "ok")
        }
        val result = LocalProviderMessages.toAiMessages(JsonArray(listOf(assistant, tool)))
        assertEquals(2, result.size)
        assertEquals(AiRole.Assistant, result[0].role)
        assertTrue(result[0].content.contains("\"tool_calls\""))
        assertEquals(AiRole.User, result[1].role)
        assertTrue(result[1].content.startsWith("工具结果（tap_element）："))
    }

    /** 空白消息与未知角色不进入端侧历史。 */
    @Test
    fun `空白消息与未知角色被忽略`() {
        val messages = JsonArray(
            listOf(
                message(AgentMessageRoles.SYSTEM, "   "),
                message(AgentMessageRoles.ASSISTANT, ""),
                message("unknown", "忽略"),
                message(AgentMessageRoles.USER, "保留"),
            ),
        )
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(1, result.size)
        assertEquals(AiRole.User, result.single().role)
        assertEquals("保留", result.single().content)
    }

    /** 多模态正文只保留文本片段。 */
    @Test
    fun `多模态正文折算为文本`() {
        val messages = JsonArray(listOf(message(AgentMessageRoles.USER, multimodal("看图"))))
        val result = LocalProviderMessages.toAiMessages(messages)
        assertEquals(1, result.size)
        assertEquals(AiRole.User, result.single().role)
        assertEquals("看图", result.single().content)
    }

    /** 末尾用户消息的内联图片按 Base64 提取。 */
    @Test
    fun `末尾用户消息的内联图片被提取`() {
        val messages = JsonArray(listOf(message(AgentMessageRoles.USER, multimodal("看图"))))
        assertEquals("QUJD", LocalProviderMessages.lastUserImageBase64(messages))
    }

    /** 历史轮次的图片与本轮无图片时不回传截图。 */
    @Test
    fun `仅本轮用户消息提取图片`() {
        val historyImage = JsonArray(
            listOf(
                message(AgentMessageRoles.USER, multimodal("看图")),
                message(AgentMessageRoles.ASSISTANT, "已看到"),
                message(AgentMessageRoles.USER, "继续"),
            ),
        )
        assertNull(LocalProviderMessages.lastUserImageBase64(historyImage))
        val textOnly = JsonArray(listOf(message(AgentMessageRoles.USER, "继续")))
        assertNull(LocalProviderMessages.lastUserImageBase64(textOnly))
    }

    /** 远程图片地址不传递给端侧引擎。 */
    @Test
    fun `远程图片地址不提取`() {
        val remote = buildJsonArray {
            add(buildJsonObject { put("type", "text"); put("text", "看图") })
            add(
                buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") { put("url", "https://example.com/a.jpg") }
                },
            )
        }
        val messages = JsonArray(listOf(message(AgentMessageRoles.USER, remote)))
        assertNull(LocalProviderMessages.lastUserImageBase64(messages))
    }

    /** 构造一条请求消息。 */
    private fun message(role: String, content: String): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    /** 构造一条携带多模态正文的请求消息。 */
    private fun message(role: String, content: JsonElement): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
    }

    /** 构造带内联截图的用户正文。 */
    private fun multimodal(text: String): JsonArray = buildJsonArray {
        add(buildJsonObject { put("type", "text"); put("text", text) })
        add(
            buildJsonObject {
                put("type", "image_url")
                putJsonObject("image_url") { put("url", "data:image/jpeg;base64,QUJD") }
            },
        )
    }

    /** 构造只有工具调用的助手消息。 */
    private fun assistantWithToolCalls(content: String, name: String, args: String): JsonObject =
        buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", content)
            put(
                "tool_calls",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("id", "call_1")
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", name)
                                put("arguments", args)
                            }
                        },
                    )
                },
            )
        }
}
