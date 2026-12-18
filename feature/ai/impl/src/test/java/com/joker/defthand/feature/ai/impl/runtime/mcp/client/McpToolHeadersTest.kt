package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP x-mcp-header 参数映射测试。
 *
 * 覆盖顶层与嵌套属性、字符串/整数/布尔类型校验、安全整数范围、非法请求头名过滤与非 ASCII 取值的
 * Base64 包装编码。
 *
 * @author Joker.X
 */
class McpToolHeadersTest {

    /** 从 Schema 构建绑定时只接受合法请求头名与受支持类型的属性。 */
    @Test
    fun `现代协议参数映射到请求头并校验类型`() {
        val schema = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("city", property("string", "City"))
                put("metric", property("boolean", "Metric"))
                put("days", property("integer", "Days"))
                put("ignoredStringAsInt", property("integer", "WrongType"))
                put("badHeader", property("string", "bad header"))
                put("missingExtension", buildJsonObject { put("type", "string") })
                put("nested", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        put("trace", property("string", "Nested-Trace"))
                        put("deep", buildJsonObject {
                            put("type", "object")
                            put("properties", buildJsonObject {
                                put("limit", property("integer", "Deep-Limit"))
                            })
                        })
                    })
                })
            })
        }
        val headers = McpToolHeaders.fromSchema(schema).extract(buildJsonObject {
            put("city", "杭州 西湖")
            put("metric", true)
            put("days", 7)
            put("ignoredStringAsInt", "not-a-number")
            put("badHeader", "ignored")
            put("missingExtension", "ignored")
            put("nested", buildJsonObject {
                put("trace", "abc")
                put("deep", buildJsonObject { put("limit", 9_007_199_254_740_992L) })
            })
        })

        assertEquals(
            mapOf(
                "Mcp-Param-City" to encodeMcpHeaderValue("杭州 西湖"),
                "Mcp-Param-Metric" to "true",
                "Mcp-Param-Days" to "7",
                "Mcp-Param-Nested-Trace" to "abc",
            ),
            headers,
        )
        // 超出 IEEE-754 安全整数范围的取值不映射。
        assertFalse(headers.containsKey("Mcp-Param-Deep-Limit"))
    }

    /** 缺失、null、类型不符与布尔误用的整数取值都不产生请求头。 */
    @Test
    fun `非法类型与缺失路径不映射`() {
        val schema = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("s", property("string", "S"))
                put("i", property("integer", "I"))
                put("b", property("boolean", "B"))
                put("child", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject { put("v", property("string", "Child")) })
                })
            })
        }
        val toolHeaders = McpToolHeaders.fromSchema(schema)
        val headers = toolHeaders.extract(buildJsonObject {
            put("s", 123)
            put("i", 3.5)
            put("i2", "x")
            put("b", "yes")
            put("child", "not-object")
        })

        assertTrue(headers.isEmpty())
        assertEquals("3", McpToolHeaders.fromSchema(schema).extract(buildJsonObject { put("i", 3.0) })["Mcp-Param-I"])
    }

    /** 普通可打印 ASCII 原样返回，其他取值按规范包装 Base64。 */
    @Test
    fun `请求头取值编码覆盖ASCII空白Unicode与已有包装`() {
        assertEquals("hello	world", encodeMcpHeaderValue("hello\tworld"))
        assertEquals("plain-ascii", encodeMcpHeaderValue("plain-ascii"))
        assertEquals("=?base64?" + Base64.getEncoder().encodeToString(" leading".toByteArray()) + "?=", encodeMcpHeaderValue(" leading"))
        assertEquals("=?base64?" + Base64.getEncoder().encodeToString("trailing ".toByteArray()) + "?=", encodeMcpHeaderValue("trailing "))
        assertEquals("=?base64?" + Base64.getEncoder().encodeToString("\ttab".toByteArray()) + "?=", encodeMcpHeaderValue("\ttab"))
        val unicode = encodeMcpHeaderValue("城市")
        assertTrue(unicode.startsWith("=?base64?") && unicode.endsWith("?="))
        assertEquals("城市", String(Base64.getDecoder().decode(unicode.removePrefix("=?base64?").removeSuffix("?=")), Charsets.UTF_8))
        val wrapped = "=?base64?YWJj?="
        assertEquals("=?base64?" + Base64.getEncoder().encodeToString(wrapped.toByteArray()) + "?=", encodeMcpHeaderValue(wrapped))
        assertEquals(
            "=?base64?" + Base64.getEncoder().encodeToString("line1\nline2".toByteArray()) + "?=",
            encodeMcpHeaderValue("line1\nline2"),
        )
    }

    /** 构造带 x-mcp-header 扩展的属性 Schema。 */
    private fun property(type: String, header: String): JsonObject = buildJsonObject {
        put("type", type)
        put("x-mcp-header", header)
    }
}
