package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 工具 Schema 断言辅助。
 *
 * 从 OpenAI function 形态的工具描述中取出名称、参数与必填项，供各类目录测试逐项核对，
 * 避免每个测试重复解析嵌套结构。
 *
 * @author Joker.X
 */
internal object AgentToolSchemaTestSupport {

    /**
     * 按工具名索引工具 Schema。
     *
     * @param schemas 工具 Schema 数组
     * @return 工具名到 Schema 的映射
     * @author Joker.X
     */
    fun byName(schemas: JsonArray): Map<String, JsonObject> =
        schemas.associate { element ->
            val schema = element.jsonObject
            nameOf(schema) to schema
        }

    /**
     * 读取工具名。
     *
     * @param schema 工具 Schema
     * @return function.name
     * @author Joker.X
     */
    fun nameOf(schema: JsonObject): String =
        functionOf(schema).getValue("name").jsonPrimitive.content

    /**
     * 读取工具说明。
     *
     * @param schema 工具 Schema
     * @return function.description
     * @author Joker.X
     */
    fun descriptionOf(schema: JsonObject): String =
        functionOf(schema).getValue("description").jsonPrimitive.content

    /**
     * 读取必填参数名集合。
     *
     * @param schema 工具 Schema
     * @return 必填参数名集合
     * @author Joker.X
     */
    fun requiredOf(schema: JsonObject): Set<String> =
        parametersOf(schema).getValue("required").jsonArray
            .mapTo(linkedSetOf()) { element -> element.jsonPrimitive.content }

    /**
     * 读取参数名到参数 Schema 的映射。
     *
     * @param schema 工具 Schema
     * @return 参数声明
     * @author Joker.X
     */
    fun propertiesOf(schema: JsonObject): Map<String, JsonObject> =
        parametersOf(schema).getValue("properties").jsonObject
            .mapValues { (_, value) -> value.jsonObject }

    /**
     * 读取 function 节点。
     *
     * @param schema 工具 Schema
     * @return function 节点
     * @author Joker.X
     */
    fun functionOf(schema: JsonObject): JsonObject = schema.getValue("function").jsonObject

    /**
     * 读取 parameters 节点。
     *
     * @param schema 工具 Schema
     * @return parameters 节点
     * @author Joker.X
     */
    fun parametersOf(schema: JsonObject): JsonObject =
        functionOf(schema).getValue("parameters").jsonObject

    /**
     * 读取枚举参数声明。
     *
     * @param schema 工具 Schema
     * @param property 参数名
     * @return 枚举取值列表
     * @author Joker.X
     */
    fun enumOf(schema: JsonObject, property: String): List<String> =
        propertyOf(schema, property).getValue("enum").jsonArray
            .map { element -> element.jsonPrimitive.content }

    /**
     * 读取单个参数声明。
     *
     * @param schema 工具 Schema
     * @param property 参数名
     * @return 参数 Schema
     * @author Joker.X
     */
    fun propertyOf(schema: JsonObject, property: String): JsonObject =
        propertiesOf(schema).getValue(property)

    /**
     * 读取参数的默认值文本。
     *
     * @param schema 工具 Schema
     * @param property 参数名
     * @return 默认值文本，未声明默认值时为 null
     * @author Joker.X
     */
    fun defaultValueOf(schema: JsonObject, property: String): String? =
        propertyOf(schema, property)["default"]?.jsonPrimitive?.contentOrNull
}
