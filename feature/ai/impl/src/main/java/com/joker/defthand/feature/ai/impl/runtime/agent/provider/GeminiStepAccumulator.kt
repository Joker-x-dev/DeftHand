package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.DELTA_ARGUMENTS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.DELTA_SIGNATURE
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.DELTA_TEXT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.DELTA_TEXT_ANNOTATION
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.DELTA_THOUGHT_SUMMARY
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_ARGUMENT_CHARS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_STEPS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_FUNCTION_CALL
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_MODEL_OUTPUT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_SEARCH_CALL
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_SEARCH_RESULT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_THOUGHT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.SUPPORTED_STEP_TYPES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.formattedText
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.malformed
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.parseObject
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.plainText
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.requireType
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.string
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.validateSearchResults
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.validateSignature
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.validateTextContents
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini Interactions 步骤累积器。
 *
 * 按步骤序号维护正文、思考、函数调用与托管搜索的累积状态，并负责重复步骤、缺失参数、
 * 不支持类型与容量超限的显式失败；可见输出块事件在步骤开始、增量与结束时同步下发。
 *
 * @param onEvent 流式事件回调
 * @author Joker.X
 */
internal class GeminiStepAccumulator(
    private val onEvent: (ProviderEvent) -> Unit,
) {

    /** 按序号排列的步骤。 */
    private val stepsByIndex = sortedMapOf<Int, StepState>()

    /** 已开始的托管搜索调用标识。 */
    private val startedSearchCalls = mutableSetOf<String>()

    /** 已完成的托管搜索结果标识。 */
    private val finishedSearchResults = mutableSetOf<String>()

    /** 按序号排列的步骤快照。 */
    val steps: Map<Int, StepState> get() = stepsByIndex

    /** 已开始的托管搜索调用标识快照。 */
    val searchCalls: Set<String> get() = startedSearchCalls

    /** 已完成的托管搜索结果标识快照。 */
    val searchResults: Set<String> get() = finishedSearchResults

    /**
     * 处理步骤开始。
     *
     * @param index 步骤序号
     * @param raw 步骤对象
     * @author Joker.X
     */
    internal fun start(index: Int, raw: JsonObject) {
        if (index in steps || stepsByIndex.size >= MAX_STEPS) malformed()
        val type = string(raw, "type")
        if (type !in SUPPORTED_STEP_TYPES) malformed("GEMINI_UNSUPPORTED_OUTPUT")
        validateSignature(raw)
        val state = StepState(index = index, type = type, initial = raw)
        when (type) {
            STEP_MODEL_OUTPUT, STEP_THOUGHT -> {
                val field = if (type == STEP_THOUGHT) "summary" else "content"
                val items = raw.arrayValue(field) ?: JsonArray(emptyList())
                validateTextContents(items)
                items.forEach { element ->
                    val part = element as? JsonObject ?: return@forEach
                    state.parts += TextPart().also { it.text.append(part.stringValue("text").orEmpty()) }
                }
                stepsByIndex[index] = state
                val kind = requireNotNull(state.kind)
                onEvent(ProviderEvent.BlockStart(kind, index))
                val initialText = plainText(state)
                if (initialText.isNotEmpty()) {
                    onEvent(ProviderEvent.BlockDelta(kind, index, initialText))
                }
            }
            STEP_FUNCTION_CALL -> {
                val id = string(raw, "id")
                val name = string(raw, "name")
                if (stepsByIndex.values.any { it.type == type && it.callId == id }) malformed()
                if ("arguments" in raw && raw.objectValue("arguments") == null) malformed()
                state.callId = id
                state.name = name
                state.initialArguments = raw.objectValue("arguments")
                stepsByIndex[index] = state
                onEvent(
                    ProviderEvent.BlockStart(
                        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                        index = index,
                        blockId = id,
                        name = name,
                    ),
                )
            }
            STEP_SEARCH_CALL -> {
                val id = string(raw, "id")
                if ("arguments" in raw && raw.objectValue("arguments") == null) malformed()
                if (!startedSearchCalls.add(id)) malformed()
                state.callId = id
                state.searchArguments = raw.objectValue("arguments")
                stepsByIndex[index] = state
                onEvent(ProviderEvent.HostedToolStarted(id, HOSTED_WEB_SEARCH_NAME))
            }
            STEP_SEARCH_RESULT -> {
                val id = string(raw, "call_id")
                if (id !in startedSearchCalls || !finishedSearchResults.add(id)) malformed()
                state.callId = id
                state.isError = if ("is_error" in raw) {
                    raw.booleanValue("is_error") ?: malformed()
                } else {
                    false
                }
                raw.arrayValue("result")?.let { results -> results.forEach { state.results += it } }
                stepsByIndex[index] = state
                validateSearchResults(state)
            }
        }
    }

    /**
     * 处理步骤增量。
     *
     * @param index 步骤序号
     * @param delta 增量对象
     * @author Joker.X
     */
    internal fun delta(index: Int, delta: JsonObject) {
        val state = stepsByIndex[index]?.takeUnless { it.stopped } ?: malformed()
        when (string(delta, "type")) {
            DELTA_TEXT -> {
                requireType(state, STEP_MODEL_OUTPUT)
                val value = string(delta, "text", allowEmpty = true)
                val part = state.parts.lastOrNull() ?: TextPart().also { state.parts += it }
                part.text.append(value)
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, index, value))
            }
            DELTA_TEXT_ANNOTATION -> {
                requireType(state, STEP_MODEL_OUTPUT)
                val incoming = delta.arrayValue("annotations") ?: malformed()
                val part = state.parts.lastOrNull() ?: TextPart().also { state.parts += it }
                incoming.forEach { element ->
                    part.annotations += element as? JsonObject ?: malformed()
                }
            }
            DELTA_THOUGHT_SUMMARY -> {
                requireType(state, STEP_THOUGHT)
                val item = delta.objectValue("content") ?: malformed()
                validateTextContents(JsonArray(listOf(item)))
                val text = item.stringValue("text").orEmpty()
                state.parts += TextPart().also { it.text.append(text) }
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.THINKING, index, text))
            }
            DELTA_SIGNATURE -> {
                requireType(state, STEP_THOUGHT)
                // 签名是完整的不透明值，后来的签名替换先前取值，不能拼接或解码再编码。
                state.signature = string(delta, "signature", allowEmpty = true)
            }
            DELTA_ARGUMENTS -> {
                requireType(state, STEP_FUNCTION_CALL)
                val value = string(delta, "arguments", allowEmpty = true)
                state.hasArgumentDelta = true
                state.argumentDelta.append(value)
                if (state.argumentDelta.length > MAX_ARGUMENT_CHARS) malformed("GEMINI_ARGUMENT_LIMIT")
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TOOL_CALL, index, value))
            }
            STEP_SEARCH_CALL, STEP_SEARCH_RESULT -> {
                requireType(state, delta.stringValue("type").orEmpty())
                validateSignature(delta)
                val fields = if (state.type == STEP_SEARCH_CALL) {
                    setOf("arguments", "signature")
                } else {
                    setOf("result", "is_error", "signature")
                }
                delta.forEach { (key, _) ->
                    if (key !in fields) return@forEach
                    when (key) {
                        "arguments" -> state.searchArguments = delta.objectValue(key) ?: malformed()
                        "is_error" -> state.isError = delta.booleanValue(key) ?: malformed()
                        "signature" -> state.signature = string(delta, key, allowEmpty = true)
                        "result" -> {
                            val incoming = delta.arrayValue(key) ?: malformed()
                            incoming.forEach { state.results += it }
                        }
                    }
                }
                if (state.type == STEP_SEARCH_RESULT) validateSearchResults(state)
            }
            else -> malformed("GEMINI_UNSUPPORTED_OUTPUT")
        }
    }

    /**
     * 处理步骤结束。
     *
     * @param index 步骤序号
     * @author Joker.X
     */
    internal fun stop(index: Int) {
        val state = stepsByIndex[index]?.takeUnless { it.stopped } ?: malformed()
        state.stopped = true
        when (state.type) {
            STEP_FUNCTION_CALL -> {
                if (state.hasArgumentDelta) {
                    state.initialArguments = parseObject(state.argumentDelta.toString())
                } else if (state.initialArguments == null) {
                    malformed()
                }
            }
            STEP_SEARCH_RESULT -> onEvent(
                ProviderEvent.HostedToolFinished(
                    id = state.callId,
                    name = HOSTED_WEB_SEARCH_NAME,
                    success = !state.isError,
                ),
            )
            else -> Unit
        }
        val kind = state.kind ?: return
        onEvent(
            ProviderEvent.BlockEnd(
                kind = kind,
                index = index,
                blockId = state.callId.ifBlank { null },
                name = state.name.ifBlank { null },
                content = when (kind) {
                    AgentEvent.AssistantBlockKind.TEXT -> formattedText(state)
                    AgentEvent.AssistantBlockKind.THINKING -> plainText(state)
                    AgentEvent.AssistantBlockKind.TOOL_CALL ->
                        (state.initialArguments ?: JsonObject(emptyMap())).toString()
                },
                replaceContent = kind == AgentEvent.AssistantBlockKind.TEXT,
            ),
        )
    }
}
