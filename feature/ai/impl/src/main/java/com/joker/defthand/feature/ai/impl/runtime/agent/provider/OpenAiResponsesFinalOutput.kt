package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * OpenAI Responses 终态结果解析。
 *
 * 从终态输出条目还原正文、思考、引用与工具调用；兼容端点缺少终态输出时按本轮增量复原，
 * 并把结束原因与 Token 用量归一化为统一结构。
 *
 * @author Joker.X
 */

/**
 * 以本轮增量复原结果。
 *
 * @param text 已收到的正文增量
 * @param reasoning 已收到的思考增量
 * @param toolCalls 已累积的工具调用
 * @return 复原后的结果
 * @author Joker.X
 */
internal fun finalOutputFromStream(
    text: String,
    reasoning: String,
    toolCalls: Collection<StreamingFunctionCall>,
): FinalOutput = FinalOutput(
    text = text,
    rawText = text,
    reasoning = reasoning,
    toolCalls = toolCalls.map { call ->
        FinalFunctionCall(
            itemId = call.itemId,
            callId = call.callId,
            name = call.name,
            arguments = call.arguments.toString().ifBlank { "{}" },
        )
    },
    contentParts = emptyList(),
)

/**
 * 解析终态输出条目。
 *
 * @param output 终态输出条目数组
 * @return 解析结果
 * @author Joker.X
 */
internal fun extractFinalOutput(output: JsonArray): FinalOutput {
    val text = StringBuilder()
    val reasoning = StringBuilder()
    val annotations = mutableListOf<ProviderCitation>()
    val calls = mutableListOf<FinalFunctionCall>()
    val contentParts = mutableListOf<FinalContentPart>()
    output.forEachIndexed { index, element ->
        val item = element as? JsonObject ?: return@forEachIndexed
        when (item.stringValue("type")) {
            ITEM_MESSAGE -> {
                val itemId = item.stringValue("id").orEmpty()
                item.arrayValue("content")?.forEachIndexed { contentIndex, partElement ->
                    val part = partElement as? JsonObject ?: return@forEachIndexed
                    if (part.stringValue("type") != "output_text") return@forEachIndexed
                    val partText = part.stringValue("text").orEmpty()
                    val offset = text.length
                    text.append(partText)
                    val localAnnotations = mutableListOf<ProviderCitation>()
                    part.arrayValue("annotations")?.forEach { annotationElement ->
                        val annotation = annotationElement as? JsonObject
                            ?: return@forEach
                        val citation = annotation.objectValue("url_citation") ?: annotation
                        if (
                            citation.stringValue("type") == "url_citation" ||
                            "url" in citation
                        ) {
                            val local = ProviderCitation(
                                start = citation.intValue("start_index")?.takeIf { it >= 0 },
                                end = citation.intValue("end_index")?.takeIf { it >= 0 },
                                url = citation.stringValue("url").orEmpty(),
                                title = citation.stringValue("title").orEmpty(),
                            )
                            localAnnotations += local
                            annotations += local.copy(
                                start = local.start?.plus(offset),
                                end = local.end?.plus(offset),
                            )
                        }
                    }
                    contentParts += FinalContentPart(
                        kind = AgentEvent.AssistantBlockKind.TEXT,
                        identity = ResponsesContentIdentity(
                            family = TEXT_FAMILY,
                            itemId = itemId,
                            outputIndex = index,
                            partIndex = contentIndex,
                        ),
                        rawContent = partText,
                        content = ProviderCitationFormatter.apply(partText, localAnnotations),
                    )
                }
            }
            ITEM_REASONING -> {
                val itemId = item.stringValue("id").orEmpty()
                item.arrayValue("summary")?.forEachIndexed { summaryIndex, partElement ->
                    val part = partElement as? JsonObject ?: return@forEachIndexed
                    val partText = part.stringValue("text").orEmpty()
                    appendSeparated(reasoning, partText)
                    contentParts += FinalContentPart(
                        kind = AgentEvent.AssistantBlockKind.THINKING,
                        identity = ResponsesContentIdentity(
                            family = REASONING_SUMMARY_FAMILY,
                            itemId = itemId,
                            outputIndex = index,
                            partIndex = summaryIndex,
                        ),
                        rawContent = partText,
                        content = partText,
                    )
                }
                val reasoningParts = item.arrayValue("content")
                    ?.mapIndexedNotNull { contentIndex, partElement ->
                        val part = partElement as? JsonObject ?: return@mapIndexedNotNull null
                        if (part.stringValue("type") != "reasoning_text") {
                            return@mapIndexedNotNull null
                        }
                        contentIndex to part.stringValue("text").orEmpty()
                    }
                    .orEmpty()
                    .ifEmpty {
                        // 兼容旧接口的单字段形式；已有标准 content 时不再重复追加别名。
                        item.stringValue("reasoning_text")
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { listOf(0 to it) }
                            .orEmpty()
                    }
                reasoningParts.forEach { (contentIndex, reasoningText) ->
                    appendSeparated(reasoning, reasoningText)
                    contentParts += FinalContentPart(
                        kind = AgentEvent.AssistantBlockKind.THINKING,
                        identity = ResponsesContentIdentity(
                            family = REASONING_FAMILY,
                            itemId = itemId,
                            outputIndex = index,
                            partIndex = contentIndex,
                        ),
                        rawContent = reasoningText,
                        content = reasoningText,
                    )
                }
            }
            ITEM_FUNCTION_CALL -> calls += FinalFunctionCall(
                itemId = item.stringValue("id").orEmpty().ifBlank { "item_$index" },
                callId = item.stringValue("call_id").orEmpty().ifBlank { "tool_call_$index" },
                name = item.stringValue("name").orEmpty().ifBlank { "unknown_tool" },
                arguments = item.stringValue("arguments").orEmpty().ifBlank { "{}" },
            )
        }
    }
    return FinalOutput(
        text = ProviderCitationFormatter.apply(text.toString(), annotations),
        rawText = text.toString(),
        reasoning = reasoning.toString(),
        toolCalls = calls,
        contentParts = contentParts,
    )
}

/**
 * 归一化结束原因。
 *
 * @param response 终态响应
 * @param hasCalls 是否存在工具调用
 * @return 统一结束原因
 * @author Joker.X
 */
internal fun finishReason(response: JsonObject, terminalType: String?, hasCalls: Boolean): String {
    if (hasCalls && terminalType == TERMINAL_COMPLETED) return "tool_calls"
    if (terminalType == TERMINAL_COMPLETED) return "stop"
    val reason = response.objectValue("incomplete_details")
        ?.stringValue("reason")
        .orEmpty()
        .lowercase()
    return when {
        "max" in reason || "length" in reason -> "length"
        "filter" in reason || "content" in reason -> "content_filter"
        else -> "incomplete"
    }
}

/**
 * 解析 Token 用量。
 *
 * @param usage 用量对象
 * @return 用量数据，未上报时返回 null
 * @author Joker.X
 */
internal fun parseUsage(usage: JsonObject?): AgentTokenUsage? {
    usage ?: return null
    val inputDetails = usage.objectValue("input_tokens_details")
        ?: usage.objectValue("prompt_tokens_details")
    return AgentTokenUsage(
        contextTokens = usage.intValue("total_tokens"),
        inputTokens = usage.firstIntValue("input_tokens", "prompt_tokens"),
        outputTokens = usage.firstIntValue("output_tokens", "completion_tokens"),
        cachedTokens = inputDetails?.intValue("cached_tokens"),
        cacheWriteTokens = inputDetails?.intValue("cache_write_tokens"),
        reasoningTokens = usage.nestedIntValue(
            "output_tokens_details",
            "completion_tokens_details",
            childKey = "reasoning_tokens",
        ),
    ).takeUnless { it.isEmpty }
}

/**
 * 以换行分隔追加文本。
 *
 * @param target 目标构建器
 * @param value 待追加文本
 * @author Joker.X
 */
private fun appendSeparated(target: StringBuilder, value: String) {
    if (value.isBlank()) return
    if (target.isNotEmpty() && !target.endsWith("\n")) target.append('\n')
    target.append(value)
}

/** 终态中的内容部件。 */
internal data class FinalContentPart(
    val kind: AgentEvent.AssistantBlockKind,
    val identity: ResponsesContentIdentity,
    val rawContent: String,
    val content: String,
)

/** 终态中的工具调用。 */
internal data class FinalFunctionCall(
    val itemId: String,
    val callId: String,
    val name: String,
    val arguments: String,
) {

    /**
     * 投影为统一工具调用结构。
     *
     * @return 工具调用对象
     * @author Joker.X
     */
    fun toChatToolCall(): JsonObject = buildJsonObject {
        put("id", callId)
        put("type", "function")
        put(
            "function",
            buildJsonObject {
                put("name", name)
                put("arguments", arguments)
            },
        )
    }
}

/** 终态解析结果。 */
internal data class FinalOutput(
    val text: String,
    val rawText: String,
    val reasoning: String,
    val toolCalls: List<FinalFunctionCall>,
    val contentParts: List<FinalContentPart>,
)
