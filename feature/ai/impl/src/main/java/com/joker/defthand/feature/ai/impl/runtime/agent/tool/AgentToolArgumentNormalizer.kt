package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 工具参数容错归一化器。
 *
 * 按工具 JSON Schema 递归修复模型常见的格式偏差：数组/对象被编码成字符串、数字与布尔被写成
 * 字符串、字符串数组元素带多余引号，以及端侧模型输出中泄漏的特殊控制标记。修复只针对可还原的
 * 类型偏差，不改变参数业务语义，也不放宽 Schema 未声明字段与非法枚举的校验。
 *
 * 云端与端侧共用同一入口，避免为单个工具追加提示词或实现单独适配。
 *
 * @author Joker.X
 */
internal object AgentToolArgumentNormalizer {

    /** 端侧模型可能泄漏到参数中的特殊控制标记。 */
    private val SPECIAL_TOKEN = Regex("""<\|[^>]*>""")

    /** 由空白分隔的工具名样式片段。 */
    private val IDENTIFIER = Regex("""^[A-Za-z0-9_./:\-]+$""")

    /**
     * 归一化工具参数的 JSON 文本。
     *
     * 参数不是合法 JSON 对象时原样返回，由后续执行层按非法参数处理。
     *
     * @param raw 模型给出的参数字符串
     * @param schema 工具完整的 OpenAI function 形态 Schema，未知时为 null
     * @return 归一化后的参数字符串
     * @author Joker.X
     */
    fun normalize(raw: String, schema: JsonObject?): String {
        if (schema == null) return raw
        val arguments = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return raw
        val normalized = normalizeObject(arguments, schema)
        return if (normalized == arguments) raw else normalized.toString()
    }

    /**
     * 按 Schema 归一化参数对象。
     *
     * @param arguments 原始参数对象
     * @param schema 工具完整 Schema
     * @return 归一化后的参数对象
     * @author Joker.X
     */
    fun normalizeObject(arguments: JsonObject, schema: JsonObject): JsonObject {
        val parameters = parameterSchemaOf(schema) ?: return arguments
        val properties = parameters["properties"] as? JsonObject ?: return arguments
        var changed = false
        val normalized = arguments.mapValues { (name, value) ->
            val propertySchema = properties[name] as? JsonObject ?: return@mapValues value
            val result = normalizeValue(value, propertySchema)
            if (result != value) changed = true
            result
        }
        return if (changed) JsonObject(normalized) else arguments
    }

    /**
     * 按单个参数 Schema 归一化取值。
     *
     * @param value 原始取值
     * @param schema 参数 Schema
     * @return 归一化后的取值
     * @author Joker.X
     */
    private fun normalizeValue(value: JsonElement, schema: JsonObject): JsonElement {
        val type = (schema["type"] as? JsonPrimitive)?.contentOrNull
        return when (type) {
            "array" -> normalizeArray(value, schema)
            "object" -> normalizeObjectValue(value, schema)
            "integer" -> normalizeInteger(value)
            "number" -> normalizeNumber(value)
            "boolean" -> normalizeBoolean(value)
            "string" -> normalizeString(value, schema)
            else -> value
        }
    }

    /**
     * 归一化字符串参数，清理特殊控制标记并按枚举声明匹配取值。
     *
     * @param value 原始取值
     * @param schema 参数 Schema
     * @return 归一化后的取值
     * @author Joker.X
     */
    private fun normalizeString(value: JsonElement, schema: JsonObject): JsonElement {
        val primitive = value as? JsonPrimitive ?: return value
        val raw = primitive.contentOrNull ?: return value
        val enumValues = (schema["enum"] as? JsonArray)?.mapNotNull { item ->
            (item as? JsonPrimitive)?.contentOrNull
        }
        // 普通字符串参数保持原文，仅枚举取值做控制标记清理与匹配
        if (enumValues == null) return if (primitive.isString) value else JsonPrimitive(raw)
        val cleaned = cleanSpecialTokens(raw)
        val matched = enumValues?.let { values ->
            val text = cleaned.trim().stripWrappingQuotes()
            values.firstOrNull { candidate -> candidate == text }
                ?: values.firstOrNull { candidate -> candidate.equals(text, ignoreCase = true) }
        }
        val result = matched ?: raw
        if (!primitive.isString && matched == null) return value
        return if (result == raw && primitive.isString) value else JsonPrimitive(result)
    }

    /**
     * 归一化整数参数，兼容模型把数字写成字符串的情况。
     *
     * @param value 原始取值
     * @return 归一化后的取值，无法还原时返回原值
     * @author Joker.X
     */
    private fun normalizeInteger(value: JsonElement): JsonElement {
        val primitive = value as? JsonPrimitive ?: return value
        val text = cleanSpecialTokens(primitive.contentOrNull ?: return value)
            .trim()
            .stripWrappingQuotes()
        val parsed = text.toIntOrNull()
            ?: text.toDoubleOrNull()?.takeIf { number -> number % 1.0 == 0.0 }?.toInt()
            ?: return value
        return JsonPrimitive(parsed)
    }

    /**
     * 归一化数值参数，兼容模型把数字写成字符串的情况。
     *
     * @param value 原始取值
     * @return 归一化后的取值，无法还原时返回原值
     * @author Joker.X
     */
    private fun normalizeNumber(value: JsonElement): JsonElement {
        val primitive = value as? JsonPrimitive ?: return value
        val text = cleanSpecialTokens(primitive.contentOrNull ?: return value)
            .trim()
            .stripWrappingQuotes()
        val parsed = text.toDoubleOrNull() ?: return value
        return JsonPrimitive(parsed)
    }

    /**
     * 归一化布尔参数，兼容模型把布尔写成字符串的情况。
     *
     * @param value 原始取值
     * @return 归一化后的取值，无法还原时返回原值
     * @author Joker.X
     */
    private fun normalizeBoolean(value: JsonElement): JsonElement {
        val primitive = value as? JsonPrimitive ?: return value
        val text = cleanSpecialTokens(primitive.contentOrNull ?: return value)
            .trim()
            .stripWrappingQuotes()
        val parsed = when (text.lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> return value
        }
        return JsonPrimitive(parsed)
    }

    /**
     * 归一化数组参数，兼容数组被编码为字符串或数组元素带多余引号的情况。
     *
     * @param value 原始取值
     * @param schema 数组 Schema
     * @return 归一化后的取值
     * @author Joker.X
     */
    private fun normalizeArray(value: JsonElement, schema: JsonObject): JsonElement {
        val itemSchema = schema["items"] as? JsonObject
        val array = when (value) {
            is JsonArray -> value
            is JsonPrimitive -> parseArray(value.contentOrNull.orEmpty())
            else -> return value
        }
        if (array == null) return value
        val normalized = JsonArray(array.map { item ->
            val cleaned = if (item is JsonPrimitive && item.isString) {
                val text = cleanSpecialTokens(item.content)
                val stripped = text.stripWrappingQuotes()
                // 仅对标识符样式的引用字符串去除包裹引号，避免改动普通文本参数
                JsonPrimitive(if (IDENTIFIER.matches(stripped)) stripped else text)
            } else {
                item
            }
            if (itemSchema == null) cleaned else normalizeValue(cleaned, itemSchema)
        })
        return normalized
    }

    /**
     * 归一化对象参数，兼容对象被编码为 JSON 字符串的情况。
     *
     * @param value 原始取值
     * @param schema 对象 Schema
     * @return 归一化后的取值
     * @author Joker.X
     */
    private fun normalizeObjectValue(value: JsonElement, schema: JsonObject): JsonElement {
        val primitive = value as? JsonPrimitive ?: if (value is JsonObject) {
            return normalizeObject(value, schema)
        } else {
            return value
        }
        val text = cleanSpecialTokens(primitive.contentOrNull ?: return value).trim()
        val parsed = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: return value
        return normalizeObject(parsed, schema)
    }

    /**
     * 把可能表示为字符串的数组还原为 JSON 数组。
     *
     * 支持的写法包括标准 JSON 数组、带多余引号或控制标记的数组、方括号包裹的列表文本，
     * 以及逗号、分号或换行分隔的列表文本；单个名称值按一个元素的数组处理。
     *
     * @param raw 原始文本
     * @return 还原出的数组，空文本时为空数组
     * @author Joker.X
     */
    private fun parseArray(raw: String): JsonArray? {
        val text = cleanSpecialTokens(raw).trim()
        if (text.isEmpty()) return JsonArray(emptyList())
        runCatching { Json.parseToJsonElement(text) }.getOrNull()?.let { parsed ->
            return when (parsed) {
                is JsonArray -> parsed
                is JsonPrimitive -> JsonArray(listOf(parsed))
                else -> null
            }
        }
        val hasBrackets = text.startsWith("[") || text.endsWith("]")
        val inner = text.trim().removePrefix("[").removeSuffix("]").trim()
        if (inner.isEmpty()) return JsonArray(emptyList())
        val parts = inner.split(Regex("""[,;，；\n\r]+"""))
            .map { part -> part.stripWrappingQuotes() }
            .filter { part -> part.isNotEmpty() }
        // 仅在方括号包裹的列表文本中拆分空白分隔的标识符，普通文本保持为单个条目
        val expanded = if (parts.size == 1 && hasBrackets) splitIdentifiers(parts.single()) else parts
        return JsonArray(expanded.map { part -> JsonPrimitive(part) })
    }

    /**
     * 拆分由空白分隔的标识符样式列表。
     *
     * 只拆分为全空白包裹的简单标识符，避免把普通文本参数误拆成多个条目。
     *
     * @param text 原始文本
     * @return 拆分后的条目
     * @author Joker.X
     */
    private fun splitIdentifiers(text: String): List<String> {
        val parts = text.trim().split(Regex("""\s+""")).filter { part -> part.isNotEmpty() }
        if (parts.size <= 1) return listOf(text)
        return if (parts.all { part -> IDENTIFIER.matches(part) }) parts else listOf(text)
    }

    /**
     * 去除特殊控制标记。
     *
     * @param text 原始文本
     * @return 清理后的文本
     * @author Joker.X
     */
    private fun cleanSpecialTokens(text: String): String = text.replace(SPECIAL_TOKEN, "")

    /**
     * 去除包裹整个字符串的多余引号。
     *
     * @param raw 原始文本
     * @return 去除包裹引号后的文本
     * @author Joker.X
     */
    private fun String.stripWrappingQuotes(): String {
        var text = trim()
        while (text.length >= 2) {
            val first = text.first()
            val last = text.last()
            val wrapped = (first == '"' && last == '"') ||
                (first == '\'' && last == '\'') ||
                (first == '`' && last == '`')
            if (!wrapped) break
            text = text.substring(1, text.length - 1).trim()
        }
        return text
    }

    /**
     * 读取工具 Schema 中的参数对象声明。
     *
     * @param schema 工具完整 Schema
     * @return 参数对象声明，缺失时为 null
     * @author Joker.X
     */
    private fun parameterSchemaOf(schema: JsonObject): JsonObject? {
        val function = schema["function"] as? JsonObject
        if (function != null) return function["parameters"] as? JsonObject
        val parameters = schema["parameters"] as? JsonObject
        return parameters ?: schema
    }
}
