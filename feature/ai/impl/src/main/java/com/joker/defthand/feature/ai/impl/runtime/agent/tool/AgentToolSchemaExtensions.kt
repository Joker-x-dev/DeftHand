package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具 Schema 关键字补充。
 *
 * [AgentToolSchema] 覆盖参数类型、取值范围与枚举，未暴露默认值、最小长度、数组条目约束与 oneOf 互斥条件。
 * 本对象只在 [AgentToolSchema] 辅助方法的结果上追加这些关键字，不另行定义工具 Schema；
 * 工具目录仍以 text、integer、boolean、enumString 等辅助方法组合参数。
 *
 * @author Joker.X
 */
internal object AgentToolSchemaExtensions {

    /**
     * 构造带最小长度约束的字符串参数 Schema。
     *
     * @param description 参数说明
     * @param maxLength 最大长度，不限制时为 null
     * @param minLength 最小长度，不限制时为 null
     * @return 字符串参数 Schema
     * @author Joker.X
     */
    fun text(
        description: String,
        maxLength: Int? = null,
        minLength: Int? = null,
    ): JsonObject = AgentToolSchema.text(description, maxLength)
        .withKeyword("minLength", minLength?.let { JsonPrimitive(it) })

    /**
     * 构造可带默认值的整数参数 Schema。
     *
     * @param description 参数说明
     * @param minimum 最小值，不限制时为 null
     * @param maximum 最大值，不限制时为 null
     * @param default 默认值，未声明时为 null
     * @return 整数参数 Schema
     * @author Joker.X
     */
    fun integer(
        description: String,
        minimum: Int? = null,
        maximum: Int? = null,
        default: Int? = null,
    ): JsonObject = AgentToolSchema.integer(description, minimum, maximum)
        .withKeyword("default", default?.let { JsonPrimitive(it) })

    /**
     * 构造可带默认值的布尔参数 Schema。
     *
     * @param description 参数说明
     * @param default 默认值，未声明时为 null
     * @return 布尔参数 Schema
     * @author Joker.X
     */
    fun boolean(
        description: String,
        default: Boolean? = null,
    ): JsonObject = AgentToolSchema.boolean(description)
        .withKeyword("default", default?.let { JsonPrimitive(it) })

    /**
     * 构造带默认值的枚举字符串参数 Schema。
     *
     * @param default 默认取值
     * @param description 参数说明
     * @param values 允许的取值
     * @return 枚举字符串参数 Schema
     * @author Joker.X
     */
    fun enumStringWithDefault(
        default: String,
        description: String,
        vararg values: String,
    ): JsonObject = AgentToolSchema.enumString(description, *values)
        .withKeyword("default", JsonPrimitive(default))

    /**
     * 构造带条目长度与数量约束的字符串数组参数 Schema。
     *
     * @param description 参数说明
     * @param itemMaxLength 数组元素最大长度
     * @param minItems 最少元素数量
     * @param maxItems 最多元素数量
     * @return 字符串数组参数 Schema，元素不允许重复
     * @author Joker.X
     */
    fun stringArray(
        description: String,
        itemMaxLength: Int,
        minItems: Int,
        maxItems: Int,
    ): JsonObject = JsonObject(
        mapOf(
            "type" to JsonPrimitive("array"),
            "description" to JsonPrimitive(description),
            "items" to JsonObject(
                mapOf(
                    "type" to JsonPrimitive("string"),
                    "maxLength" to JsonPrimitive(itemMaxLength),
                ),
            ),
            "minItems" to JsonPrimitive(minItems),
            "maxItems" to JsonPrimitive(maxItems),
            "uniqueItems" to JsonPrimitive(true),
        ),
    )

    /**
     * 构造带枚举取值与数量上限的字符串数组参数 Schema。
     *
     * 元素为封闭枚举集合，数组最多包含 maxItems 个不重复元素；用于重复星期这类取值固定的列表参数。
     *
     * @param description 参数说明
     * @param maxItems 最多元素数量，不限制时为 null
     * @param values 数组元素允许的取值
     * @return 字符串数组参数 Schema，元素不允许重复
     * @author Joker.X
     */
    fun enumStringArray(
        description: String,
        maxItems: Int? = null,
        vararg values: String,
    ): JsonObject = AgentToolSchema.stringArray(description, *values)
        .withKeyword("maxItems", maxItems?.let { JsonPrimitive(it) })

    /**
     * 构造参数对象 Schema，可附加若干必填参数组合。
     *
     * oneOf 中的每一项声明一组必填参数，调用方必须至少满足其中一组；
     * 用于 url 与 document_id 这类二选一入口。
     *
     * @param properties 参数名到参数 Schema 的映射
     * @param required 无条件必填的参数名列表
     * @param oneOfRequired 每组二选一的必填参数名列表
     * @return 参数 Schema JSON
     * @author Joker.X
     */
    fun parameters(
        properties: Map<String, JsonObject> = emptyMap(),
        required: List<String> = emptyList(),
        oneOfRequired: List<List<String>> = emptyList(),
    ): JsonObject {
        val base = AgentToolSchema.parameters(properties, required)
        if (oneOfRequired.isEmpty()) return base
        val oneOf = JsonArray(
            oneOfRequired.map { names ->
                JsonObject(
                    mapOf(
                        "required" to JsonArray(names.map { JsonPrimitive(it) }),
                    ),
                )
            },
        )
        return JsonObject(base + ("oneOf" to oneOf))
    }

    /**
     * 向参数 Schema 追加关键字。
     *
     * @param name 关键字名称
     * @param value 关键字取值，为 null 时不追加
     * @return 追加后的参数 Schema
     * @author Joker.X
     */
    private fun JsonObject.withKeyword(
        name: String,
        value: JsonElement?,
    ): JsonObject = if (value == null) this else JsonObject(this + (name to value))
}
