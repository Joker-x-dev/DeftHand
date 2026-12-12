package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.component.message

/**
 * OpenAI Responses 协议常量与流内共享类型。
 *
 * 集中声明 SSE 事件名、输出条目类型、终态类型与内容族标识，以及流式工具调用和内容标识；
 * 解析、装配与终态还原共用同一份协议定义，避免字符串在多处重复。
 *
 * @author Joker.X
 */

/** SSE 结束标记。 */
const val SSE_DONE = "[DONE]"

/** 正文内容族。 */
const val TEXT_FAMILY = "output_text"

/** 思考摘要内容族。 */
const val REASONING_SUMMARY_FAMILY = "reasoning_summary"

/** 思考正文内容族。 */
const val REASONING_FAMILY = "reasoning"

/** 托管联网工具展示名。 */
const val HOSTED_WEB_SEARCH_NAME = "网页搜索"

/** 终态类型：正常完成。 */
const val TERMINAL_COMPLETED = "response.completed"

/** 终态类型：未完整生成。 */
const val TERMINAL_INCOMPLETE = "response.incomplete"

/** 终态类型：失败。 */
const val TERMINAL_FAILED = "response.failed"

/** 输出条目类型：消息。 */
const val ITEM_MESSAGE = "message"

/** 输出条目类型：思考。 */
const val ITEM_REASONING = "reasoning"

/** 输出条目类型：函数调用。 */
const val ITEM_FUNCTION_CALL = "function_call"

/** 事件类型：正文增量。 */
const val EVENT_OUTPUT_TEXT_DELTA = "response.output_text.delta"

/** 事件类型：正文完成。 */
const val EVENT_OUTPUT_TEXT_DONE = "response.output_text.done"

/** 事件类型：思考摘要增量。 */
const val EVENT_REASONING_SUMMARY_DELTA = "response.reasoning_summary_text.delta"

/** 事件类型：思考正文增量。 */
const val EVENT_REASONING_TEXT_DELTA = "response.reasoning_text.delta"

/** 事件类型：思考摘要完成。 */
const val EVENT_REASONING_SUMMARY_DONE = "response.reasoning_summary_text.done"

/** 事件类型：思考正文完成。 */
const val EVENT_REASONING_TEXT_DONE = "response.reasoning_text.done"

/** 事件类型：输出条目开始。 */
const val EVENT_OUTPUT_ITEM_ADDED = "response.output_item.added"

/** 事件类型：输出条目结束。 */
const val EVENT_OUTPUT_ITEM_DONE = "response.output_item.done"

/** 事件类型：工具参数增量。 */
const val EVENT_FUNCTION_CALL_ARGUMENTS_DELTA = "response.function_call_arguments.delta"

/** 事件类型：工具参数完成。 */
const val EVENT_FUNCTION_CALL_ARGUMENTS_DONE = "response.function_call_arguments.done"

/** 事件类型：托管搜索进行中。 */
const val EVENT_WEB_SEARCH_IN_PROGRESS = "response.web_search_call.in_progress"

/** 事件类型：托管搜索检索中。 */
const val EVENT_WEB_SEARCH_SEARCHING = "response.web_search_call.searching"

/** 事件类型：托管搜索完成。 */
const val EVENT_WEB_SEARCH_COMPLETED = "response.web_search_call.completed"

/** 事件类型：托管搜索失败。 */
const val EVENT_WEB_SEARCH_FAILED = "response.web_search_call.failed"

/** 事件类型：响应终止。 */
const val EVENT_RESPONSE_DONE = "response.done"

/** 事件类型：错误。 */
const val EVENT_ERROR = "error"

/** 本次响应中累积的工具调用。 */
internal data class StreamingFunctionCall(
    val itemId: String,
    val contentIndex: Int,
    var callId: String,
    var name: String,
    val arguments: StringBuilder,
    var ended: Boolean = false,
) {

    /**
     * 投影为工具调用结束事件。
     *
     * @return 工具调用结束事件
     * @author Joker.X
     */
    fun endEvent(): ProviderEvent.BlockEnd = ProviderEvent.BlockEnd(
        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
        index = contentIndex,
        blockId = callId.ifBlank { null },
        name = name.ifBlank { null },
        content = arguments.toString(),
    )
}

/** 输出块的内容标识。 */
internal data class ResponsesContentIdentity(
    val family: String,
    val itemId: String,
    val outputIndex: Int,
    val partIndex: Int,
) {

    /**
     * 判断是否为同一内容部件。
     *
     * @param other 另一内容标识
     * @return 属于同一部件时为 true
     * @author Joker.X
     */
    fun matches(other: ResponsesContentIdentity): Boolean {
        if (family != other.family || partIndex != other.partIndex) return false
        if (itemId.isNotBlank() && other.itemId.isNotBlank()) return itemId == other.itemId
        if (outputIndex >= 0 && other.outputIndex >= 0) return outputIndex == other.outputIndex
        return true
    }

    /**
     * 判断是否属于同一输出条目。
     *
     * @param otherItemId 另一输出条目标识
     * @param otherOutputIndex 另一输出条目序号
     * @return 属于同一输出条目时为 true
     * @author Joker.X
     */
    fun matchesItem(otherItemId: String, otherOutputIndex: Int): Boolean = when {
        itemId.isNotBlank() && otherItemId.isNotBlank() -> itemId == otherItemId
        outputIndex >= 0 && otherOutputIndex >= 0 -> outputIndex == otherOutputIndex
        else -> true
    }
}
