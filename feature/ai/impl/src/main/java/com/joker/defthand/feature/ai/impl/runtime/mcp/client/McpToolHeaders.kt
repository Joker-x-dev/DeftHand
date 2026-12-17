package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import java.math.BigDecimal
import java.math.BigInteger
import java.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 将现代 MCP schema 中可直接定位的 x-mcp-header 参数映射到请求头。
 *
 * 只处理输入 Schema 中 top-level properties 及嵌套对象 properties 上标注了 x-mcp-header 的
 * string/integer/boolean 参数；参数路径不存在、类型不符或整数值超出 IEEE-754 安全整数范围时不生成请求头。
 * 请求头名称前缀为 Mcp-Param-，取值按 MCP 请求头编码规则进行 ASCII 与 Base64 包装。
 *
 * @author Joker.X
 */
internal class McpToolHeaders private constructor(
    private val bindings: List<Binding>,
) {

    /**
     * 从工具参数中提取请求头。
     *
     * @param arguments 工具调用参数
     * @return 请求头名称到编码后取值的映射
     * @author Joker.X
     */
    fun extract(arguments: JsonObject): Map<String, String> = buildMap {
        bindings.forEach { binding ->
            val value = arguments.valueAt(binding.path) ?: return@forEach
            val rendered = when (value) {
                is JsonPrimitive -> when {
                    value.isString -> value.content.takeIf { binding.type == TYPE_STRING }
                    value.booleanOrNull != null -> value.booleanOrNull.toString().takeIf { binding.type == TYPE_BOOLEAN }
                    value.content.isNumberContent() -> value.content.toBigDecimalOrNull()
                        ?.renderIntegerOrNull()?.takeIf { binding.type == TYPE_INTEGER }

                    else -> null
                }

                else -> null
            } ?: return@forEach
            put(HEADER_PREFIX + binding.headerName, encodeMcpHeaderValue(rendered))
        }
    }

    /** JsonPrimitive 内容是否为数字字面量。 */
    private fun String.isNumberContent(): Boolean = matches(NUMBER_PATTERN)

    /** 绑定路径与请求头信息。 */
    private data class Binding(
        val path: List<String>,
        val headerName: String,
        val type: String,
    )

    companion object {

        /**
         * 从工具输入 Schema 构建请求头绑定。
         *
         * @param schema 工具 inputSchema
         * @return 请求头绑定集合
         * @author Joker.X
         */
        fun fromSchema(schema: JsonObject): McpToolHeaders {
            val bindings = mutableListOf<Binding>()

            fun visit(node: JsonObject, path: List<String>) {
                val properties = node["properties"] as? JsonObject ?: return
                properties.forEach { (propertyName, propertyElement) ->
                    val propertySchema = propertyElement as? JsonObject ?: return@forEach
                    val propertyPath = path + propertyName
                    val headerExtension = propertySchema[EXTENSION] as? JsonPrimitive
                    val headerName = headerExtension?.takeIf { it.isString }?.content
                        ?.takeIf { it.isNotBlank() }
                        ?.takeIf { it.matches(HEADER_TOKEN) }
                    val type = (propertySchema["type"] as? JsonPrimitive)?.content
                    if (headerName != null && type in SUPPORTED_TYPES) {
                        bindings += Binding(propertyPath, headerName, requireNotNull(type))
                    }
                    visit(propertySchema, propertyPath)
                }
            }

            visit(schema, emptyList())
            return McpToolHeaders(bindings)
        }

        /** Schema 扩展字段名。 */
        private const val EXTENSION = "x-mcp-header"

        /** 请求头前缀。 */
        private const val HEADER_PREFIX = "Mcp-Param-"

        /** 字符串类型名。 */
        private const val TYPE_STRING = "string"

        /** 整数类型名。 */
        private const val TYPE_INTEGER = "integer"

        /** 布尔类型名。 */
        private const val TYPE_BOOLEAN = "boolean"

        /** 支持映射的 Schema 类型。 */
        private val SUPPORTED_TYPES = setOf(TYPE_STRING, TYPE_INTEGER, TYPE_BOOLEAN)

        /** 合法的 HTTP field name。 */
        private val HEADER_TOKEN = Regex("""[!#${'$'}%&'*+.^_`|~0-9A-Za-z-]+""")

        /** 数字字面量。 */
        private val NUMBER_PATTERN = Regex("""-?(?:\d+)(?:\.\d+)?(?:[eE][+-]?\d+)?""")
    }
}

/**
 * 按 MCP 请求头编码规则编码取值。
 *
 * 仅含可打印 ASCII 与制表符、首尾不含空白且不呈 base64 包装形态的文本原样返回；
 * 其余取值使用 UTF-8 Base64 并包在 `=?base64?...?=` 中。
 *
 * @param value 原始取值
 * @return 可写入 HTTP 请求头的 ASCII 取值
 * @author Joker.X
 */
internal fun encodeMcpHeaderValue(value: String): String {
    val plainAscii = value.all { character ->
        character == '\t' || character.code in 0x20..0x7e
    } && !value.startsWith(' ') && !value.endsWith(' ') &&
        !value.startsWith('\t') && !value.endsWith('\t') &&
        !(value.startsWith(BASE64_PREFIX) && value.endsWith(BASE64_SUFFIX))
    if (plainAscii) return value

    val encoded = Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
    return BASE64_PREFIX + encoded + BASE64_SUFFIX
}

/**
 * 按路径读取嵌套 JSON 对象中的原始值。
 *
 * @param path 属性路径
 * @return 命中的值，路径不存在或为 null 时返回 null
 * @author Joker.X
 */
private fun JsonObject.valueAt(path: List<String>): JsonElement? {
    var current: JsonElement = this
    path.forEach { key ->
        val container = current as? JsonObject ?: return null
        val next = container[key] ?: return null
        if (next is JsonPrimitive && next.content == "null" && !next.isString) return null
        current = next
    }
    return current
}

/**
 * 将数字文本渲染为安全范围内的整数。
 *
 * @return 整数文本，非整数或超出 ±9007199254740991 时为 null
 * @author Joker.X
 */
private fun BigDecimal.renderIntegerOrNull(): String? {
    val integer = runCatching { toBigIntegerExact() }.getOrNull() ?: return null
    if (integer !in MIN_SAFE_INTEGER..MAX_SAFE_INTEGER) return null
    return integer.toString()
}

/**
 * 判断字符串是否为可解析的小数。
 *
 * @return 可解析时为 [BigDecimal]，否则为 null
 * @author Joker.X
 */
private fun String.toBigDecimalOrNull(): BigDecimal? = runCatching { BigDecimal(this) }.getOrNull()

/** Base64 包装前缀。 */
private const val BASE64_PREFIX = "=?base64?"

/** Base64 包装后缀。 */
private const val BASE64_SUFFIX = "?="

/** IEEE-754 安全整数上界。 */
private val MAX_SAFE_INTEGER = BigInteger("9007199254740991")

/** IEEE-754 安全整数下界。 */
private val MIN_SAFE_INTEGER = MAX_SAFE_INTEGER.negate()
