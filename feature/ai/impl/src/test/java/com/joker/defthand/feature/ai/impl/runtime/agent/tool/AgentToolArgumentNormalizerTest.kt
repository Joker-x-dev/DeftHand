package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 工具参数归一化测试。
 *
 * 验证按 Schema 统一修复数组字符串、带引号数组元素、数字与布尔字符串以及特殊控制标记，
 * 并确认未声明的字段保持不变、非标识符文本不被改写。
 *
 * @author Joker.X
 */
class AgentToolArgumentNormalizerTest {

    /** 名称数组被编码为带特殊标记的字符串时还原为数组。 */
    @Test
    fun `数组字符串按Schema还原`() {
        val schema = AgentToolSchema.function(
            name = "load_tools",
            description = "加载工具",
            properties = mapOf(
                "names" to Json.parseToJsonElement("{\"type\":\"array\",\"items\":{\"type\":\"string\"}}").let { it as JsonObject },
            ),
            required = listOf("names"),
        )
        val raw = "{\"names\":\"[<|\\\"|>memory_get<|\\\"|>]\"}"
        val normalized = Json.parseToJsonElement(
            AgentToolArgumentNormalizer.normalize(raw, schema),
        ) as JsonObject
        val names = normalized["names"] as kotlinx.serialization.json.JsonArray
        assertEquals(1, names.size)
        assertEquals("memory_get", names.single().jsonPrimitive.content)
    }

    /** 数组元素带多余引号时去除包裹引号。 */
    @Test
    fun `数组元素去除包裹引号`() {
        val schema = AgentToolSchema.function(
            name = "tool",
            description = "工具",
            properties = mapOf(
                "names" to Json.parseToJsonElement("{\"type\":\"array\",\"items\":{\"type\":\"string\"}}").let { it as JsonObject },
            ),
        )
        val raw = "{\"names\":[\"\\\"memory_get\\\"\"]}"
        val normalized = Json.parseToJsonElement(
            AgentToolArgumentNormalizer.normalize(raw, schema),
        ) as JsonObject
        val names = normalized["names"] as kotlinx.serialization.json.JsonArray
        assertEquals("memory_get", names.single().jsonPrimitive.content)
    }

    /** 整数与布尔字符串按 Schema 还原类型。 */
    @Test
    fun `数字与布尔字符串还原类型`() {
        val schema = AgentToolSchema.function(
            name = "tool",
            description = "工具",
            properties = mapOf(
                "index" to AgentToolSchema.integer("序号"),
                "on" to AgentToolSchema.boolean("开关"),
            ),
        )
        val raw = "{\"index\":\"12\",\"on\":\"true\"}"
        val normalized = Json.parseToJsonElement(
            AgentToolArgumentNormalizer.normalize(raw, schema),
        ) as JsonObject
        assertEquals(12, normalized["index"]!!.jsonPrimitive.intOrNull)
        assertEquals(true, normalized["on"]!!.jsonPrimitive.booleanOrNull)
    }

    /** 未声明字段保持原样，普通文本不被改写。 */
    @Test
    fun `未知字段与普通文本保持不变`() {
        val schema = AgentToolSchema.function(
            name = "tool",
            description = "工具",
            properties = mapOf("text" to AgentToolSchema.text("文本")),
        )
        val raw = "{\"text\":\" 你好 \",\"extra\":1}"
        assertEquals(raw, AgentToolArgumentNormalizer.normalize(raw, schema))
    }

}
