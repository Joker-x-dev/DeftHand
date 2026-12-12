package com.joker.defthand.feature.ai.impl.runtime.inference

import com.joker.defthand.feature.ai.api.model.CloudModel
import com.joker.defthand.feature.ai.api.runtime.AiUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/** 从思考内容中抢救动作 JSON 的匹配式。 */
internal val ACTION_JSON_REGEX = Regex("""\{[^{}]*"action"[^{}]*\}""")

/**
 * 云端推理响应的流式解析。
 *
 * 按协议把单行 SSE 数据换算为正文与思考增量，并在非流式兜底路径解析完整响应体；
 * 数据块不含用量时返回 null，由调用方保留上一次上报值。
 *
 * 解析失败不抛异常，只返回空增量或空结果，避免单行脏数据中断整条响应流。
 *
 * @param json 请求序列化配置
 * @author Joker.X
 */
internal class RemoteLlmStreamParser(
    private val json: Json,
) {

    /**
     * 从一行 SSE 数据中提取 Token 用量。
     *
     * 各协议字段名不同：OpenAI 兼容用 prompt/completion_tokens，Anthropic 用
     * input/output_tokens，Gemini 用 promptTokenCount/candidatesTokenCount。
     * 数据块不含用量时返回 null，由调用方保留上一次的值。
     *
     * @param protocol 接口协议
     * @param data 数据行内容
     * @return 用量，未上报时为空
     * @author Joker.X
     */
    internal fun extractUsage(protocol: String, data: String): AiUsage? = runCatching {
        val root = json.parseToJsonElement(data).jsonObject
        when (protocol) {
            CloudModel.FORMAT_ANTHROPIC -> {
                val usage = root["usage"]?.jsonObject ?: return@runCatching null
                AiUsage(
                    inputTokens = usage["input_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
                    outputTokens = usage["output_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
                    cachedTokens = usage["cache_read_input_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            }

            CloudModel.FORMAT_GEMINI -> {
                val usage = root["usageMetadata"]?.jsonObject ?: return@runCatching null
                AiUsage(
                    inputTokens = usage["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    outputTokens = usage["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    cachedTokens = usage["cachedContentTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            }

            else -> {
                val usage = root["usage"]?.jsonObject ?: return@runCatching null
                val prompt = usage["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: 0
                val cached = usage["prompt_tokens_details"]?.jsonObject
                    ?.get("cached_tokens")?.jsonPrimitive?.intOrNull ?: 0
                AiUsage(
                    inputTokens = prompt,
                    outputTokens = usage["completion_tokens"]?.jsonPrimitive?.intOrNull ?: 0,
                    cachedTokens = cached,
                )
            }
        }
    }.getOrNull()

    /**
     * 提取 OpenAI 兼容增量。
     *
     * @param data 数据行
     * @return 正文与思考增量
     * @author Joker.X
     */
    internal fun extractOpenAiDelta(data: String): Pair<String?, String?> {
        val chunk = runCatching {
            json.decodeFromString(StreamChunk.serializer(), data)
        }.getOrNull()
        val choice = chunk?.choices?.firstOrNull()
        // 思考字段有两种写法：标准的 reasoning_content，以及聚合服务常见的 reasoning
        val think = choice?.delta?.reasoningContent ?: choice?.delta?.reasoning
        return (choice?.delta?.content ?: choice?.message?.content) to think
    }

    /**
     * 提取 Anthropic 增量。
     *
     * @param data 数据行
     * @return 正文增量与 null（Anthropic 的思考单独成块，忽略）
     * @author Joker.X
     */
    internal fun extractAnthropicDelta(data: String): Pair<String?, String?> {
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null to null
        val type = obj["type"]?.jsonPrimitive?.contentOrNull
        val text = when (type) {
            "content_block_delta" -> obj["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            "content_block_start" -> obj["content_block"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            else -> null
        }
        return text to null
    }

    /**
     * 提取 Gemini 正文。
     *
     * @param data 数据行
     * @return 正文，无内容时为 null
     * @author Joker.X
     */
    internal fun extractGeminiText(data: String): String? {
        val obj = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        return obj.geminiText()
    }

    /**
     * 解析非流式响应体。
     *
     * @param text 响应正文
     * @param protocol 接口协议
     * @return 单次请求结果
     * @author Joker.X
     */
    internal fun parseBody(text: String, protocol: String): RemoteLlmOutcome = when (protocol) {
        CloudModel.FORMAT_ANTHROPIC -> parseAnthropicBody(text)
        CloudModel.FORMAT_GEMINI -> parseGeminiBody(text)
        else -> parseOpenAiBody(text)
    }

    /**
     * 解析 OpenAI 兼容非流式响应体。
     *
     * @param text 响应正文
     * @return 单次请求结果
     * @author Joker.X
     */
    internal fun parseOpenAiBody(text: String): RemoteLlmOutcome {
        val message = runCatching {
            json.decodeFromString(ChatResponse.serializer(), text).choices.firstOrNull()?.message
        }.getOrNull()
        val content = message?.content
        if (!content.isNullOrBlank()) return RemoteLlmOutcome.Ok(content)
        val reasoning = message?.reasoningContent.orEmpty()
        val salvaged = ACTION_JSON_REGEX.find(reasoning)?.value
        return when {
            salvaged != null -> RemoteLlmOutcome.Ok(salvaged)
            reasoning.isNotBlank() -> RemoteLlmOutcome.Empty(
                "模型只返回了思考内容，最终输出为空：请调大输出长度或更换非思考模型"
            )

            else -> RemoteLlmOutcome.Empty("模型返回内容为空：${text.take(120)}")
        }
    }

    /**
     * 解析 Anthropic Messages 非流式响应体。
     *
     * @param text 响应正文
     * @return 单次请求结果
     * @author Joker.X
     */
    internal fun parseAnthropicBody(text: String): RemoteLlmOutcome {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val content = obj?.get("content")?.jsonArray?.mapNotNull { block ->
            block.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }?.joinToString("")
        if (!content.isNullOrBlank()) return RemoteLlmOutcome.Ok(content)
        return RemoteLlmOutcome.Empty("模型返回内容为空：${text.take(120)}")
    }

    /**
     * 解析 Gemini generateContent 非流式响应体。
     *
     * @param text 响应正文
     * @return 单次请求结果
     * @author Joker.X
     */
    internal fun parseGeminiBody(text: String): RemoteLlmOutcome {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val content = obj?.geminiText()
        if (!content.isNullOrBlank()) return RemoteLlmOutcome.Ok(content)
        return RemoteLlmOutcome.Empty("模型返回内容为空：${text.take(120)}")
    }

    /**
     * 从 Gemini 响应中提取全部候选正文。
     *
     * @return 拼接后的正文，无内容时为 null
     * @author Joker.X
     */
    internal fun JsonObject.geminiText(): String? {
        val candidates = this["candidates"]?.jsonArray ?: return null
        val builder = StringBuilder()
        candidates.forEach { candidate ->
            val parts = candidate.jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray ?: return@forEach
            parts.forEach { part ->
                part.jsonObject["text"]?.jsonPrimitive?.contentOrNull?.let { builder.append(it) }
            }
        }
        return builder.toString().ifBlank { null }
    }

}

/**
 * 单次请求结果。
 *
 * 成功结果携带累积正文与最后一次上报的用量；空结果可按配置重试；失败结果只携带说明文本。
 *
 * @author Joker.X
 */
internal sealed interface RemoteLlmOutcome {

    /** 取得有效内容。 */
    data class Ok(val content: String, val usage: AiUsage? = null) : RemoteLlmOutcome

    /** 内容为空，可重试。 */
    data class Empty(val detail: String) : RemoteLlmOutcome

    /** 请求或解析失败，不可重试。 */
    data class Error(val message: String) : RemoteLlmOutcome
}
