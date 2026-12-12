package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 工具 Schema 构造器测试。
 *
 * 固定 OpenAI function 形态的外层结构与参数对象的关键字段，避免各工具目录生成不一致的 Schema。
 *
 * @author Joker.X
 */
class AgentToolSchemaTest {

    /**
     * function 输出 OpenAI function 形态的外层结构。
     */
    @Test
    fun functionWrapsOpenAiFunctionShape() {
        val schema = AgentToolSchema.function(
            name = "tap",
            description = "点击屏幕坐标",
            parameters = AgentToolSchema.parameters(
                properties = mapOf("x" to AgentToolSchema.integer("横向坐标")),
                required = listOf("x"),
            ),
        )

        assertEquals("function", schema["type"]?.jsonPrimitive?.content)
        val function = schema.getValue("function").jsonObject
        assertEquals("tap", function["name"]?.jsonPrimitive?.content)
        assertEquals("点击屏幕坐标", function["description"]?.jsonPrimitive?.content)
        val parameters = function.getValue("parameters").jsonObject
        assertEquals("object", parameters["type"]?.jsonPrimitive?.content)
        assertEquals("false", parameters["additionalProperties"]?.jsonPrimitive?.content)
        assertEquals("x", parameters["required"]?.jsonArray?.first()?.jsonPrimitive?.content)
    }

    /**
     * 按属性表构造时必填参数进入 required 数组。
     */
    @Test
    fun functionWithPropertiesBuildsRequiredList() {
        val schema = AgentToolSchema.function(
            name = "scroll",
            description = "滚动屏幕",
            properties = mapOf(
                "direction" to AgentToolSchema.enumString("滚动方向", "up", "down"),
            ),
            required = listOf("direction"),
        )

        val function = schema.getValue("function").jsonObject
        val direction = function.getValue("parameters")
            .jsonObject
            .getValue("properties")
            .jsonObject
            .getValue("direction")
            .jsonObject

        assertEquals("string", direction["type"]?.jsonPrimitive?.content)
        assertEquals(
            listOf("up", "down"),
            direction.getValue("enum").jsonArray.map { it.jsonPrimitive.content },
        )
    }

    /**
     * 无参数工具生成空属性表。
     */
    @Test
    fun emptyFunctionHasEmptyProperties() {
        val schema = AgentToolSchema.emptyFunction("get_time", "读取当前时间")
        val parameters = schema.getValue("function")
            .jsonObject
            .getValue("parameters")
            .jsonObject

        assertTrue(parameters.getValue("properties").jsonObject.isEmpty())
        assertTrue(parameters.getValue("required").jsonArray.isEmpty())
    }
}
