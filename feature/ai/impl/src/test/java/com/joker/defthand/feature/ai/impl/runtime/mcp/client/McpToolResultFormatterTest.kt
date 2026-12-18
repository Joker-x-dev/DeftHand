package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP 工具结果适配测试。
 *
 * 覆盖文本拼接、图片真实附件回传、资源与资源链接渲染、structuredContent 保留与裁剪、非法/超限项省略计数、
 * 服务端失败码以及现代协议结果类型拒绝。
 *
 * @author Joker.X
 */
class McpToolResultFormatterTest {

    /** 解析结果载荷。 */
    private fun payload(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    /** 多个文本项按字节预算逐项进入 content，保留顺序。 */
    @Test
    fun `文本项保持顺序并进入内容数组`() {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", "第一行") })
                add(buildJsonObject { put("type", "text"); put("text", "第二行") })
            })
        }
        val formatted = McpToolResultFormatter.format(result)
        val parsed = payload(formatted.text)

        assertFalse(formatted.isError)
        assertEquals(true, parsed["ok"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("第一行", "第二行"), (parsed["content"] as JsonArray).map { it.jsonPrimitive.content })
        assertFalse(parsed.containsKey("truncated"))
    }

    /** 合法图片以 data URL 真实回传为图片附件，不计入文本内容。 */
    @Test
    fun `图片以模型图片附件真实回传`() {
        val raw = "fake-png-bytes".toByteArray()
        val encoded = Base64.getEncoder().encodeToString(raw)
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", "看图") })
                add(buildJsonObject { put("type", "image"); put("mimeType", "image/png"); put("data", encoded) })
            })
        }
        val formatted = McpToolResultFormatter.format(result)

        assertFalse(formatted.isError)
        assertEquals(1, formatted.images.size)
        val image = formatted.images.single()
        assertEquals("mcp", image.source)
        assertEquals("image/png", image.mimeType)
        assertEquals(raw.size, image.bytes)
        assertEquals("data:image/png;base64,$encoded", image.reference)
        assertEquals(listOf("看图"), (payload(formatted.text)["content"] as JsonArray).map { it.jsonPrimitive.content })
    }

    /** 非图片 MIME、空数据、非法 Base64 与超预算图片计入省略项。 */
    @Test
    fun `非法与超限图片计入省略项`() {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject { put("type", "image"); put("mimeType", "application/pdf"); put("data", Base64.getEncoder().encodeToString(byteArrayOf(1))) })
                add(buildJsonObject { put("type", "image"); put("mimeType", "image/png"); put("data", "") })
                add(buildJsonObject { put("type", "image"); put("mimeType", "image/png"); put("data", "%%%") })
                add(buildJsonObject { put("type", "audio"); put("mimeType", "audio/mpeg"); put("data", "AAAA") })
            })
        }
        val formatted = McpToolResultFormatter.format(result)

        assertTrue(formatted.images.isEmpty())
        assertEquals(4, payload(formatted.text)["omitted_items"]!!.jsonPrimitive.int)
    }

    /** 内嵌资源文本进入内容数组，无文本的 blob 资源计入省略；资源链接按标签与地址渲染。 */
    @Test
    fun `资源文本与资源链接渲染`() {
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject {
                    put("type", "resource")
                    put("resource", buildJsonObject { put("uri", "file://a.txt"); put("text", "资源正文") })
                })
                add(buildJsonObject {
                    put("type", "resource")
                    put("resource", buildJsonObject { put("uri", "file://b.bin"); put("blob", "AAAA") })
                })
                add(buildJsonObject {
                    put("type", "resource_link")
                    put("name", "规范")
                    put("uri", "https://example.com/spec")
                })
                add(buildJsonObject {
                    put("type", "resource_link")
                    put("uri", "")
                })
            })
        }
        val formatted = McpToolResultFormatter.format(result)
        val parsed = payload(formatted.text)

        assertEquals(
            listOf("资源正文", "规范: https://example.com/spec"),
            (parsed["content"] as JsonArray).map { it.jsonPrimitive.content },
        )
        assertEquals(2, parsed["omitted_items"]!!.jsonPrimitive.int)
    }

    /** structuredContent 在预算内保留，超限时裁剪并标记 truncated。 */
    @Test
    fun `结构化内容预算与裁剪`() {
        val small = buildJsonObject {
            put("structuredContent", buildJsonObject { put("temperature", 26) })
            put("content", buildJsonArray { })
        }
        val kept = payload(McpToolResultFormatter.format(small).text)
        assertEquals(26, kept["structured_content"]!!.jsonObject["temperature"]!!.jsonPrimitive.int)
        assertFalse(kept.containsKey("truncated"))

        val huge = buildJsonObject {
            put("structuredContent", buildJsonObject { put("data", "x".repeat(McpToolResultFormatter.MAX_STRUCTURED_BYTES + 1)) })
            put("content", buildJsonArray { })
        }
        val truncated = payload(McpToolResultFormatter.format(huge).text)
        assertFalse(truncated.containsKey("structured_content"))
        assertEquals(true, truncated["truncated"]!!.jsonPrimitive.boolean)
    }

    /** 文本总字节超限时裁剪到 UTF-8 边界并标记 truncated。 */
    @Test
    fun `文本超限按字节裁剪`() {
        val longText = "中".repeat(McpToolResultFormatter.MAX_TEXT_BYTES)
        val result = buildJsonObject {
            put("content", buildJsonArray {
                add(buildJsonObject { put("type", "text"); put("text", longText) })
            })
        }
        val formatted = McpToolResultFormatter.format(result)
        val parsed = payload(formatted.text)
        val content = (parsed["content"] as JsonArray).single().jsonPrimitive.content

        assertTrue(content.toByteArray(Charsets.UTF_8).size <= McpToolResultFormatter.MAX_TEXT_BYTES)
        assertEquals(true, parsed["truncated"]!!.jsonPrimitive.boolean)
        assertEquals(McpToolResultFormatter.MAX_TEXT_BYTES - 1, content.toByteArray(Charsets.UTF_8).size)
        assertEquals(content.length * 3, content.toByteArray(Charsets.UTF_8).size)
    }

    /** 服务端 isError 结果保留 ok=false 与 MCP_TOOL_ERROR 错误码，不丢失文本。 */
    @Test
    fun `服务端失败结果保留错误码与文本`() {
        val formatted = McpToolResultFormatter.format(toolErrorResult("城市不存在"))

        assertTrue(formatted.isError)
        val parsed = payload(formatted.text)
        assertEquals(false, parsed["ok"]!!.jsonPrimitive.boolean)
        assertEquals("MCP_TOOL_ERROR", parsed["code"]!!.jsonPrimitive.content)
        assertEquals(listOf("城市不存在"), (parsed["content"] as JsonArray).map { it.jsonPrimitive.content })
    }

    /** 现代协议拒绝 input_required 与缺失 resultType；旧协议兼容缺省 resultType。 */
    @Test
    fun `结果类型检查遵循协议模式`() {
        val inputRequired = buildJsonObject {
            put("resultType", "input_required")
            put("content", buildJsonArray { })
        }
        val formattedInput = McpToolResultFormatter.format(inputRequired, modernProtocol = true)
        assertTrue(formattedInput.isError)
        assertEquals("MCP_INPUT_REQUIRED_UNSUPPORTED", payload(formattedInput.text)["code"]!!.jsonPrimitive.content)

        val noType = buildJsonObject {
            put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "ok") }) })
        }
        val modern = McpToolResultFormatter.format(noType, modernProtocol = true)
        assertTrue(modern.isError)
        assertEquals("MCP_RESULT_TYPE_UNSUPPORTED", payload(modern.text)["code"]!!.jsonPrimitive.content)

        val legacy = McpToolResultFormatter.format(noType, modernProtocol = false)
        assertFalse(legacy.isError)
        assertEquals(listOf("ok"), (payload(legacy.text)["content"] as JsonArray).map { it.jsonPrimitive.content })
    }
}
