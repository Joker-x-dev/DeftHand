package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import com.joker.defthand.feature.ai.impl.state.project

/**
 * Gemini 工具声明适配测试。
 *
 * Gemini 的工具声明没有 function 外层包装，组合分支的必填属性必须在分支内本地声明；
 * 适配错误会让整请求被服务端拒绝。
 *
 * @author Joker.X
 */
class GeminiToolSchemaTest {

    /** 工具声明解包 function 并追加托管搜索工具。 */
    @Test
    fun `解包函数声明并追加托管搜索`() {
        val tools = Json.parseToJsonElement(
            """
            [{"type":"function","function":{"name":"device_info","description":"查询设备",
              "parameters":{"type":"object","properties":{},"required":[]}}}]
            """,
        ).jsonArray
        val converted = GeminiToolSchema.convertTools(tools, hostedWebSearchEnabled = true)
        assertEquals(2, converted.size)
        val tool = converted[0] as JsonObject
        assertEquals("function", tool.stringValue("type"))
        assertEquals("device_info", tool.stringValue("name"))
        assertEquals("查询设备", tool.stringValue("description"))
        assertNull(tool.objectValue("function"))
        assertEquals("google_search", (converted[1] as JsonObject).stringValue("type"))
    }

    /** 未启用托管联网时不追加搜索工具。 */
    @Test
    fun `未启用托管联网不追加搜索工具`() {
        val converted = GeminiToolSchema.convertTools(
            JsonArray(emptyList()),
            hostedWebSearchEnabled = false,
        )
        assertTrue(converted.isEmpty())
    }

    /** 组合分支继承外层声明的必填属性。 */
    @Test
    fun `组合分支继承外层必填属性`() {
        val schema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                put(
                    "a",
                    buildJsonObject {
                        put("type", "string")
                        put("description", "参数a")
                    },
                )
            }
            putJsonArray("required") { add(JsonPrimitive("a")) }
            putJsonArray("oneOf") {
                add(
                    buildJsonObject {
                        put("type", "object")
                        putJsonArray("required") { add(JsonPrimitive("a")) }
                    },
                )
            }
        }
        val projected = GeminiToolSchema.project(schema)
        val branch = requireNotNull(projected.arrayValue("oneOf"))[0] as JsonObject
        val properties = requireNotNull(branch.objectValue("properties"))
        assertEquals("string", properties.objectValue("a")?.stringValue("type"))
        assertEquals("参数a", properties.objectValue("a")?.stringValue("description"))
    }

    /** 带引用的属性定义不复制到组合分支。 */
    @Test
    fun `带引用的属性不复制到分支`() {
        val referenceKey = "\$ref"
        val schema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                put("b", buildJsonObject { put(referenceKey, "#/defs/b") })
            }
            putJsonArray("required") { add(JsonPrimitive("b")) }
            putJsonArray("oneOf") {
                add(
                    buildJsonObject {
                        put("type", "object")
                        putJsonArray("required") { add(JsonPrimitive("b")) }
                    },
                )
            }
        }
        val projected = GeminiToolSchema.project(schema)
        val branch = requireNotNull(projected.arrayValue("oneOf"))[0] as JsonObject
        assertNull(branch.objectValue("properties"))
    }

    /** 封闭对象不再继承祖先属性。 */
    @Test
    fun `封闭对象不再继承祖先属性`() {
        val schema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                put("c", buildJsonObject { put("type", "integer") })
            }
            putJsonArray("required") { add(JsonPrimitive("c")) }
            putJsonArray("oneOf") {
                add(
                    buildJsonObject {
                        put("type", "object")
                        put("additionalProperties", false)
                        putJsonArray("oneOf") {
                            add(
                                buildJsonObject {
                                    put("type", "object")
                                    putJsonArray("required") { add(JsonPrimitive("c")) }
                                },
                            )
                        }
                    },
                )
            }
        }
        val projected = GeminiToolSchema.project(schema)
        val middle = requireNotNull(projected.arrayValue("oneOf"))[0] as JsonObject
        val leaf = requireNotNull(middle.arrayValue("oneOf"))[0] as JsonObject
        assertNull(leaf.objectValue("properties"))
    }

    /** 封闭对象仍把自身属性传给组合分支。 */
    @Test
    fun `封闭对象自身属性传给分支`() {
        val schema = buildJsonObject {
            put("type", "object")
            put("additionalProperties", false)
            putJsonObject("properties") {
                put("d", buildJsonObject { put("type", "boolean") })
            }
            putJsonArray("required") { add(JsonPrimitive("d")) }
            putJsonArray("allOf") {
                add(
                    buildJsonObject {
                        put("type", "object")
                        putJsonArray("required") { add(JsonPrimitive("d")) }
                    },
                )
            }
        }
        val projected = GeminiToolSchema.project(schema)
        val branch = requireNotNull(projected.arrayValue("allOf"))[0] as JsonObject
        assertEquals(
            "boolean",
            branch.objectValue("properties")?.objectValue("d")?.stringValue("type"),
        )
    }

    /** 无组合关键字时参数 Schema 保持原结构。 */
    @Test
    fun `无组合关键字保持原结构`() {
        val schema = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                put("e", buildJsonObject { put("type", "boolean") })
            }
            putJsonArray("required") { add(JsonPrimitive("e")) }
            put("additionalProperties", false)
        }
        val projected = GeminiToolSchema.project(schema)
        assertEquals("object", projected.stringValue("type"))
        assertEquals(
            "boolean",
            projected.objectValue("properties")?.objectValue("e")?.stringValue("type"),
        )
        assertEquals(false, projected.booleanValue("additionalProperties"))
    }
}
