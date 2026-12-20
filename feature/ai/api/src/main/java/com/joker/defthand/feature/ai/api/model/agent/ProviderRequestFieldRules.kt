package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 自定义请求体 JSON 的校验与编解码。
 *
 * 表单草稿与协议层共用同一套保留字段定义，防止自定义字段覆盖协议控制项。空文本视为未设置；
 * 非空文本必须是 JSON 对象，顶层字段按声明顺序无损来回转换。
 */
object ProviderCustomBodyCodec {

    /** 自定义请求体最大字节数。 */
    const val MAX_JSON_BYTES = 16 * 1024

    /** 决定协议正确性与上下文边界的顶层保留字段。 */
    private val PROTECTED_KEYS: Set<String> = setOf(
        "model", "stream", "messages", "input", "contents", "instructions", "system",
        "system_instruction", "systemInstruction", "tools", "tool_choice", "toolConfig", "tool_config",
        "store", "previous_response_id", "previous_interaction_id", "stream_options",
    )

    /** 思考相关字段：自定义这些字段时需要提示与当前思考开关的关系。 */
    private val THINKING_KEYS: Set<String> = setOf(
        "thinking", "thinking_budget", "thinking_level", "thinking_summaries", "reasoning",
        "reasoning_effort", "reasoning_budget", "reasoning_max_tokens", "enable_thinking",
    )

    /** 格式化配置：两空格缩进。 */
    @OptIn(ExperimentalSerializationApi::class)
    private val pretty = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    /** 校验结果。 */
    sealed interface ParseResult {
        /** 合法对象。 */
        data class Valid(val entries: List<ProviderCustomBody>, val hasThinkingKeys: Boolean) : ParseResult

        /** 校验失败。 */
        data class Invalid(val error: CustomBodyValidationError) : ParseResult
    }

    /** 校验错误分类。 */
    sealed interface CustomBodyValidationError {
        /** 超过字节上限。 */
        data object TooLarge : CustomBodyValidationError
        /** 不是合法 JSON。 */
        data object InvalidJson : CustomBodyValidationError
        /** 顶层不是对象。 */
        data object NotJsonObject : CustomBodyValidationError
        /** 存在空白键。 */
        data object BlankKey : CustomBodyValidationError
        /** 使用了协议保留键。 */
        data class ProtectedKey(val key: String) : CustomBodyValidationError
    }

    /**
     * 判断顶层键是否受保护。
     *
     * @param key 字段名
     * @return 空白或保留字段时为 true
     */
    fun isProtected(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.isEmpty() || trimmed in PROTECTED_KEYS
    }

    /**
     * 判断键是否影响思考配置。
     *
     * @param key 字段名
     * @return 影响思考配置时为 true
     */
    fun isThinkingKey(key: String): Boolean =
        key.trim().lowercase().replace('-', '_') in THINKING_KEYS

    /**
     * 过滤受保护字段。
     *
     * @param entries 字段列表
     * @return 可写入请求的字段
     */
    fun sanitize(entries: List<ProviderCustomBody>): List<ProviderCustomBody> =
        entries.filterNot { isProtected(it.key) }

    /**
     * 解析 JSON 文本。
     *
     * @param raw 文本
     * @return 解析结果
     */
    fun parseJsonObject(raw: String): ParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParseResult.Valid(emptyList(), hasThinkingKeys = false)
        if (trimmed.toByteArray(Charsets.UTF_8).size > MAX_JSON_BYTES) {
            return ParseResult.Invalid(CustomBodyValidationError.TooLarge)
        }
        val parsed = try {
            Json.parseToJsonElement(trimmed)
        } catch (_: Exception) {
            return ParseResult.Invalid(CustomBodyValidationError.InvalidJson)
        }
        val root = parsed as? JsonObject ?: return ParseResult.Invalid(CustomBodyValidationError.NotJsonObject)
        val entries = mutableListOf<ProviderCustomBody>()
        for ((key, value) in root) {
            if (key.isBlank()) return ParseResult.Invalid(CustomBodyValidationError.BlankKey)
            if (isProtected(key)) return ParseResult.Invalid(CustomBodyValidationError.ProtectedKey(key.trim()))
            entries += ProviderCustomBody(key = key, value = value)
        }
        return ParseResult.Valid(entries, containsThinkingKeys(entries))
    }

    /**
     * 字段列表格式化为 JSON 文本。
     *
     * @param entries 字段列表
     * @return JSON 文本，空列表为空字符串
     */
    fun formatJsonObject(entries: List<ProviderCustomBody>): String {
        if (entries.isEmpty()) return ""
        val map = linkedMapOf<String, JsonElement>()
        entries.forEach { map[it.key] = it.value }
        return pretty.encodeToString(JsonObject.serializer(), JsonObject(map))
    }

    /**
     * 判断字段是否包含思考相关键。
     *
     * @param entries 字段列表
     * @return 顶层或嵌套包含时为 true
     */
    fun containsThinkingKeys(entries: List<ProviderCustomBody>): Boolean =
        entries.any { entry -> isThinkingKey(entry.key) || entry.value.containsThinkingKey() }

    /**
     * 递归判断元素是否包含思考相关键。
     *
     * @return 包含时为 true
     */
    private fun JsonElement.containsThinkingKey(): Boolean = when (this) {
        is JsonObject -> entries.any { (key, value) -> isThinkingKey(key) || value.containsThinkingKey() }
        is JsonArray -> any { it.containsThinkingKey() }
        else -> false
    }
}

/**
 * 自定义请求头规则。
 *
 * 过滤会破坏 HTTP 协议或由框架统一管理的名称，并为表单提供与网络层一致的校验。
 */
object ProviderHeaderRules {

    /** 禁止用户设置的名称，全部小写。 */
    private val FORBIDDEN_NAMES: Set<String> = setOf(
        "host", "content-length", "connection", "transfer-encoding", "content-encoding",
        "accept-encoding", "expect", "keep-alive", "proxy-connection", "upgrade",
        "authorization", "x-api-key", "x-goog-api-key",
    )

    /** 日志中需要脱敏的名称。 */
    private val SENSITIVE_NAMES: Set<String> = setOf("authorization", "x-api-key", "x-goog-api-key", "api-key")

    /** 合法 HTTP 字段名格式。 */
    private val HEADER_NAME_PATTERN = Regex("[!#\\x24%&'*+.^_`|~0-9A-Za-z-]+")

    /**
     * 判断名称是否被禁止或由系统管理。
     *
     * @param name 请求头名称
     * @return 禁止时为 true
     */
    fun isForbidden(name: String): Boolean {
        val normalized = name.trim().lowercase()
        return normalized.isBlank() || normalized in FORBIDDEN_NAMES
    }

    /**
     * 过滤非法请求头。
     *
     * @param headers 用户声明
     * @return 仅含可安全设置的部分
     */
    fun sanitize(headers: List<ProviderCustomHeader>): List<ProviderCustomHeader> =
        headers.filterNot { isForbidden(it.name) }

    /**
     * 校验用户请求头。
     *
     * @param headers 用户声明
     * @return 首个失败说明，全部合法时为 null
     */
    fun validationError(headers: List<ProviderCustomHeader>): String? =
        validationErrors(headers.withIndex().associate { it.index to it.value }).firstOrNull()?.message

    /**
     * 请求头单字段错误。
     * @property id 调用方提供的行标识
     * @property isValue 是否对应取值输入框
     * @property message 不包含敏感值的错误文案
     */
    data class HeaderError(val id: Int, val isValue: Boolean, val message: String)

    /**
     * 按传入顺序独立检查名称和取值。
     * @param headers 按行标识索引的请求头
     * @return 所有无效字段及对应的行标识
     */
    fun validationErrors(headers: Map<Int, ProviderCustomHeader>): List<HeaderError> = buildList {
        val names = mutableSetOf<String>()
        headers.entries.forEachIndexed { index, (id, header) ->
            val name = header.name.trim()
            val prefix = "第 " + (index + 1) + " 个请求头"
            val nameIssue = when {
                isForbidden(name) -> "名称为空或由系统管理"
                !name.matches(HEADER_NAME_PATTERN) -> "名称包含无效字符"
                !names.add(name.lowercase()) -> "名称重复（不区分大小写）"
                else -> null
            }
            if (nameIssue != null) add(HeaderError(id, false, prefix + nameIssue))
            if (header.value.any { it != '\t' && it !in ' '..'~' }) {
                add(HeaderError(id, true, prefix + "值只能包含可打印的 ASCII 字符或制表符"))
            }
        }
    }

    /**
     * 生成可写日志的请求头投影。
     *
     * @param headers 用户声明
     * @return 名称与脱敏后的取值
     */
    fun redactForLog(headers: List<ProviderCustomHeader>): List<Pair<String, String>> =
        headers.mapNotNull { header ->
            val nameLower = header.name.trim().lowercase()
            when {
                nameLower in SENSITIVE_NAMES -> header.name to "***"
                isForbidden(nameLower) -> null
                else -> header.name to header.value
            }
        }
}
