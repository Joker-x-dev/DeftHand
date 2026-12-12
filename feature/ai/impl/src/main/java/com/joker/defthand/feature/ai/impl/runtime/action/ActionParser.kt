package com.joker.defthand.feature.ai.impl.runtime.action

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 动作解析器。
 *
 * 把模型输出解析为 [AiAction]，兼容纯 JSON、代码块包裹与前后附加说明；
 * 纯文本模型可据此路径产出动作，无需原生工具调用能力。
 *
 * @author Joker.X
 */
object ActionParser {

    /** 解析用序列化配置。 */
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * 解析模型输出。
     *
     * @param content 模型输出文本
     * @return 解析出的动作，无法解析时为 [AiAction.Invalid]
     * @author Joker.X
     */
    fun parse(content: String): AiAction {
        val jsonText = extractJsonObject(content) ?: return AiAction.Invalid(content)
        val obj = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull()
            ?: return AiAction.Invalid(content)
        val name = obj.string("action") ?: return AiAction.Invalid(content)
        return when (name) {
            "tap_element" -> obj.int("index")?.let { AiAction.TapElement(it) }
                ?: AiAction.Invalid(content)

            "tap_point" -> {
                val x = obj.float("x")
                val y = obj.float("y")
                if (x != null && y != null) AiAction.TapPoint(x, y) else AiAction.Invalid(content)
            }

            "swipe" -> {
                val x1 = obj.float("x1")
                val y1 = obj.float("y1")
                val x2 = obj.float("x2")
                val y2 = obj.float("y2")
                if (x1 != null && y1 != null && x2 != null && y2 != null) {
                    AiAction.Swipe(x1, y1, x2, y2, obj.long("duration") ?: 500L)
                } else {
                    AiAction.Invalid(content)
                }
            }

            "input_text" -> obj.string("text")?.let { text -> AiAction.InputText(text, obj.int("index")) }
                ?: AiAction.Invalid(content)

            "back" -> AiAction.Back

            "home" -> AiAction.Home

            "launch_app" -> obj.string("target")?.let { AiAction.LaunchApp(it) }
                ?: AiAction.Invalid(content)

            "click_sequence" -> {
                val array = obj["indices"] as? JsonArray
                val indices = array?.mapNotNull { (it as? JsonPrimitive)?.intOrNull } ?: emptyList()
                if (indices.isNotEmpty()) {
                    AiAction.ClickSequence(indices, obj.long("delay") ?: 100L)
                } else {
                    AiAction.Invalid(content)
                }
            }

            "ask_explorer" -> obj.string("query")?.let { AiAction.AskExplorer(it) }
                ?: AiAction.Invalid(content)

            "wait" -> AiAction.Wait(obj.long("ms") ?: 1000L)

            "task_done" -> AiAction.Done(obj.string("summary").orEmpty())

            "task_failed" -> AiAction.Failed(obj.string("reason").orEmpty())

            else -> AiAction.Invalid(content)
        }
    }

    /**
     * 从文本中提取首个 JSON 对象。
     *
     * 去除代码块围栏后，用括号配平扫描定位第一个完整对象，容忍前后附加说明与字符串内的花括号。
     *
     * @param content 原始文本
     * @return JSON 文本，未找到时为 null
     * @author Joker.X
     */
    private fun extractJsonObject(content: String): String? {
        val cleaned = content
            .replace("```json", " ")
            .replace("```", " ")
            .trim()
        var start = cleaned.indexOf('{')
        while (start >= 0) {
            val end = matchBrace(cleaned, start)
            if (end > start) return cleaned.substring(start, end + 1)
            start = cleaned.indexOf('{', start + 1)
        }
        return null
    }

    /**
     * 从起始左花括号匹配到对应的右花括号。
     *
     * 正确处理字符串字面量与转义，避免字符串内的花括号破坏配平。
     *
     * @param text 文本
     * @param start 左花括号下标
     * @return 右花括号下标，未匹配时为 -1
     * @author Joker.X
     */
    private fun matchBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until text.length) {
            val char = text[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
            } else {
                when (char) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return index
                    }
                }
            }
        }
        return -1
    }

    /** 读取字符串字段。 */
    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    /** 读取整数字段。 */
    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    /** 读取浮点字段。 */
    private fun JsonObject.float(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull

    /** 读取长整数字段，兼容浮点写法。 */
    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.floatOrNull?.toLong() }

    /** 读取长整数，回退浮点。 */
    private val JsonPrimitive.longOrNull: Long?
        get() = contentOrNull?.toLongOrNull()
}