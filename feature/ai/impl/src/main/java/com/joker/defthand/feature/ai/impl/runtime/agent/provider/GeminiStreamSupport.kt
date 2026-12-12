package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_SUGGESTION_BYTES
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini Interactions 流式解析的校验与文本工具。
 *
 * 统一收敛格式错误上报、必填字段读取、步骤类型与签名校验、搜索结果与建议容量校验，
 * 以及正文引用渲染与纯文本拼接；解析器与步骤累积器共享同一套判定。
 *
 * @author Joker.X
 */
internal object GeminiStreamSupport {

    /**
     * 校验搜索结果。
     *
     * @param state 搜索结果步骤
     * @author Joker.X
     */
    internal fun validateSearchResults(state: StepState) {
        state.results.forEach { element ->
            val result = element as? JsonObject ?: malformed()
            if ("search_suggestions" in result) {
                val html = string(result, "search_suggestions", allowEmpty = true)
                if (html.isNotBlank() && !isValidSuggestionHtml(html)) {
                    malformed("GEMINI_SEARCH_SUGGESTIONS_LIMIT")
                }
            }
        }
    }

    /**
     * 校验签名字段类型。
     *
     * @param value 携带签名的对象
     * @author Joker.X
     */
    internal fun validateSignature(value: JsonObject) {
        if ("signature" in value) string(value, "signature", allowEmpty = true)
    }

    /**
     * 校验文本内容部件。
     *
     * @param items 内容部件数组
     * @author Joker.X
     */
    internal fun validateTextContents(items: JsonArray) {
        items.forEach { element ->
            val item = element as? JsonObject ?: malformed()
            if (string(item, "type") != "text") malformed("GEMINI_UNSUPPORTED_OUTPUT")
            string(item, "text", allowEmpty = true)
        }
    }

    /**
     * 判断搜索建议内容是否在容量限制内。
     *
     * @param html 建议内容
     * @return 在限制内时为 true
     * @author Joker.X
     */
    internal fun isValidSuggestionHtml(html: String): Boolean =
        html.length <= MAX_SUGGESTION_BYTES &&
            html.toByteArray(Charsets.UTF_8).size <= MAX_SUGGESTION_BYTES

    /**
     * 拼接带引用标注的正文。
     *
     * @param state 正文步骤
     * @return 已渲染引用标注的正文
     * @author Joker.X
     */
    internal fun formattedText(state: StepState): String = state.parts.joinToString("") { part ->
        ProviderCitationFormatter.applyByteOffsets(
            part.text.toString(),
            JsonArray(part.annotations),
        )
    }

    /**
     * 拼接纯文本。
     *
     * @param state 正文或思考步骤
     * @return 纯文本
     * @author Joker.X
     */
    internal fun plainText(state: StepState): String =
        state.parts.joinToString("") { it.text.toString() }

    /**
     * 读取事件中的步骤序号。
     *
     * @param event 事件对象
     * @return 步骤序号
     * @author Joker.X
     */
    internal fun index(event: JsonObject): Int =
        event.intValue("index")?.takeIf { it >= 0 } ?: malformed()

    /**
     * 校验步骤类型。
     *
     * @param state 步骤状态
     * @param type 期望的步骤类型
     * @author Joker.X
     */
    internal fun requireType(state: StepState, type: String) {
        if (state.type != type) malformed()
    }

    /**
     * 读取必填字符串字段。
     *
     * @param value 对象
     * @param key 字段名
     * @param allowEmpty 是否允许空字符串
     * @return 字段文本
     * @author Joker.X
     */
    internal fun string(value: JsonObject, key: String, allowEmpty: Boolean = false): String {
        val primitive = value[key] as? JsonPrimitive
        if (primitive == null || !primitive.isString) malformed()
        val text = primitive.content
        if (!allowEmpty && text.isBlank()) malformed()
        return text
    }

    /**
     * 解析 JSON 对象。
     *
     * @param value JSON 文本
     * @return 解析后的对象
     * @author Joker.X
     */
    internal fun parseObject(value: String): JsonObject = runCatching {
        Json.parseToJsonElement(value).jsonObject
    }.getOrElse {
        malformed()
    }

    /**
     * 报告格式无效。
     *
     * @param code 失败原因码
     * @return 不会返回
     * @throws AgentModelFailure 始终抛出
     * @author Joker.X
     */
    internal fun malformed(code: String = "GEMINI_STREAM_INVALID"): Nothing =
        throw AgentModelFailure(
            code,
            false,
            when (code) {
                "GEMINI_UNSUPPORTED_OUTPUT" -> "Gemini 返回了当前不支持的输出类型。"
                "GEMINI_SEARCH_SUGGESTIONS_LIMIT" -> "Gemini 搜索建议超过展示容量限制。"
                else -> "Gemini 流式响应格式无效或超过容量限制。"
            },
        )
}
