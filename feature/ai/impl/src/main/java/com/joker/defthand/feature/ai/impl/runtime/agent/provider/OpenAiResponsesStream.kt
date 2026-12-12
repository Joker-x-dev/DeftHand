package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import java.io.InputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * OpenAI Responses 流式响应解析。
 *
 * 一个实例只解析一次请求的响应流：正文与思考按内容族分别累积为可见输出块，
 * 工具调用按输出条目累积参数；终态事件给出权威输出，正文块据此校正为完整文本。
 * 兼容端点可能只下发增量而终态输出为空，此时以本轮已收到的增量复原结果，
 * 不对非空终态做字段级拼补。
 *
 * 内容块装配交由 [OpenAiResponsesContentAssembler]，终态还原交由终态解析函数，
 * 错误映射交由 [OpenAiResponsesErrors]；本类只负责事件分派与状态聚合。
 *
 * 服务端托管工具（联网搜索等）只投影为托管工具事件，不进入工具调用数组。
 *
 * @param onEvent 流式事件回调
 * @author Joker.X
 */
internal class OpenAiResponsesStream(
    private val onEvent: (ProviderEvent) -> Unit,
) {

    /** 可见输出块装配状态。 */
    private val content = OpenAiResponsesContentAssembler(onEvent)

    /** 已收到的正文增量。 */
    private val streamedText = StringBuilder()

    /** 已收到的思考增量。 */
    private val streamedReasoning = StringBuilder()

    /** 本次响应中的工具调用，键为输出条目标识。 */
    private val toolCalls = LinkedHashMap<String, StreamingFunctionCall>()

    /** 托管工具的执行状态，键为输出条目标识。 */
    private val hostedTools = LinkedHashMap<String, Boolean>()

    /** 终态响应对象。 */
    private var terminal: JsonObject? = null

    /** 终态事件类型。 */
    private var terminalType: String? = null

    /** 是否收到过有效事件。 */
    private var sawEvent = false

    /**
     * 读取响应流并归一化为助手消息。
     *
     * @param stream 响应字节流
     * @param runControl 运行控制入口
     * @return 归一化后的助手消息
     * @throws AgentModelFailure 流内错误、流未正常结束或终态失败时
     * @author Joker.X
     */
    fun read(stream: InputStream, runControl: AgentRunControl): JsonObject {
        readProviderSse(stream, runControl) { eventName, data -> acceptSse(eventName, data) }

        if (!sawEvent) throw AgentModelFailure.incompleteStream("模型接口未返回 SSE data chunk")
        val finalResponse = terminal
            ?: throw AgentModelFailure.incompleteStream("模型接口 Responses SSE 流缺少合法终止事件")
        if (terminalType == TERMINAL_FAILED) OpenAiResponsesErrors.throwResponseFailure(finalResponse)

        val terminalOutput = finalResponse.arrayValue("output")
        val hasTerminalOutput = terminalOutput != null && terminalOutput.isNotEmpty()
        val finalResult = if (terminalType == TERMINAL_COMPLETED && !hasTerminalOutput) {
            // 只流式下发正文的兼容端点不会给出终态输出，按本轮增量复原，避免把本地结果冒充为原生条目。
            finalOutputFromStream(streamedText.toString(), streamedReasoning.toString(), toolCalls.values)
        } else {
            extractFinalOutput(terminalOutput ?: JsonArray(emptyList()))
        }

        finalResult.contentParts.forEach(content::reconcileFinalPart)
        content.finishActiveVisibleBlock()
        content.finishRemainingBlocks()

        toolCalls.values.forEach { call ->
            if (!call.ended) onEvent(call.endEvent())
        }
        finalResult.toolCalls.forEach { finalCall ->
            if (toolCalls.values.none { it.callId == finalCall.callId }) {
                val call = StreamingFunctionCall(
                    itemId = finalCall.itemId,
                    contentIndex = content.allocateIndex(),
                    callId = finalCall.callId,
                    name = finalCall.name,
                    arguments = StringBuilder(finalCall.arguments),
                )
                onEvent(
                    ProviderEvent.BlockStart(
                        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                        index = call.contentIndex,
                        blockId = call.callId,
                        name = call.name,
                    ),
                )
                onEvent(call.endEvent())
            }
        }
        hostedTools.filterValues { !it }.forEach { (id, _) ->
            onEvent(ProviderEvent.HostedToolFinished(id, HOSTED_WEB_SEARCH_NAME, success = true))
        }

        parseUsage(finalResponse.objectValue("usage"))?.let { onEvent(ProviderEvent.Usage(it)) }
        val finishReason = finishReason(finalResponse, terminalType, finalResult.toolCalls.isNotEmpty())
        val assistant = buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", finalResult.text)
            put("reasoning_content", finalResult.reasoning)
            put("finish_reason", finishReason)
            if (finalResult.toolCalls.isNotEmpty()) {
                putJsonArray("tool_calls") {
                    finalResult.toolCalls.forEach { call -> add(call.toChatToolCall()) }
                }
            }
        }
        return if (hasTerminalOutput) {
            ProviderEphemeralState.attachResponsesOutputItems(
                assistant,
                terminalOutput ?: JsonArray(emptyList()),
            )
        } else {
            assistant
        }
    }

    /**
     * 处理单个 SSE 事件。
     *
     * @param eventName SSE 事件名
     * @param data 事件数据文本
     * @return 是否继续读取
     * @throws AgentModelFailure 事件携带错误或流内数据无法解析时
     * @author Joker.X
     */
    private fun acceptSse(eventName: String, data: String): Boolean {
        val payload = data.trim()
        if (payload == SSE_DONE) return true
        sawEvent = true
        val event = runCatching {
            Json.parseToJsonElement(payload).jsonObject
        }.getOrElse {
            throw AgentModelFailure.incompleteStream("模型接口返回了无法解析的 SSE 事件")
        }
        OpenAiResponsesErrors.throwEventError(event)
        when (val type = event.stringValue("type").orEmpty().ifBlank { eventName }) {
            EVENT_OUTPUT_TEXT_DELTA -> {
                val delta = event.stringValue("delta").orEmpty()
                if (delta.isNotEmpty()) {
                    streamedText.append(delta)
                    content.appendContentDelta(event, AgentEvent.AssistantBlockKind.TEXT, TEXT_FAMILY, delta)
                }
            }
            EVENT_REASONING_SUMMARY_DELTA,
            EVENT_REASONING_TEXT_DELTA,
            -> {
                val delta = event.stringValue("delta").orEmpty()
                if (delta.isNotEmpty()) {
                    streamedReasoning.append(delta)
                    content.appendContentDelta(
                        event = event,
                        kind = AgentEvent.AssistantBlockKind.THINKING,
                        family = if (type == EVENT_REASONING_TEXT_DELTA) {
                            REASONING_FAMILY
                        } else {
                            REASONING_SUMMARY_FAMILY
                        },
                        delta = delta,
                    )
                }
            }
            EVENT_OUTPUT_TEXT_DONE -> content.finishContentEvent(event, TEXT_FAMILY, "text")
            EVENT_REASONING_SUMMARY_DONE ->
                content.finishContentEvent(event, REASONING_SUMMARY_FAMILY, "text")
            EVENT_REASONING_TEXT_DONE -> content.finishContentEvent(event, REASONING_FAMILY, "text")
            EVENT_OUTPUT_ITEM_ADDED -> {
                val item = event.objectValue("item") ?: JsonObject(emptyMap())
                val itemId = item.stringValue("id").orEmpty()
                    .ifBlank { "item_${event.intValue("output_index") ?: 0}" }
                when (val itemType = item.stringValue("type").orEmpty()) {
                    ITEM_FUNCTION_CALL -> {
                        content.finishActiveVisibleBlock()
                        val call = StreamingFunctionCall(
                            itemId = itemId,
                            contentIndex = content.allocateIndex(),
                            callId = item.stringValue("call_id").orEmpty(),
                            name = item.stringValue("name").orEmpty(),
                            arguments = StringBuilder(item.stringValue("arguments").orEmpty()),
                        )
                        toolCalls[itemId] = call
                        onEvent(
                            ProviderEvent.BlockStart(
                                kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                                index = call.contentIndex,
                                blockId = call.callId.ifBlank { null },
                                name = call.name.ifBlank { null },
                            ),
                        )
                    }
                    else -> itemType.hostedToolDisplayName()?.let { name -> startHostedTool(itemId, name) }
                }
            }
            EVENT_FUNCTION_CALL_ARGUMENTS_DELTA -> {
                val call = toolCalls[event.stringValue("item_id").orEmpty()] ?: return true
                val delta = event.stringValue("delta").orEmpty()
                call.arguments.append(delta)
                if (delta.isNotEmpty()) {
                    onEvent(
                        ProviderEvent.BlockDelta(
                            kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                            index = call.contentIndex,
                            delta = delta,
                        ),
                    )
                }
            }
            EVENT_FUNCTION_CALL_ARGUMENTS_DONE -> {
                val call = toolCalls[event.stringValue("item_id").orEmpty()] ?: return true
                if ("arguments" in event) {
                    call.arguments.clear()
                    call.arguments.append(event.stringValue("arguments").orEmpty())
                }
            }
            EVENT_OUTPUT_ITEM_DONE -> {
                val item = event.objectValue("item") ?: JsonObject(emptyMap())
                val itemId = item.stringValue("id").orEmpty()
                    .ifBlank { "item_${event.intValue("output_index") ?: 0}" }
                val outputIndex = event.intValue("output_index") ?: -1
                content.finishOutputItem(itemId, outputIndex)
                when (val itemType = item.stringValue("type").orEmpty()) {
                    ITEM_FUNCTION_CALL -> toolCalls[itemId]?.let { call ->
                        call.callId = item.stringValue("call_id").orEmpty().ifBlank { call.callId }
                        call.name = item.stringValue("name").orEmpty().ifBlank { call.name }
                        if ("arguments" in item) {
                            call.arguments.clear()
                            call.arguments.append(item.stringValue("arguments").orEmpty())
                        }
                        if (!call.ended) {
                            call.ended = true
                            onEvent(call.endEvent())
                        }
                    }
                    else -> itemType.hostedToolDisplayName()?.let { name ->
                        finishHostedTool(itemId, name, item.stringValue("status") != "failed")
                    }
                }
            }
            EVENT_WEB_SEARCH_IN_PROGRESS, EVENT_WEB_SEARCH_SEARCHING -> {
                startHostedTool(event.hostedToolId(HOSTED_WEB_SEARCH_NAME), HOSTED_WEB_SEARCH_NAME)
            }
            EVENT_WEB_SEARCH_COMPLETED -> {
                finishHostedTool(event.hostedToolId(HOSTED_WEB_SEARCH_NAME), HOSTED_WEB_SEARCH_NAME, true)
            }
            EVENT_WEB_SEARCH_FAILED -> {
                finishHostedTool(event.hostedToolId(HOSTED_WEB_SEARCH_NAME), HOSTED_WEB_SEARCH_NAME, false)
            }
            TERMINAL_COMPLETED, EVENT_RESPONSE_DONE, TERMINAL_INCOMPLETE, TERMINAL_FAILED -> {
                val response = event.objectValue("response") ?: event
                terminal = response
                terminalType = if (type == EVENT_RESPONSE_DONE) {
                    when (response.stringValue("status").orEmpty()) {
                        "completed" -> TERMINAL_COMPLETED
                        "failed" -> TERMINAL_FAILED
                        "incomplete" -> TERMINAL_INCOMPLETE
                        else -> throw AgentModelFailure.incompleteStream("终止事件缺少有效状态")
                    }
                } else {
                    type
                }
            }
            EVENT_ERROR -> OpenAiResponsesErrors.throwTopLevelEventError(event)
        }
        return terminal == null
    }

    /**
     * 标记托管工具开始。
     *
     * @param id 托管工具调用标识
     * @param name 托管工具展示名
     * @author Joker.X
     */
    private fun startHostedTool(id: String, name: String) {
        content.finishActiveVisibleBlock()
        if (hostedTools.putIfAbsent(id, false) == null) {
            onEvent(ProviderEvent.HostedToolStarted(id, name))
        }
    }

    /**
     * 标记托管工具结束。
     *
     * @param id 托管工具调用标识
     * @param name 托管工具展示名
     * @param success 是否执行成功
     * @author Joker.X
     */
    private fun finishHostedTool(id: String, name: String, success: Boolean) {
        startHostedTool(id, name)
        if (hostedTools[id] != true) {
            hostedTools[id] = true
            onEvent(ProviderEvent.HostedToolFinished(id, name, success))
        }
    }

    /**
     * 读取事件的内容标识。
     *
     * @param family 内容族
     * @return 内容标识
     * @author Joker.X
     */
    private fun JsonObject.contentIdentity(family: String): ResponsesContentIdentity =
        ResponsesContentIdentity(
            family = family,
            itemId = stringValue("item_id").orEmpty(),
            outputIndex = intValue("output_index") ?: -1,
            partIndex = when (family) {
                REASONING_SUMMARY_FAMILY ->
                    intValue("summary_index") ?: intValue("content_index") ?: 0
                else -> intValue("content_index") ?: 0
            },
        )

    /**
     * 读取事件关联的托管工具标识。
     *
     * @param fallbackPrefix 兜底标识前缀
     * @return 托管工具标识
     * @author Joker.X
     */
    private fun JsonObject.hostedToolId(fallbackPrefix: String): String =
        stringValue("item_id").orEmpty()
            .ifBlank { stringValue("id").orEmpty() }
            .ifBlank { objectValue("item")?.stringValue("id").orEmpty() }
            .ifBlank { "${fallbackPrefix}_${intValue("output_index") ?: 0}" }

    /**
     * 折算托管工具展示名。
     *
     * @return 展示名，非托管工具时为 null
     * @author Joker.X
     */
    private fun String.hostedToolDisplayName(): String? = when (this) {
        "web_search_call" -> HOSTED_WEB_SEARCH_NAME
        "file_search_call" -> "文件搜索"
        "code_interpreter_call" -> "代码执行"
        "computer_call" -> "计算机操作"
        "image_generation_call" -> "图像生成"
        "mcp_call" -> "MCP 工具"
        else -> null
    }
}
