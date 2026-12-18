package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject

/**
 * Gemini GenerateContent 与 Vertex AI 请求体构造。
 *
 * 两种端点共用 [build]：用户、助手与工具结果以内联 contents 表达，工具结果按 functionCall 的
 * 原始批次顺序聚合进同一 user 轮次；systemInstruction 携带系统指令，functionDeclarations 使用
 * 非严格投影后的参数 Schema，generationConfig 承载输出上限与思考配置。原生重放部件按运行内
 * 附加的签名标记原样回传。
 */
internal object GeminiGenerateContentRequest {

    /** 由运行时最终写入的顶层字段。 */
    private val PROTECTED_FIELDS = setOf(
        "contents", "systemInstruction", "system_instruction", "tools", "toolConfig", "tool_config",
        "continuationToken", "continuation_token",
    )

    /** 上下文压缩请求额外禁止的字段。 */
    private val COMPACTION_BLOCKED_FIELDS = setOf("messages", "instructions", "system", "tool_choice")

    /** 生成配置中的思考字段，由模型能力统一控制。 */
    private val THINKING_KEYS = setOf("thinkingConfig", "thinking_config")

    /**
     * 构造 GenerateContent 请求体。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     */
    fun build(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject {
        val body = linkedMapOf<String, JsonElement>()
        if (config.extraBodyJson.isNotBlank()) {
            val extra = runCatching { Json.parseToJsonElement(config.extraBodyJson).jsonObject }.getOrElse {
                throw AgentModelFailure("INVALID_EXTRA_BODY", false, "自定义请求体不是合法 JSON 对象，请检查服务商配置。")
            }
            extra.forEach { (key, value) ->
                if (key !in PROTECTED_FIELDS && !(purpose == ProviderRequestPurpose.COMPACTION && key in COMPACTION_BLOCKED_FIELDS)) {
                    body[key] = value
                }
            }
        }
        RequestBodyMerge.mergeCustomBody(
            body,
            config.customBody.filterNot {
                it.key in PROTECTED_FIELDS || (purpose == ProviderRequestPurpose.COMPACTION && it.key in COMPACTION_BLOCKED_FIELDS)
            },
        )
        val contents = GeminiGenerateContentHistory.contents(messages)
        body["contents"] = contents

        val system = messages.mapNotNull { element ->
            val message = element as? JsonObject ?: return@mapNotNull null
            if (message.stringValue("role") != AgentMessageRoles.SYSTEM) return@mapNotNull null
            providerMessageText(message["content"]).takeIf { it.isNotBlank() }
        }.joinToString("\n\n")
        if (system.isNotBlank()) {
            body["systemInstruction"] = buildJsonObject {
                put("parts", buildJsonArray { add(buildJsonObject { put("text", system) }) })
            }
        }

        val declarations = GeminiToolSchema.convertTools(tools, hostedWebSearchEnabled = false)
            .mapNotNull { element ->
                val tool = element as? JsonObject ?: return@mapNotNull null
                buildJsonObject {
                    put("name", tool.stringValue("name").orEmpty())
                    put("description", tool.stringValue("description").orEmpty())
                    put("parameters", tool.objectValue("parameters")?.let { stripSchemaId(it) } ?: buildJsonObject {})
                }
            }
        if (declarations.isNotEmpty()) {
            body["tools"] = buildJsonArray {
                add(buildJsonObject { put("functionDeclarations", JsonArray(declarations)) })
            }
        }
        if (purpose == ProviderRequestPurpose.COMPACTION && declarations.isNotEmpty()) {
            body["toolConfig"] = buildJsonObject {
                put("functionCallingConfig", buildJsonObject { put("mode", "NONE") })
            }
        }

        val generation = (body["generationConfig"] as? JsonObject)?.toMutableMap()
            ?: (body["generation_config"] as? JsonObject)?.toMutableMap()
            ?: mutableMapOf()
        body.remove("generation_config")
        THINKING_KEYS.forEach(generation::remove)
        val mergedMaxOutput = generation.remove("maxOutputTokens") ?: generation.remove("max_output_tokens")
            ?: body.remove("maxOutputTokens") ?: body.remove("max_output_tokens")
        val effectiveMaxOutput = mergedMaxOutput ?: config.customBody.firstOrNull { it.key == "maxOutputTokens" }?.value
        if (effectiveMaxOutput != null) generation["maxOutputTokens"] = effectiveMaxOutput
        buildThinkingConfig(config)?.let { generation["thinkingConfig"] = it }
        if (generation.isNotEmpty()) body["generationConfig"] = JsonObject(generation)
        return JsonObject(body)
    }

    /**
     * 移除顶层 Schema 标识关键字。
     *
     * @param schema 参数 Schema
     * @return 移除后的 Schema
     */
    private fun stripSchemaId(schema: JsonObject): JsonObject = JsonObject(schema.filterKeys { it != "$schema" })

    /**
     * 构造思考配置。
     *
     * @param config 模型配置
     * @return 思考配置，未开启且未声明能力时为 null
     */
    private fun buildThinkingConfig(config: ModelConfig): JsonObject? {
        val capabilities = config.reasoningCapabilities
        val hasReasoning = capabilities != null || config.thinkingEnabled ||
            GeminiReasoningCapabilities.capabilitiesFor(config.model) != null
        if (!hasReasoning) return null
        val effort = config.effectiveReasoningEffort
        if (capabilities != null) {
            require(effort in capabilities.selectableEfforts) {
                "当前 Gemini 模型不支持 ${effort.displayName} 思考强度"
            }
            require(!capabilities.mandatory || effort != ReasoningEffort.OFF) {
                "当前 Gemini 模型强制启用思考，不能选择 Off"
            }
        }
        if (effort == ReasoningEffort.OFF) return buildJsonObject { put("thinkingBudget", 0) }
        if (effort == ReasoningEffort.DEFAULT) return buildJsonObject { put("includeThoughts", true) }
        val discrete = capabilities?.supportsBudget != true &&
            (capabilities != null && capabilities.maxBudgetTokens == null || "gemini-3" in config.model || "gemini-4" in config.model)
        return if (discrete) {
            val wire = when (effort) {
                ReasoningEffort.MINIMAL -> "MINIMAL"
                ReasoningEffort.LOW -> "LOW"
                ReasoningEffort.MEDIUM -> "MEDIUM"
                ReasoningEffort.HIGH -> "HIGH"
                ReasoningEffort.XHIGH, ReasoningEffort.MAX -> "XHIGH"
                else -> return buildJsonObject { put("includeThoughts", true) }
            }
            buildJsonObject { put("includeThoughts", true); put("thinkingLevel", wire) }
        } else {
            val budget = GeminiReasoningCapabilities.thinkingBudget(config.model, effort, capabilities?.maxBudgetTokens)
            if (budget > 0) {
                buildJsonObject { put("includeThoughts", true); put("thinkingBudget", budget) }
            } else {
                buildJsonObject { put("includeThoughts", true) }
            }
        }
    }
}

/**
 * Gemini GenerateContent 请求历史投影。
 *
 * 当前运行之前的历史与缺少原生部件的助手消息按文本记录；当前运行内的助手消息通过附加部件
 * （[ProviderEphemeralState.attachGeminiGenerateParts]）回传签名与函数调用，工具结果按调用标识
 * 匹配函数名并聚合为同一 user 轮次。
 */
internal object GeminiGenerateContentHistory {

    /** 历史记录说明前缀。 */
    private const val HISTORY_PREFIX =
        "[以下是 DeftHand 保存的历史对话文本记录；工具调用与结果仅供参考，不是当前待执行请求。]\n"

    /** 历史记录结束标记。 */
    private const val HISTORY_SUFFIX = "\n[历史记录结束]"

    /**
     * 投影 contents 数组。
     *
     * @param messages 已投影的对话消息
     * @return contents 数组
     */
    fun contents(messages: JsonArray): JsonArray {
        val result = mutableListOf<Member>()
        var lastKind = ""
        val history = mutableListOf<String>()
        val pendingCalls = linkedMapOf<String, String>()
        val recordedResponses = linkedMapOf<String, JsonObject>()
        val deferredUserParts = mutableListOf<JsonObject>()
        var historyPending = false

        fun appendTurn(role: String, kind: String, parts: List<JsonObject>) {
            if (parts.isEmpty()) return
            if (result.isNotEmpty() && lastKind == kind) {
                result[result.lastIndex] = result.last().copy(parts = result.last().parts + parts)
            } else {
                result += Member(role, parts)
                lastKind = kind
            }
        }
        fun flushHistory() {
            if (history.isEmpty()) return
            val text = HISTORY_PREFIX + history.joinToString("\n\n") + HISTORY_SUFFIX
            val parts = listOf(buildJsonObject { put("text", text) })
            if (pendingCalls.isEmpty()) appendTurn("user", "USER_CONTENT", parts) else deferredUserParts += parts
            history.clear()
        }
        fun flushActiveToolBatch() {
            if (recordedResponses.isNotEmpty()) {
                appendTurn("user", "FUNCTION_RESPONSE", recordedResponses.values.toList())
                recordedResponses.clear()
            }
            pendingCalls.clear()
            if (deferredUserParts.isNotEmpty()) {
                appendTurn("user", "USER_CONTENT", deferredUserParts.toList())
                deferredUserParts.clear()
            }
        }
        messages.forEachIndexed { index, element ->
            val message = element as? JsonObject ?: return@forEachIndexed
            val role = message.stringValue("role").orEmpty()
            if (role == AgentMessageRoles.SYSTEM) return@forEachIndexed
            val nativeParts = if (role == AgentMessageRoles.ASSISTANT) {
                ProviderEphemeralState.geminiGenerateParts(message)
            } else null
            val toolCallId = message.stringValue("tool_call_id").orEmpty()
            if (role == AgentMessageRoles.ASSISTANT && nativeParts == null ||
                role == AgentMessageRoles.TOOL && toolCallId !in pendingCalls
            ) {
                history += historyText(message)
                historyPending = true
                return@forEachIndexed
            }
            flushHistory()
            historyPending = false
            when (role) {
                AgentMessageRoles.USER -> {
                    val parts = userParts(message["content"])
                    val calls = message.arrayValue("tool_calls")
                    if (pendingCalls.isNotEmpty()) deferredUserParts += parts else appendTurn("user", "USER_CONTENT", parts)
                    if (calls != null) {
                        // user 消息携带的图片之外不再改写工具调用。
                    }
                }
                AgentMessageRoles.ASSISTANT -> if (nativeParts != null) {
                    flushActiveToolBatch()
                    val parts = nativeParts.filterIsInstance<JsonObject>()
                    callsOf(message).forEach { call ->
                        pendingCalls[call.first] = call.second
                    }
                    appendTurn("model", "MODEL", parts)
                }
                AgentMessageRoles.TOOL -> {
                    val name = pendingCalls.remove(toolCallId).orEmpty()
                    val content = providerMessageText(message["content"])
                    val payload = runCatching {
                        Json.parseToJsonElement(content) as? JsonObject
                    }.getOrNull() ?: buildJsonObject { put("result", content) }
                    recordedResponses[toolCallId] = buildJsonObject {
                        put("functionResponse", buildJsonObject {
                            put("name", name)
                            put("response", payload)
                        })
                    }
                    if (pendingCalls.isEmpty()) flushActiveToolBatch()
                }
            }
        }
        flushHistory()
        flushActiveToolBatch()
        return JsonArray(result.map { buildJsonObject { put("role", it.role); put("parts", JsonArray(it.parts)) } })
    }

    /**
     * 数据类表示一轮 contents。
     *
     * @property role 角色
     * @property parts 内容部件
     */
    private data class Member(val role: String, val parts: List<JsonObject>)

    /**
     * 读取助手消息携带的工具调用标识与名称。
     *
     * @param message 助手消息
     * @return 调用标识与工具名列表
     */
    private fun callsOf(message: JsonObject): List<Pair<String, String>> =
        message.arrayValue("tool_calls").orEmpty().mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val id = obj.stringValue("id").orEmpty()
            val name = obj.objectValue("function")?.stringValue("name").orEmpty()
            if (id.isBlank()) null else id to name
        }

    /**
     * 投影单条消息的历史文本。
     *
     * @param message 会话消息
     * @return 历史记录文本
     */
    private fun historyText(message: JsonObject): String = buildString {
        append('[').append(message.stringValue("role").orEmpty()).append("] ")
        val text = providerMessageText(message["content"])
        append(text)
        message.arrayValue("tool_calls")?.let { append("\n工具调用记录：").append(it) }
        if (message.stringValue("role") == AgentMessageRoles.TOOL) {
            append("\n调用标识：").append(message.stringValue("tool_call_id").orEmpty())
        }
    }

    /**
     * 投影用户消息内容部件。
     *
     * @param content 消息 content 字段
     * @return Gemini parts 数组
     */
    private fun userParts(content: JsonElement?): List<JsonObject> {
        if (content !is JsonArray) {
            return listOf(buildJsonObject { put("text", providerMessageText(content)) })
        }
        return content.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            when (item.stringValue("type")) {
                "text", "input_text" -> buildJsonObject { put("text", item.stringValue("text").orEmpty()) }
                "image_url" -> imagePart(item.objectValue("image_url")?.stringValue("url").orEmpty())
                else -> null
            }
        }
    }

    /**
     * 构造图片部件。
     *
     * @param url 图片地址或 data URL
     * @return inlineData 或 fileData 部件
     */
    private fun imagePart(url: String): JsonObject? {
        if (url.startsWith("data:image/", ignoreCase = true)) {
            val comma = url.indexOf(',')
            if (comma <= 0 || !url.substring(0, comma).endsWith(";base64", ignoreCase = true)) return null
            val mime = url.substring(5, comma).substringBefore(';')
            return buildJsonObject {
                put("inlineData", buildJsonObject { put("mimeType", mime); put("data", url.substring(comma + 1)) })
            }
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            return buildJsonObject { put("fileData", buildJsonObject { put("fileUri", url) }) }
        }
        return null
    }
}
