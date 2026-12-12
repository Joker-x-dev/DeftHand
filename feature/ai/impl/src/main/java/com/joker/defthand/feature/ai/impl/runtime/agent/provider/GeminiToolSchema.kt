package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.child
import com.joker.defthand.feature.ai.impl.state.project
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema

/**
 * Gemini 工具声明与参数 Schema 适配。
 *
 * Gemini 的工具声明没有 function 外层包装，参数 Schema 也不接受顶层组合关键字；
 * 组合分支的必填属性必须在分支内本地声明，否则服务端会拒绝整请求。
 *
 * 本对象把 [AgentToolSchema] 产出的 OpenAI 形态声明转换为 Gemini 形态：
 * 解包 function 字段、按 Gemini 约束投影参数 Schema，并按需追加服务端托管搜索工具。
 * 原始工具契约仍由工具目录持有，投影只作用于发送副本。
 *
 * @author Joker.X
 */
internal object GeminiToolSchema {

    /** 参数 Schema 中的组合关键字。 */
    private val COMBINATORS = listOf("allOf", "anyOf", "oneOf")

    /** 值为 Schema 映射的关键字。 */
    private val SCHEMA_MAPS = listOf(
        "properties", "patternProperties", "\$defs", "definitions",
        "dependentSchemas", "dependencies",
    )

    /** 值为单个 Schema 的关键字。 */
    private val SINGLE_SCHEMAS = listOf(
        "additionalProperties", "unevaluatedProperties", "propertyNames",
        "additionalItems", "unevaluatedItems", "contains", "contentSchema",
        "not", "if", "then", "else",
    )

    /** 值为 Schema 或 Schema 数组的关键字。 */
    private val SEQUENCE_SCHEMAS = listOf("items", "prefixItems")

    /** 引用与标识关键字。 */
    private val REFERENCE_KEYWORDS = setOf(
        "\$id", "id", "\$anchor", "\$dynamicAnchor", "\$recursiveAnchor",
        "\$ref", "\$dynamicRef", "\$recursiveRef",
    )

    /** 声明对象封闭性的关键字。 */
    private val CLOSED_KEYWORDS = listOf("additionalProperties", "unevaluatedProperties")

    /** 托管联网工具声明类型。 */
    private const val HOSTED_WEB_SEARCH_TOOL_TYPE = "google_search"

    /**
     * 转换工具声明数组。
     *
     * @param tools OpenAI function 形态的工具声明
     * @param hostedWebSearchEnabled 是否追加服务端托管搜索工具
     * @return Gemini 形态的工具声明数组
     * @author Joker.X
     */
    fun convertTools(tools: JsonArray, hostedWebSearchEnabled: Boolean): JsonArray = buildJsonArray {
        tools.forEach { element ->
            val function = (element as? JsonObject)?.objectValue("function") ?: return@forEach
            val name = function.stringValue("name").orEmpty()
            if (name.isBlank()) return@forEach
            add(
                buildJsonObject {
                    put("type", "function")
                    put("name", name)
                    put("description", function.stringValue("description").orEmpty())
                    put(
                        "parameters",
                        project(
                            function.objectValue("parameters")
                                ?: buildJsonObject { put("type", "object") },
                        ),
                    )
                },
            )
        }
        if (hostedWebSearchEnabled) {
            add(buildJsonObject { put("type", HOSTED_WEB_SEARCH_TOOL_TYPE) })
        }
    }

    /**
     * 投影参数 Schema。
     *
     * @param parameters OpenAI 形态的参数 Schema
     * @return Gemini 可接受的参数 Schema
     * @author Joker.X
     */
    fun project(parameters: JsonObject): JsonObject =
        projectSchema(parameters, emptyMap())

    /**
     * 递归投影 Schema。
     *
     * 封闭规则可能观察子分支的属性评估结果，外层属性不能绕过本层继续传入后代；
     * 带引用或标识的 Schema 会改变引用作用域，同样不参与属性继承。
     *
     * @param schema 当前 Schema
     * @param inheritedProperties 可向下传递的属性定义
     * @return 投影后的 Schema
     * @author Joker.X
     */
    private fun projectSchema(
        schema: JsonObject,
        inheritedProperties: Map<String, JsonElement>,
    ): JsonObject {
        val originalProperties = schema.objectValue("properties") ?: JsonObject(emptyMap())
        val canDeclare = CLOSED_KEYWORDS.none { key ->
            schema[key] != null && schema[key] != JsonPrimitive(true)
        }
        val inherited = if (!canDeclare || REFERENCE_KEYWORDS.any { it in schema }) {
            emptyMap()
        } else {
            inheritedProperties
        }
        var properties = originalProperties
        var declared = false
        if (canDeclare) {
            schema.arrayValue("required")?.forEach { element ->
                val name = (element as? JsonPrimitive)?.contentOrNull ?: return@forEach
                val definition = inherited[name] ?: return@forEach
                if (name in properties || !canCopy(definition)) return@forEach
                properties = JsonObject(properties + (name to definition))
                declared = true
            }
        }
        val withProperties = if (declared) JsonObject(schema + ("properties" to properties)) else schema
        val visible = inherited + properties.toMap()
        return mapSubschemas(withProperties) { child, sameInstance ->
            projectSchema(child, if (sameInstance) visible else emptyMap())
        }
    }

    /**
     * 判断属性定义是否可复制到组合分支。
     *
     * 布尔 Schema 可复制；带引用或标识的定义复制后会改变引用作用域，因此不可复制。
     *
     * @param definition 属性定义
     * @return 可复制时为 true
     * @author Joker.X
     */
    private fun canCopy(definition: JsonElement): Boolean = when (definition) {
        is JsonObject -> REFERENCE_KEYWORDS.none { it in definition } &&
            allSubschemas(definition).all(::canCopy)
        is JsonPrimitive -> !definition.isString
        else -> false
    }

    /**
     * 遍历全部子 Schema。
     *
     * @param schema 当前 Schema
     * @return 子 Schema 列表
     * @author Joker.X
     */
    private fun allSubschemas(schema: JsonObject): List<JsonObject> {
        val children = mutableListOf<JsonObject>()
        COMBINATORS.forEach { keyword ->
            schema.arrayValue(keyword)?.forEach { element ->
                (element as? JsonObject)?.let(children::add)
            }
        }
        SCHEMA_MAPS.forEach { keyword ->
            schema.objectValue(keyword)?.values?.forEach { element ->
                (element as? JsonObject)?.let(children::add)
            }
        }
        SINGLE_SCHEMAS.forEach { keyword ->
            (schema[keyword] as? JsonObject)?.let(children::add)
        }
        SEQUENCE_SCHEMAS.forEach { keyword ->
            when (val value = schema[keyword]) {
                is JsonObject -> children += value
                is JsonArray -> value.forEach { element -> (element as? JsonObject)?.let(children::add) }
                else -> Unit
            }
        }
        return children
    }

    /**
     * 重建 Schema 中的子 Schema。
     *
     * @param schema 当前 Schema
     * @param visit 子 Schema 转换函数，参数为子 Schema 与是否与父级同一实例
     * @return 重建后的 Schema
     * @author Joker.X
     */
    private fun mapSubschemas(
        schema: JsonObject,
        visit: (JsonObject, Boolean) -> JsonObject,
    ): JsonObject {
        val updated = LinkedHashMap<String, JsonElement>(schema)
        fun mapObjectChild(keyword: String, sameInstance: Boolean) {
            val child = updated[keyword] as? JsonObject ?: return
            updated[keyword] = visit(child, sameInstance)
        }

        fun mapArrayChild(keyword: String, sameInstance: Boolean) {
            val children = updated[keyword] as? JsonArray ?: return
            updated[keyword] = JsonArray(
                children.map { element ->
                    (element as? JsonObject)?.let { visit(it, sameInstance) } ?: element
                },
            )
        }

        COMBINATORS.forEach { mapArrayChild(it, true) }
        SCHEMA_MAPS.forEach { mapObjectChild(it, false) }
        SINGLE_SCHEMAS.forEach { mapObjectChild(it, false) }
        SEQUENCE_SCHEMAS.forEach { keyword ->
            when (updated[keyword]) {
                is JsonObject -> mapObjectChild(keyword, false)
                is JsonArray -> mapArrayChild(keyword, false)
                else -> Unit
            }
        }
        return JsonObject(updated)
    }
}
