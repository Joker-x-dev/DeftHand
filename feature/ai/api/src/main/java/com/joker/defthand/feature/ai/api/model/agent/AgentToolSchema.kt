package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 工具 JSON Schema 构造器。
 *
 * 统一生成 OpenAI function 形态的工具描述，供各工具目录复用。输出结构固定为
 * `{"type":"function","function":{"name":...,"description":...,"parameters":...}}`，
 * 与 Eta 的 `AgentToolSchema` 一致；属性级辅助函数收敛常用字段约束，避免各目录重复书写字面量。
 *
 * 本项目工具 Schema 统一以 kotlinx.serialization 的 `JsonObject` 表达。从 Eta 移植工具目录时，
 * 需要把 `org.json` 的 `JSONObject` 构造与读写改写为 `buildJsonObject { }`、`put`、`add` 等
 * kotlinx API；本对象的 `parameters`、`text`、`integer`、`enumString` 等辅助方法可直接复用，
 * 用于缩短改写过程。
 *
 * @author Joker.X
 */
object AgentToolSchema {

    /**
     * 构造 OpenAI function 形态的工具描述。
     *
     * @param name 工具名
     * @param description 面向模型的用途说明
     * @param parameters 参数 JSON Schema
     * @return 工具描述 JSON
     * @author Joker.X
     */
    fun function(
        name: String,
        description: String,
        parameters: JsonObject,
    ): JsonObject = buildJsonObject {
        put("type", "function")
        put(
            "function",
            buildJsonObject {
                put("name", name)
                put("description", description)
                put("parameters", parameters)
            },
        )
    }

    /**
     * 按属性表构造工具描述。
     *
     * @param name 工具名
     * @param description 面向模型的用途说明
     * @param properties 参数名到参数 Schema 的映射
     * @param required 必填参数名列表
     * @return 工具描述 JSON
     * @author Joker.X
     */
    fun function(
        name: String,
        description: String,
        properties: Map<String, JsonObject>,
        required: List<String> = emptyList(),
    ): JsonObject = function(name, description, parameters(properties, required))

    /**
     * 构造参数对象的 JSON Schema。
     *
     * @param properties 参数名到参数 Schema 的映射
     * @param required 必填参数名列表
     * @param additionalProperties 是否允许未声明参数
     * @return 参数 Schema JSON
     * @author Joker.X
     */
    fun parameters(
        properties: Map<String, JsonObject> = emptyMap(),
        required: List<String> = emptyList(),
        additionalProperties: Boolean = false,
    ): JsonObject = buildJsonObject {
        put("type", "object")
        put(
            "properties",
            buildJsonObject {
                properties.forEach { (propertyName, schema) -> put(propertyName, schema) }
            },
        )
        put(
            "required",
            buildJsonArray { required.forEach { add(it) } },
        )
        put("additionalProperties", additionalProperties)
    }

    /**
     * 构造无参数工具描述。
     *
     * @param name 工具名
     * @param description 面向模型的用途说明
     * @return 工具描述 JSON
     * @author Joker.X
     */
    fun emptyFunction(
        name: String,
        description: String,
    ): JsonObject = function(name, description, parameters())

    /**
     * 构造字符串参数 Schema。
     *
     * @param description 参数说明
     * @param maxLength 最大长度，不限制时为 null
     * @return 字符串参数 Schema
     * @author Joker.X
     */
    fun text(
        description: String,
        maxLength: Int? = null,
    ): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", description)
        maxLength?.let { put("maxLength", it) }
    }

    /**
     * 构造整数参数 Schema。
     *
     * @param description 参数说明
     * @param minimum 最小值，不限制时为 null
     * @param maximum 最大值，不限制时为 null
     * @return 整数参数 Schema
     * @author Joker.X
     */
    fun integer(
        description: String,
        minimum: Int? = null,
        maximum: Int? = null,
    ): JsonObject = buildJsonObject {
        put("type", "integer")
        put("description", description)
        minimum?.let { put("minimum", it) }
        maximum?.let { put("maximum", it) }
    }

    /**
     * 构造数值参数 Schema。
     *
     * @param description 参数说明
     * @param minimum 最小值，不限制时为 null
     * @param maximum 最大值，不限制时为 null
     * @return 数值参数 Schema
     * @author Joker.X
     */
    fun number(
        description: String,
        minimum: Double? = null,
        maximum: Double? = null,
    ): JsonObject = buildJsonObject {
        put("type", "number")
        put("description", description)
        minimum?.let { put("minimum", it) }
        maximum?.let { put("maximum", it) }
    }

    /**
     * 构造布尔参数 Schema。
     *
     * @param description 参数说明
     * @return 布尔参数 Schema
     * @author Joker.X
     */
    fun boolean(description: String): JsonObject = buildJsonObject {
        put("type", "boolean")
        put("description", description)
    }

    /**
     * 构造枚举字符串参数 Schema。
     *
     * @param description 参数说明
     * @param values 允许的取值
     * @return 枚举字符串参数 Schema
     * @author Joker.X
     */
    fun enumString(
        description: String,
        vararg values: String,
    ): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", description)
        put(
            "enum",
            buildJsonArray { values.forEach { add(it) } },
        )
    }

    /**
     * 构造枚举字符串数组参数 Schema。
     *
     * @param description 参数说明
     * @param values 数组元素允许的取值
     * @return 字符串数组参数 Schema
     * @author Joker.X
     */
    fun stringArray(
        description: String,
        vararg values: String,
    ): JsonObject = buildJsonObject {
        put("type", "array")
        put("items", enumString(description, *values))
        put("uniqueItems", true)
        put("description", description)
    }

    /**
     * 构造整数数组参数 Schema。
     *
     * @param description 参数说明
     * @param minimum 单个元素最小值，null 表示不限制
     * @param maximum 单个元素最大值，null 表示不限制
     * @param minItems 最少元素数量
     * @param maxItems 最多元素数量
     * @return 整数数组参数 Schema
     * @author Joker.X
     */
    fun integerArray(
        description: String,
        minimum: Int? = null,
        maximum: Int? = null,
        minItems: Int = 1,
        maxItems: Int = 20,
    ): JsonObject = buildJsonObject {
        put("type", "array")
        put(
            "items",
            buildJsonObject {
                put("type", "integer")
                minimum?.let { put("minimum", it) }
                maximum?.let { put("maximum", it) }
            },
        )
        put("minItems", minItems)
        put("maxItems", maxItems)
        put("description", description)
    }

    /**
     * 构造坐标空间参数 Schema。
     *
     * @return 坐标空间参数 Schema
     * @author Joker.X
     */
    fun coordinateSpace(): JsonObject = buildJsonObject {
        put("type", "string")
        put(
            "enum",
            buildJsonArray {
                add("normalized")
                add("screen")
                add("screenshot")
            },
        )
        put(
            "description",
            "必填。normalized（推荐）：x、y 取 0–999，相对整块屏幕的比例，看截图时用它，不受图片缩放影响；" +
                "screen：真实屏幕像素，ui_nodes 的 center/bounds 即此坐标；" +
                "screenshot：最近一次附图的原始像素，仅当确定看到的是未缩放原图时使用。",
        )
    }

    /**
     * 构造 Android 用户编号参数 Schema。
     *
     * @return 用户编号参数 Schema
     * @author Joker.X
     */
    fun userId(): JsonObject = integer(
        description = "Android 用户编号，默认当前应用所属用户；其他用户或工作资料返回 USER_SCOPE_UNSUPPORTED",
        minimum = 0,
        maximum = Int.MAX_VALUE,
    )

    /**
     * 构造文件或目录版本号参数 Schema。
     *
     * @return 版本号参数 Schema
     * @author Joker.X
     */
    fun revision(): JsonObject = text(
        description = "上一次文件或目录结果中的 revision；不同环境和身份的版本不能混用。",
        maxLength = 256,
    )

    /**
     * 构造文件路径参数 Schema。
     *
     * @return 路径参数 Schema
     * @author Joker.X
     */
    fun path(): JsonObject = text(
        description = "绝对路径或相对于工作目录的路径；仅接受文件系统路径，不接受 content URI。",
        maxLength = 4096,
    )
}
