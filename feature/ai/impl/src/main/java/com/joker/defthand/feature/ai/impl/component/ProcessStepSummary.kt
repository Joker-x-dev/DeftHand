package com.joker.defthand.feature.ai.impl.component

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.model.AiTraceFieldFormatter

/**
 * 步骤参数或结果的一个展示字段。
 *
 * 与工具轨迹字段共用同一结构，中文键名与本地化值由格式化器产出。
 *
 * @author Joker.X
 */
internal typealias ProcessStepField = com.joker.defthand.feature.ai.impl.model.TraceField

/**
 * 步骤的错误信息。
 *
 * @param code 错误码，缺失时为 null
 * @param message 错误说明，缺失时为 null
 * @author Joker.X
 */
internal data class ProcessStepError(
    val code: String?,
    val message: String?,
)

/**
 * 步骤的结构化展示数据。
 *
 * 参数与结果分开；JSON 对象拆成中文键值字段行，非 JSON 文本作为兜底正文；
 * 机器字段与错误码不进入字段行，页面不再提供原始 JSON 入口。
 *
 * @param arguments 参数字段
 * @param argumentText 参数不是 JSON 对象时的兜底文本
 * @param result 结果字段
 * @param resultText 结果不是 JSON 对象时的兜底文本
 * @param error 错误信息，成功步骤为 null
 * @author Joker.X
 */
internal data class ProcessStepSummary(
    val arguments: List<ProcessStepField> = emptyList(),
    val argumentText: String? = null,
    val result: List<ProcessStepField> = emptyList(),
    val resultText: String? = null,
    val error: ProcessStepError? = null,
)

/**
 * 把工具参数与结果整理成过程弹层可读的结构。
 *
 * 规则：
 * - 只展示 JSON 对象的键值对，优先展示结果中的错误码、错误说明、数量、包名等关键字段；
 * - 布尔、数字原样展示，字符串截断到 [MAX_VALUE_CHARS]，数组与嵌套对象折叠为数量；
 * - 最多展示 [MAX_FIELDS] 行，避免一步占满整屏；
 * - 失败结果提取错误码与说明，独立于字段行展示。
 *
 * @author Joker.X
 */
internal object ProcessStepSummaryFormatter {

    /**
     * 整理步骤数据。
     *
     * @param arguments 工具参数原文
     * @param result 工具结果原文
     * @param success 工具是否成功，未知时为 null
     * @return 结构化展示数据
     * @author Joker.X
     */
    fun format(arguments: String?, result: String?, success: Boolean?): ProcessStepSummary {
        val argumentsJson = parseObject(arguments)
        val resultJson = parseObject(result)
        val error = if (success == false) extractError(resultJson, result) else null
        val resultFields = if (resultJson != null) {
            fieldsOf(resultJson, RESULT_KEY_ORDER, skipKeys = ERROR_KEYS + "ok")
        } else {
            lenientFields(result, skipKeys = ERROR_KEYS + "ok")
        }
        val argumentFields = if (argumentsJson != null) {
            fieldsOf(argumentsJson, ARGUMENT_KEY_ORDER, skipKeys = setOf("ok"))
        } else {
            lenientFields(arguments, skipKeys = setOf("ok"))
        }
        // 被截断的 JSON 不再作为正文兜底：结构化字段全部被过滤时只保留原始数据。
        return ProcessStepSummary(
            arguments = argumentFields,
            argumentText = if (argumentFields.isEmpty()) plainTextOf(arguments) else null,
            result = resultFields,
            resultText = if (resultFields.isEmpty()) plainTextOf(result) else null,
            error = error,
        )
    }

    /**
     * 解析 JSON 对象，非对象或格式错误时返回 null。
     *
     * @param raw 原始文本
     * @return JSON 对象
     * @author Joker.X
     */
    private fun parseObject(raw: String?): JsonObject? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        return runCatching {
            Json.parseToJsonElement(text) as? JsonObject
        }.getOrNull()
    }

    /**
     * 把对象拆成字段行。
     *
     * @param json JSON 对象
     * @param preferred 优先展示的字段顺序
     * @param skipKeys 不进入字段行的键
     * @return 字段行
     * @author Joker.X
     */
    private fun fieldsOf(
        json: JsonObject,
        preferred: List<String>,
        skipKeys: Set<String>,
    ): List<ProcessStepField> {
        val ordered = preferred.mapNotNull { key -> json[key]?.let { value -> key to value } } +
            json.entries
                .filter { entry -> entry.key !in preferred && entry.key !in skipKeys }
                .map { entry -> entry.key to entry.value }
        return ordered
            .asSequence()
            .filter { (key, value) -> key !in skipKeys && value !is JsonNull }
            .mapNotNull { (key, value) ->
                // 只展示已登记中文键名的字段；机器字段与未知字段收进原始数据。
                val label = AiTraceFieldFormatter.fieldLabel(key) ?: return@mapNotNull null
                val text = AiTraceFieldFormatter.formatValue(key, value)
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ProcessStepField(key = label, value = text)
            }
            // 同一中文键只保留第一次出现，避免 url 与 display_url 重复成两行「地址」。
            .distinctBy { field -> field.key }
            .take(MAX_FIELDS)
            .toList()
    }

    /**
     * 提取错误码与错误说明。
     *
     * @param json 结果 JSON，非 JSON 时为 null
     * @param raw 结果原文
     * @return 错误信息；结果未标记失败但没有错误字段时为 null
     * @author Joker.X
     */
    private fun extractError(json: JsonObject?, raw: String?): ProcessStepError? {
        val code = json?.stringValue("code") ?: lenientString(raw, "code")
        val message = json?.stringValue("message")
            ?: json?.stringValue("error")
            ?: lenientString(raw, "message")
            ?: lenientString(raw, "error")
        if (json != null) {
            val ok = (json["ok"] as? JsonPrimitive)?.booleanOrNull
            if (ok != false && code.isNullOrBlank()) return null
        }
        if (code == null && message == null) {
            return ProcessStepError(code = null, message = textOf(raw))
        }
        return ProcessStepError(code = code, message = message)
    }

    /**
     * 从被截断的 JSON 文本中提取字段。
     *
     * 历史结果的摘要列会截断超长 JSON，严格解析会失败；这里按键值对模式提取已完整出现的字段，
     * 让旧数据也能得到结构化展示，而不是退回原始 JSON。
     *
     * @param raw 原始文本
     * @param skipKeys 不进入字段行的键
     * @return 字段行
     * @author Joker.X
     */
    private fun lenientFields(raw: String?, skipKeys: Set<String>): List<ProcessStepField> {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return emptyList()
        return PAIR_PATTERN.findAll(text)
            .mapNotNull { match ->
                val key = match.groupValues[1]
                val value = match.groupValues[3].ifEmpty { match.groupValues[2] }
                if (key in skipKeys) return@mapNotNull null
                val label = AiTraceFieldFormatter.fieldLabel(key) ?: return@mapNotNull null
                val display = truncate(value.trim()).takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                ProcessStepField(key = label, value = display)
            }
            .take(MAX_FIELDS)
            .toList()
    }

    /**
     * 从被截断的 JSON 文本中提取字符串字段。
     *
     * @param raw 原始文本
     * @param key 键名
     * @return 字段值，缺失时为 null
     * @author Joker.X
     */
    private fun lenientString(raw: String?, key: String): String? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("{")) return null
        val token = "\"" + key + "\""
        val keyIndex = text.indexOf(token)
        if (keyIndex < 0) return null
        val colon = text.indexOf(':', keyIndex + token.length)
        if (colon < 0) return null
        val quote = text.indexOf('"', colon + 1)
        if (quote < 0) return null
        val builder = StringBuilder()
        var index = quote + 1
        while (index < text.length) {
            val character = text[index]
            if (character == '\\' && index + 1 < text.length) {
                builder.append(text[index + 1])
                index += 2
                continue
            }
            if (character == '"') break
            builder.append(character)
            index += 1
        }
        return builder.toString().takeIf { it.isNotBlank() }
    }

    /**
     * 读取字符串字段。
     *
     * @param key 键名
     * @return 字段值，非字符串或为空时为 null
     * @author Joker.X
     */
    private fun JsonObject.stringValue(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return primitive.content.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * 字段值转展示文本。
     *
     * @param value JSON 值
     * @return 截断后的展示文本
     * @author Joker.X
     */
    private fun valueText(value: JsonElement): String = when (value) {
        is JsonPrimitive -> when {
            value.isString -> truncate(value.content)
            else -> value.content
        }

        is JsonArray -> when {
            value.isEmpty() -> "空"
            value.all { item -> item is JsonPrimitive && item !is JsonNull } ->
                truncate(value.joinToString(separator = " · ") { item -> (item as JsonPrimitive).content })
            else -> value.size.toString() + " 项"
        }

        is JsonObject -> value.size.toString() + " 字段"
        JsonNull -> ""
    }

    /**
     * 截断过长字符串。
     *
     * @param text 原始文本
     * @return 截断后的文本
     * @author Joker.X
     */
    private fun truncate(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.length <= MAX_VALUE_CHARS) trimmed else trimmed.take(MAX_VALUE_CHARS) + "…"
    }

    /**
     * 非 JSON 文本的兜底展示。
     *
     * @param raw 原始文本
     * @return 截断后的单行文本
     * @author Joker.X
     */
    private fun textOf(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        return text.takeIf { it.isNotEmpty() }?.let(::truncate)
    }

    /**
     * 非 JSON 文本的兜底展示。
     *
     * JSON 文本即使解析失败也保持结构化展示，不再把原文粘进详情。
     *
     * @param raw 原始文本
     * @return 截断后的单行文本
     * @author Joker.X
     */
    private fun plainTextOf(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.startsWith("{")) return null
        return textOf(text)
    }

    /** 单字段值的最大字符数。 */
    private const val MAX_VALUE_CHARS = 160

    /** 每类信息最多展示的字段数。 */
    private const val MAX_FIELDS = 6

    /** 结果字段的优先顺序。 */
    private val RESULT_KEY_ORDER = listOf(
        "count",
        "package",
        "name",
        "text",
        "value",
        "path",
        "success",
        "data",
    )

    /** 参数字段的优先顺序。 */
    private val ARGUMENT_KEY_ORDER = listOf(
        "query",
        "text",
        "x",
        "y",
        "package",
        "index",
        "name",
        "path",
    )

    /** 错误相关的键，不重复进入字段行。 */
    private val ERROR_KEYS = setOf("code", "message", "error")

    /** 截断 JSON 的键值对匹配：字符串、布尔与数字。 */
    private val PAIR_PATTERN = Regex(
        "\"([A-Za-z0-9_]+)\"\\s*:\\s*(\"((?:[^\"\\\\]|\\\\.)*)\"|true|false|-?\\d+(?:\\.\\d+)?)",
    )
}
