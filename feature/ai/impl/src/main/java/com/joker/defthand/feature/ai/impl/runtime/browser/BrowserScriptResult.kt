package com.joker.defthand.feature.ai.impl.runtime.browser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 网页脚本返回值解析。
 *
 * 注入脚本统一返回 {ok, value} 信封，失败时携带 error 文本；本对象把信封转换为结构化对象，
 * 并把脚本错误转成面向模型的说明，网页文本本身不进入失败说明。
 *
 * @author Joker.X
 */
internal object BrowserScriptResult {

    /** 解析用 JSON 实例。 */
    private val json = Json { isLenient = true }

    /**
     * 解析脚本信封。
     *
     * @param raw evaluateJavascript 原始返回值
     * @return 脚本返回值对象，无返回值时为空对象
     * @throws BrowserFailure 返回值非法或脚本报告失败时
     * @author Joker.X
     */
    fun decode(raw: String): JsonObject {
        val outer = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: throw BrowserFailure("BROWSER_SCRIPT_FAILED", "网页没有返回可读结果")
        val text = when (outer) {
            is JsonPrimitive -> outer.content
            else -> outer.toString()
        }
        val envelope = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: throw BrowserFailure("BROWSER_SCRIPT_FAILED", "网页结果格式无效")
        val ok = (envelope["ok"] as? JsonPrimitive)?.content?.toBoolean() ?: false
        if (!ok) {
            val error = (envelope["error"] as? JsonPrimitive)?.content.orEmpty()
            throw BrowserFailure("BROWSER_SCRIPT_FAILED", failureMessage(error))
        }
        return when (val value = envelope["value"]) {
            null, is JsonNull -> JsonObject(emptyMap())
            is JsonObject -> value
            is JsonArray -> JsonObject(mapOf("items" to value))
            else -> JsonObject(mapOf("value" to value))
        }
    }

    /**
     * 把脚本错误映射为面向模型的说明。
     *
     * @param code 脚本错误文本
     * @return 失败说明
     * @author Joker.X
     */
    fun failureMessage(code: String): String = when {
        code.contains("TARGET_NOT_FOUND") -> "页面上没有找到目标元素"
        code.contains("TARGET_NOT_VISIBLE") || code.contains("TARGET_OCCLUDED") -> "目标元素不可见或被遮挡"
        code.contains("TARGET_DISABLED") -> "目标元素当前不可操作"
        code.contains("TARGET_NOT_EDITABLE") -> "目标元素不可输入文本"
        code.contains("not a valid selector", ignoreCase = true) -> "CSS selector 无效"
        else -> "网页元素操作失败"
    }
}
