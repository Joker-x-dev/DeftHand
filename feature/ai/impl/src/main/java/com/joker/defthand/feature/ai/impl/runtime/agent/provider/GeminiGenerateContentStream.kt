package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import java.io.InputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * Gemini GenerateContent 与 Vertex AI 流式响应解析。
 *
 * 按 SSE 事件读取 candidates[].content.parts：thought 标记的文本作为思考块下发，普通 text 作为
 * 正文，functionCall 归一化为工具调用；promptFeedback.blockReason、finishReason 与 usageMetadata
 * 分别映射为内容拦截、结束原因与用量。解析完成后把原生部件附加到助手消息上供同一次运行重放。
 */
internal class GeminiGenerateContentStream(
    private val onEvent: (ProviderEvent) -> Unit = {},
    private val callIdPrefix: String = "gemini",
) {

    /** 正文构建器。 */
    private val text = StringBuilder()

    /** 思考内容构建器。 */
    private val thought = StringBuilder()

    /** 归一化后的工具调用。 */
    private val calls = mutableListOf<ToolCallRecord>()

    /** 原生部件快照。 */
    private val rawParts = mutableListOf<JsonObject>()

    /** 用量累积。 */
    private var usage = AgentTokenUsage()

    /** 结束原因。 */
    private var finishReason: String? = null

    /** 提示拦截原因。 */
    private var blockReason: String? = null

    /** 是否已下发正文块开始。 */
    private var textStarted = false

    /** 是否已下发思考块开始。 */
    private var thoughtStarted = false

    /** 正文块序号。 */
    private var nextBlockIndex = 0

    /** 当前正文块序号。 */
    private var textBlockIndex = -1

    /** 当前思考块序号。 */
    private var thoughtBlockIndex = -1

    /**
     * 读取 SSE 响应流。
     *
     * @param stream 响应字节流
     * @param runControl 运行控制入口
     * @return 归一化助手消息
     */
    fun read(stream: InputStream, runControl: AgentRunControl): JsonObject {
        readProviderSse(stream, runControl) { _, data -> accept(data) }
        return finish()
    }

    /**
     * 处理单个 SSE 数据帧。
     *
     * @param data 事件 JSON 文本
     * @return 是否继续读取
     */
    private fun accept(data: String): Boolean {
        val trimmed = data.trim()
        if (trimmed == "[DONE]") return false
        if (trimmed.isEmpty()) return true
        val chunk = runCatching { Json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            ?: throw AgentModelFailure("GEMINI_STREAM_INVALID", false, "Gemini 流式响应格式无效。")
        (chunk["error"] as? JsonObject)?.let { error ->
            throw AgentModelFailure("GEMINI_STREAM_ERROR", false, error["message"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: "Gemini 流式响应失败。")
        }
        (chunk["usageMetadata"] as? JsonObject)?.let(::mergeUsage)
        ((chunk["promptFeedback"] as? JsonObject)?.get("blockReason") as? JsonPrimitive)?.contentOrNull
            ?.takeIf { it.isNotBlank() }?.let { blockReason = it }
        val candidate = ((chunk["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject) ?: return true
        (candidate["finishReason"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { finishReason = it }
        val parts = ((candidate["content"] as? JsonObject)?.get("parts") as? JsonArray) ?: return true
        parts.forEach { element ->
            val part = element as? JsonObject ?: return@forEach
            processPart(part)
        }
        return true
    }

    /**
     * 处理单个候选内容部件。
     *
     * @param part 内容部件
     */
    private fun processPart(part: JsonObject) {
        rawParts += part
        val functionCall = part["functionCall"] as? JsonObject
        if (part.containsKey("functionCall") && functionCall == null) {
            throw AgentModelFailure("GEMINI_INVALID_TOOL_CALL", false, "Gemini 工具调用格式无效。")
        }
        val isThought = (part["thought"] as? JsonPrimitive)?.contentOrNull == "true"
        val value = (part["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (functionCall != null) {
            closeText()
            closeThought()
            val name = (functionCall["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: throw AgentModelFailure("GEMINI_INVALID_TOOL_CALL", false, "Gemini 工具调用缺少名称。")
            val args = functionCall["args"] as? JsonObject ?: JsonObject(emptyMap())
            val id = "$callIdPrefix" + "-" + calls.size
            val index = nextBlockIndex++
            calls += ToolCallRecord(id, name, args.toString())
            onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TOOL_CALL, index, id, name))
            onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TOOL_CALL, index, args.toString()))
            onEvent(ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.TOOL_CALL, index, id, name, args.toString()))
        } else if (isThought) {
            if (value.isNotEmpty()) {
                closeText()
                if (!thoughtStarted) {
                    thoughtStarted = true
                    thoughtBlockIndex = nextBlockIndex++
                    onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.THINKING, thoughtBlockIndex))
                }
                thought.append(value)
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.THINKING, thoughtBlockIndex, value))
            }
        } else if (part.containsKey("text") && value.isNotEmpty()) {
            closeThought()
            if (!textStarted) {
                textStarted = true
                textBlockIndex = nextBlockIndex++
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, textBlockIndex))
            }
            text.append(value)
            onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, textBlockIndex, value))
        }
    }

    /** 结束正文块。 */
    private fun closeText() {
        if (!textStarted || textBlockIndex < 0) return
        onEvent(ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.TEXT, textBlockIndex, content = text.toString()))
        textStarted = false
    }

    /** 结束思考块。 */
    private fun closeThought() {
        if (!thoughtStarted || thoughtBlockIndex < 0) return
        onEvent(ProviderEvent.BlockEnd(AgentEvent.AssistantBlockKind.THINKING, thoughtBlockIndex, content = thought.toString()))
        thoughtStarted = false
    }

    /**
     * 完成解析并构造归一化助手消息。
     *
     * @return 助手消息
     */
    private fun finish(): JsonObject {
        closeText()
        closeThought()
        if (!usage.isEmpty) onEvent(ProviderEvent.Usage(usage))
        val reason = finishReason
        if (blockReason != null || reason in setOf("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII")) {
            throw AgentModelFailure("CONTENT_FILTER", false, "Gemini 拦截了本次请求或回复。")
        }
        if (reason == null || reason == "FINISH_REASON_UNSPECIFIED") {
            throw AgentModelFailure.incompleteStream("Gemini 响应提前结束，未收到完整终态。")
        }
        if (reason == "MAX_TOKENS" || reason == "CONTINUATION") {
            throw AgentModelFailure("MODEL_OUTPUT_LIMIT", false, "Gemini 达到单次输出上限，回复未完成。")
        }
        if (reason !in setOf("STOP", "TOOL_CALLS")) {
            throw AgentModelFailure("GEMINI_STREAM_INVALID", false, "Gemini 流式响应格式无效。")
        }
        val toolCalls = buildJsonArray {
            calls.forEach { call ->
                add(buildJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    put("function", buildJsonObject {
                        put("name", call.name)
                        put("arguments", call.argumentsJson)
                    })
                })
            }
        }
        val normalized = buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", text.toString())
            if (thought.isNotEmpty()) put("reasoning_content", thought.toString())
            if (calls.isNotEmpty()) put("tool_calls", toolCalls)
            put("finish_reason", if (calls.isNotEmpty()) "tool_calls" else "stop")
            if (!usage.isEmpty) {
                put("usage", buildJsonObject {
                    usage.inputTokens?.let { put("prompt_tokens", it) }
                    usage.outputTokens?.let { put("completion_tokens", it) }
                    usage.contextTokens?.let { put("total_tokens", it) }
                })
            }
        }
        return if (rawParts.isEmpty()) normalized else {
            ProviderEphemeralState.attachGeminiGenerateParts(normalized, JsonArray(rawParts.toList()))
        }
    }

    /**
     * 合并用量元数据。
     *
     * @param raw usageMetadata 对象
     */
    private fun mergeUsage(raw: JsonObject) {
        fun token(key: String, previous: Int?): Int? =
            (raw[key] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 } ?: previous
        val candidate = token("candidatesTokenCount", null)
        val thoughts = token("thoughtsTokenCount", usage.reasoningTokens)
        val output = when {
            candidate != null && thoughts != null -> candidate + thoughts
            candidate != null -> candidate
            thoughts != null -> thoughts
            else -> usage.outputTokens
        }
        usage = AgentTokenUsage(
            contextTokens = token("totalTokenCount", usage.contextTokens),
            inputTokens = token("promptTokenCount", usage.inputTokens),
            outputTokens = output,
            reasoningTokens = thoughts,
            cachedTokens = token("cachedContentTokenCount", usage.cachedTokens),
        )
    }

    /**
     * 工具调用记录。
     *
     * @property id 调用标识
     * @property name 工具名
     * @property argumentsJson 参数 JSON
     */
    private data class ToolCallRecord(val id: String, val name: String, val argumentsJson: String)
}
