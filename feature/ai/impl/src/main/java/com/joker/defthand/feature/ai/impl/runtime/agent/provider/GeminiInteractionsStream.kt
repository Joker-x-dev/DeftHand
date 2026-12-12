package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import java.io.InputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_INTERACTION_COMPLETED
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_INTERACTION_CREATED
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_INTERACTION_STATUS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_STEP_DELTA
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_STEP_START
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.EVENT_STEP_STOP
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.FAILED_STATUSES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.FINISHED_STATUSES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.INCOMPLETE_STATUSES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_EVENT_CHARS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_ROUND_SUGGESTION_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_STREAM_CHARS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_SUGGESTION_BYTES
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.MAX_SUGGESTION_FRAGMENTS
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STATUS_REQUIRES_ACTION
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_FUNCTION_CALL
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_MODEL_OUTPUT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_SEARCH_RESULT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamProtocol.STEP_THOUGHT
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.formattedText
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.index
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.plainText
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.malformed
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.parseObject
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.GeminiStreamSupport.string

/**
 * Gemini Interactions 流式响应解析。
 *
 * 响应以步骤为最小单元：步骤开始、增量与结束均携带步骤序号，正文、思考、函数调用与托管搜索
 * 各自按序号累积，完成事件只决定终态，不能替代流内累积。步骤累积交由 [GeminiStepAccumulator]，
 * 格式校验与文本工具交由 [GeminiStreamSupport]，本类只负责事件分派与终态装配。
 *
 * 解析过程对格式做完整校验：未知输出类型、重复步骤、缺失参数或超出容量上限都显式失败，
 * 避免把损坏的响应当作成功回答交给上层。搜索建议按正文步骤位置分发，位置超出本轮正文时
 * 留待下一轮展示。
 *
 * @param onEvent 流式事件回调
 * @param pendingSuggestions 上一轮留待展示的搜索建议
 * @author Joker.X
 */
internal class GeminiInteractionsStream(
    private val onEvent: (ProviderEvent) -> Unit,
    private val pendingSuggestions: JsonArray = JsonArray(emptyList()),
) {

    /** 步骤累积状态。 */
    private val accumulator = GeminiStepAccumulator(onEvent)

    /** 按序号排列的步骤快照。 */
    private val steps: Map<Int, StepState> get() = accumulator.steps

    /** 已开始的托管搜索调用标识。 */
    private val searchCalls: Set<String> get() = accumulator.searchCalls

    /** 已完成的托管搜索结果标识。 */
    private val searchResults: Set<String> get() = accumulator.searchResults

    /** 已累积的用量。 */
    private var usage = AgentTokenUsage()

    /** 解析完成后的助手消息。 */
    private var assistant: JsonObject? = null

    /** 已接收的字符数。 */
    private var receivedChars = 0L

    /**
     * 读取响应流并归一化为助手消息。
     *
     * @param stream 响应字节流
     * @param runControl 运行控制入口
     * @return 归一化后的助手消息
     * @throws AgentModelFailure 响应格式无效、容量超限或终态失败时
     * @author Joker.X
     */
    fun read(stream: InputStream, runControl: AgentRunControl): JsonObject {
        readProviderSse(stream, runControl) { eventName, data -> accept(eventName, data) }
        return assistant
            ?: throw AgentModelFailure.incompleteStream("Gemini 响应提前结束，未收到完整终态。")
    }

    /**
     * 处理单个 SSE 事件。
     *
     * @param eventName SSE 事件名
     * @param data 事件数据文本
     * @return 是否继续读取
     * @throws AgentModelFailure 事件格式无效或携带错误时
     * @author Joker.X
     */
    private fun accept(eventName: String, data: String): Boolean {
        if (data.trim() == SSE_DONE) {
            throw AgentModelFailure.incompleteStream("Gemini 响应缺少完成事件。")
        }
        receivedChars += data.length
        if (data.length > MAX_EVENT_CHARS || receivedChars > MAX_STREAM_CHARS) {
            malformed("GEMINI_STREAM_LIMIT")
        }
        val event = parseObject(data)
        val type = string(event, "event_type")
        if (eventName.isNotBlank() && eventName != type) malformed()
        event.objectValue("metadata")?.objectValue("total_usage")?.let(::mergeUsage)
        when (type) {
            EVENT_STEP_START -> accumulator.start(index(event), event.objectValue("step") ?: malformed())
            EVENT_STEP_DELTA -> accumulator.delta(index(event), event.objectValue("delta") ?: malformed())
            EVENT_STEP_STOP -> {
                accumulator.stop(index(event))
                event.objectValue("usage")?.let(::mergeUsage)
            }
            EVENT_INTERACTION_CREATED -> {
                val interaction = event.objectValue("interaction") ?: malformed()
                interaction.objectValue("usage")?.let(::mergeUsage)
            }
            EVENT_INTERACTION_STATUS -> {
                string(event, "status")
                event.objectValue("usage")?.let(::mergeUsage)
            }
            EVENT_INTERACTION_COMPLETED -> {
                finish(event.objectValue("interaction") ?: malformed())
                return false
            }
            EVENT_ERROR -> throw AgentModelFailure.stream(
                event.objectValue("error") ?: JsonObject(emptyMap()),
                "Gemini 流式响应失败。",
            )
        }
        return true
    }

    /**
     * 处理交互终态。
     *
     * @param interaction 终态交互对象
     * @throws AgentModelFailure 终态失败或步骤不完整时
     * @author Joker.X
     */
    private fun finish(interaction: JsonObject) {
        val status = string(interaction, "status")
        interaction.objectValue("usage")?.let(::mergeUsage)
        if (status in FAILED_STATUSES) {
            val error = interaction.arrayValue("errors")?.firstOrNull() as? JsonObject
            throw AgentModelFailure.stream(
                error ?: JsonObject(emptyMap()),
                "Gemini 请求未成功完成。",
            )
        }
        if (status !in FINISHED_STATUSES) malformed()
        // 累计用量可能先于正文到达；终态统一发布，确保展示层已有对应的正文块。
        if (!usage.isEmpty) onEvent(ProviderEvent.Usage(usage))
        if (status in INCOMPLETE_STATUSES) {
            // 明确的预算终态不能作为成功回答，也不能按网络中断重试或执行已生成的工具调用。
            emitSuggestions(buildJsonObject { })
            throw AgentModelFailure(
                "MODEL_OUTPUT_LIMIT",
                false,
                "Gemini 输出未完整生成，可能已达到输出或执行预算；请调整输出上限或思考档位后重试。",
            )
        }
        if (steps.values.any { !it.stopped }) {
            throw AgentModelFailure.incompleteStream("Gemini 输出步骤未完整结束。")
        }
        val calls = steps.values.filter { it.type == STEP_FUNCTION_CALL }
        if (status == STATUS_REQUIRES_ACTION && calls.isEmpty()) malformed()
        if (calls.isNotEmpty() && status != STATUS_REQUIRES_ACTION) {
            throw AgentModelFailure.incompleteStream("Gemini 工具调用缺少可执行的完整终态。")
        }
        if (searchCalls != searchResults) {
            throw AgentModelFailure.incompleteStream("Gemini 搜索步骤未完整结束。")
        }
        val reason = if (status == STATUS_REQUIRES_ACTION) "tool_calls" else "stop"
        val texts = mutableListOf<String>()
        val thoughts = mutableListOf<String>()
        val rawSteps = buildJsonArray {
            steps.values.forEach { state ->
                add(state.toJson())
                when (state.type) {
                    STEP_MODEL_OUTPUT -> texts += formattedText(state)
                    STEP_THOUGHT -> thoughts += plainText(state)
                }
            }
        }
        val result = buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", texts.joinToString("\n"))
            put("finish_reason", reason)
            if (thoughts.any { it.isNotEmpty() }) {
                put("reasoning_content", thoughts.joinToString("\n"))
            }
            if (calls.isNotEmpty()) {
                putJsonArray("tool_calls") {
                    calls.forEach { call -> add(call.toToolCallJson()) }
                }
            }
        }
        assistant = emitSuggestions(ProviderEphemeralState.attachGeminiSteps(result, rawSteps))
    }

    /**
     * 分发搜索建议。
     *
     * 建议按正文步骤位置分发；本轮没有可用正文步骤时保留到下一轮。
     *
     * @param assistant 助手消息
     * @return 已附加待展示建议的助手消息
     * @throws AgentModelFailure 建议数量或体积超限时
     * @author Joker.X
     */
    private fun emitSuggestions(assistant: JsonObject): JsonObject {
        val textSteps = steps.values.filter {
            it.type == STEP_MODEL_OUTPUT && plainText(it).isNotBlank()
        }
        val seen = mutableSetOf<String>()
        val deferred = mutableListOf<String>()
        var fragments = 0
        var bytes = 0

        fun acceptSuggestion(html: String): Boolean {
            if (fragments >= MAX_SUGGESTION_FRAGMENTS) return false
            val size = html.toByteArray(Charsets.UTF_8).size
            if (html.length > MAX_SUGGESTION_BYTES || size > MAX_SUGGESTION_BYTES) return false
            if (bytes + size > MAX_ROUND_SUGGESTION_BYTES) return false
            fragments += 1
            bytes += size
            return true
        }

        fun suggest(afterIndex: Int, html: String) {
            if (html.isBlank() || !seen.add(html)) return
            val target = textSteps.firstOrNull { it.index > afterIndex } ?: textSteps.lastOrNull()
            if (!acceptSuggestion(html)) malformed("GEMINI_SEARCH_SUGGESTIONS_LIMIT")
            if (target != null) {
                onEvent(ProviderEvent.SearchSuggestions(target.index, html))
            } else {
                deferred += html
            }
        }

        pendingSuggestions.forEach { element ->
            suggest(-1, (element as? JsonPrimitive)?.content.orEmpty())
        }
        steps.values.filter { it.type == STEP_SEARCH_RESULT }.forEach { state ->
            state.results.forEach { element ->
                val result = element as? JsonObject ?: return@forEach
                suggest(state.index, result.stringValue("search_suggestions").orEmpty())
            }
        }
        return ProviderEphemeralState.attachGeminiPendingSuggestions(
            assistant,
            JsonArray(deferred.map { JsonPrimitive(it) }),
        )
    }

    /**
     * 合并 Token 用量。
     *
     * @param raw 用量对象
     * @throws AgentModelFailure 字段存在但不是合法整数时
     * @author Joker.X
     */
    private fun mergeUsage(raw: JsonObject) {
        fun token(key: String, previous: Int?): Int? {
            if (key !in raw) return previous
            val value = raw[key] as? JsonPrimitive ?: malformed()
            if (value.isString) malformed()
            return value.content.toIntOrNull() ?: malformed()
        }

        usage = AgentTokenUsage(
            contextTokens = token("total_tokens", usage.contextTokens),
            inputTokens = token("total_input_tokens", usage.inputTokens),
            outputTokens = token("total_output_tokens", usage.outputTokens),
            reasoningTokens = token("total_thought_tokens", usage.reasoningTokens),
            cachedTokens = token("total_cached_tokens", usage.cachedTokens),
        )
    }
}
