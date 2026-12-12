package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具结果文本化测试。
 *
 * 覆盖文本拼接、图片占位、内嵌资源、失败标记与超长截断：远端返回内容直接进入模型上下文，
 * 文本化规则决定了模型看到的信息量与上下文占用。
 *
 * @author Joker.X
 */
class McpToolResultFormatterTest {

    /** 多个文本项按行拼接。 */
    @Test
    fun `文本项按行拼接`() {
        val result = buildJsonObject {
            put(
                "content",
                buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", "第一行") })
                    add(buildJsonObject { put("type", "text"); put("text", "第二行") })
                },
            )
        }

        val formatted = McpToolResultFormatter.format(result)

        assertEquals("第一行\n第二行", formatted.text)
        assertFalse(formatted.isError)
    }

    /** 图片项以体积说明代替 base64 正文。 */
    @Test
    fun `图片项以占位说明代替正文`() {
        val result = buildJsonObject {
            put(
                "content",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "image")
                            put("mimeType", "image/png")
                            put("data", "AAAA")
                        },
                    )
                },
            )
        }

        val text = McpToolResultFormatter.format(result).text

        assertTrue(text.contains("图片"))
        assertTrue(text.contains("image/png"))
        assertTrue(text.contains("4 字节"))
    }

    /** 内嵌资源优先取正文，其次取地址。 */
    @Test
    fun `内嵌资源取正文或地址`() {
        val withText = buildJsonObject {
            put(
                "content",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "resource")
                            put(
                                "resource",
                                buildJsonObject {
                                    put("uri", "file://a.txt")
                                    put("text", "资源正文")
                                },
                            )
                        },
                    )
                },
            )
        }
        assertEquals("资源正文", McpToolResultFormatter.format(withText).text)

        val withUri = buildJsonObject {
            put(
                "content",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "resource")
                            put("resource", buildJsonObject { put("uri", "file://a.txt") })
                        },
                    )
                },
            )
        }
        assertEquals("[资源：file://a.txt]", McpToolResultFormatter.format(withUri).text)
    }

    /** 失败标记与结果文本同时返回。 */
    @Test
    fun `失败标记透传`() {
        val result = buildJsonObject {
            put("isError", true)
            put(
                "content",
                buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", "参数错误") })
                },
            )
        }

        val formatted = McpToolResultFormatter.format(result)

        assertTrue(formatted.isError)
        assertEquals("参数错误", formatted.text)
    }

    /** 超长结果按上限截断并追加说明。 */
    @Test
    fun `超长结果被截断`() {
        val longText = "a".repeat(McpToolResultFormatter.MAX_TEXT_CHARS + 10)
        val result = buildJsonObject {
            put(
                "content",
                buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", longText) })
                },
            )
        }

        val text = McpToolResultFormatter.format(result).text

        assertTrue(text.length > McpToolResultFormatter.MAX_TEXT_CHARS)
        assertTrue(text.endsWith("（结果已截断）"))
    }

    /** 没有内容项时回落结构化内容。 */
    @Test
    fun `无内容项时使用结构化内容`() {
        val result = buildJsonObject {
            put("structuredContent", buildJsonObject { put("temperature", 26) })
        }

        assertEquals("{\"temperature\":26}", McpToolResultFormatter.format(result).text)
    }
}
