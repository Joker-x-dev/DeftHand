package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 服务端参数诊断投影。
 *
 * 仅投影协议枚举与已知字段位置，不承载失败分类或重试策略；服务端返回的 message 与 description
 * 可能回显请求内容，因此不进入诊断文本。
 *
 * @author Joker.X
 */
internal object ProviderParameterDiagnostics {

    /**
     * 生成参数诊断说明。
     *
     * @param error 服务端错误对象
     * @return 诊断说明，无法提取有效信息时为 null
     * @author Joker.X
     */
    fun describe(error: JsonObject?): String? {
        if (error == null) return null
        val codes = listOf("status", "code", "type")
            .map { error.stringValue(it).orEmpty() }
            .filter { it in PARAMETER_ERROR_CODES }
            .distinct()
        val fields = linkedSetOf<String>()
        safeParameterPath(error.stringValue("param").orEmpty())?.let(fields::add)
        val details = error.arrayValue("details")
        if (details != null) {
            for (element in details) {
                val violations = (element as? JsonObject)?.arrayValue("fieldViolations") ?: continue
                for (violation in violations) {
                    val field = (violation as? JsonObject)?.stringValue("field")
                    safeParameterPath(field.orEmpty())?.let(fields::add)
                    if (fields.size >= MAX_FIELDS) break
                }
                if (fields.size >= MAX_FIELDS) break
            }
        }
        return (codes.take(1) + fields.take(MAX_FIELDS).map { "字段 $it" })
            .joinToString("；")
            .ifEmpty { null }
    }

    /**
     * 过滤并裁剪字段路径。
     *
     * @param raw 服务端返回的字段路径
     * @return 仅含已知字段名的安全路径，无法识别时为 null
     * @author Joker.X
     */
    private fun safeParameterPath(raw: String): String? {
        if (raw.length > MAX_PATH_CHARS || !PARAMETER_PATH.matches(raw)) return null
        val segments = raw.split('.')
        if (segments.first().substringBefore('[') !in REQUEST_PARAMETER_ROOTS) return null
        return segments.joinToString(".") { segment ->
            if (segment.substringBefore('[') in PUBLIC_PARAMETER_NAMES) segment else CUSTOM_FIELD_PLACEHOLDER
        }
    }

    /** 诊断最多展示的字段数。 */
    private const val MAX_FIELDS = 3

    /** 字段路径最大长度。 */
    private const val MAX_PATH_CHARS = 192

    /** 无法识别字段名的占位文本。 */
    private const val CUSTOM_FIELD_PLACEHOLDER = "<自定义字段>"

    /** 可投影为诊断信息的状态码与错误类型。 */
    private val PARAMETER_ERROR_CODES = setOf(
        "INVALID_ARGUMENT", "FAILED_PRECONDITION", "invalid_request", "invalid_argument",
        "invalid_request_error", "unsupported_parameter", "model_not_found",
    )

    /** 请求体顶层字段名。 */
    private val REQUEST_PARAMETER_ROOTS = setOf(
        "model", "input", "system_instruction", "tools", "generation_config", "response_format",
        "stream", "store", "previous_interaction_id", "background", "safety_settings", "service_tier",
    )

    /** 可以原样展示的字段名。 */
    private val PUBLIC_PARAMETER_NAMES = REQUEST_PARAMETER_ROOTS + setOf(
        "content", "type", "role", "name", "description", "parameters", "properties", "items",
        "required", "additionalProperties", "oneOf", "anyOf", "allOf", "enum", "const", "format",
        "minimum", "maximum", "minItems", "maxItems", "minLength", "maxLength", "pattern",
        "thinking_level", "thinking_summaries", "tool_choice", "max_output_tokens", "temperature", "top_p",
        "text", "data", "uri", "mime_type", "schema", "arguments", "result", "call_id", "signature",
    )

    /** 字段路径语法。 */
    private val PARAMETER_PATH =
        Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\[[0-9]{1,6}\\])?(?:\\.[A-Za-z_][A-Za-z0-9_]*(?:\\[[0-9]{1,6}\\])?)*")
}
