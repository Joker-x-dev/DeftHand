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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Anthropic Messages 流式响应解析。
 *
 * 按内容块序号累积正文、思考与工具参数：正文与思考增量直接下发为可见输出块，
 * 工具参数以 JSON 片段累积，块结束时下发完整参数。
 *
 * 工具回合要求思考块携带签名，缺少签名时服务端会拒绝下一轮请求，因此工具回合缺少签名视为流未正常结束。
 * 签名块与原始内容块只在当前运行内回放，附加在助手消息上供下一轮请求复用。
 *
 * @param onEvent 流式事件回调
 * @author Joker.X
 */
internal class AnthropicMessagesStream(
    private val onEvent: (ProviderEvent) -> Unit,
) {

    /** 已累积的正文。 */
    private val content = StringBuilder()

    /** 已累积的思考内容。 */
    private val reasoning = StringBuilder()

    /** 按序号排列的内容块。 */
    private val blocks = LinkedHashMap<Int, AnthropicBlock>()

    /** 是否收到消息结束事件。 */
    private var sawMessageStop = false

    /** 结束原因。 */
    private var finishReason: String? = null

    /** 结束详情。 */
    private var stopDetails: JsonObject? = null

    /** 已累积的用量。 */
    private var usage: AgentTokenUsage? = null

    /**
     * 读取响应流并归一化为助手消息。
     *
     * @param stream 响应字节流
     * @param runControl 运行控制入口
     * @return 归一化后的助手消息
     * @throws AgentModelFailure 流内错误、流未正常结束或工具回合缺少思考签名时
     * @author Joker.X
     */
    fun read(stream: InputStream, runControl: AgentRunControl): JsonObject {
        readProviderSse(stream, runControl) { event, data -> accept(event, data.trim()) }
        if (!sawMessageStop) throw AgentModelFailure.incompleteStream("Anthropic SSE 流未正常结束")
        if (blocks.values.any { it.type in VISIBLE_BLOCK_TYPES && !it.stopped }) {
            throw AgentModelFailure.incompleteStream("Anthropic SSE 内容块未正常结束")
        }
        val toolCalls = blocks.values
            .filter { it.type == BLOCK_TOOL_USE && it.name.isNotBlank() }
            .sortedBy { it.index }
        if (toolCalls.isNotEmpty() && blocks.values.any { it.type == BLOCK_THINKING && it.signature.isEmpty() }) {
            throw AgentModelFailure.incompleteStream("Anthropic SSE 工具回合缺少思考签名")
        }

        val toolCallIds = toolCalls
            .mapIndexed { position, block -> block.index to block.id.ifBlank { "tool_call_$position" } }
            .toMap()
        val assistant = buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", content.toString())
            put("reasoning_content", reasoning.toString())
            put("finish_reason", finishReason.orEmpty())
            usage?.let { put("usage", it.toJson()) }
            stopDetails?.let { put("stop_details", it) }
            if (toolCalls.isNotEmpty()) {
                putJsonArray("tool_calls") {
                    toolCalls.forEachIndexed { position, block ->
                        add(block.toToolCallJson(position))
                    }
                }
            }
        }
        if (toolCalls.isEmpty()) return assistant
        return ProviderEphemeralState.attachAnthropicContentBlocks(
            assistant,
            JsonArray(
                blocks.values.sortedBy { it.index }
                    .mapNotNull { block -> block.toContentBlockJson(toolCallIds[block.index]) },
            ),
        )
    }

    /**
     * 处理单个 SSE 事件。
     *
     * @param event SSE 事件名
     * @param payload 事件数据文本
     * @return 是否继续读取
     * @throws AgentModelFailure 事件携带错误或数据无法解析时
     * @author Joker.X
     */
    private fun accept(event: String, payload: String): Boolean {
        if (payload == SSE_DONE) {
            sawMessageStop = true
            return false
        }
        val json = runCatching {
            Json.parseToJsonElement(payload).jsonObject
        }.getOrElse {
            throw AgentModelFailure.incompleteStream("Anthropic SSE 事件无法解析")
        }
        when (val type = json.stringValue("type").orEmpty().ifBlank { event }) {
            EVENT_ERROR -> throw AgentModelFailure.stream(
                json.objectValue("error") ?: JsonObject(emptyMap()),
                "Anthropic SSE 返回错误",
            )
            EVENT_MESSAGE_START ->
                mergeUsage(parseUsage(json.objectValue("message")?.objectValue("usage")))
            EVENT_CONTENT_BLOCK_START -> startBlock(json)
            EVENT_CONTENT_BLOCK_DELTA -> applyDelta(json)
            EVENT_CONTENT_BLOCK_STOP -> stopBlock(json)
            EVENT_MESSAGE_DELTA -> {
                val delta = json.objectValue("delta")
                finishReason = delta?.stringValue("stop_reason")
                    ?.takeIf { it.isNotBlank() }
                    ?: finishReason
                stopDetails = delta?.objectValue("stop_details") ?: stopDetails
                mergeUsage(parseUsage(json.objectValue("usage")))
            }
            EVENT_MESSAGE_STOP -> sawMessageStop = true
            else -> Unit
        }
        return !sawMessageStop
    }

    /**
     * 处理内容块开始。
     *
     * @param json 事件对象
     * @author Joker.X
     */
    private fun startBlock(json: JsonObject) {
        val index = json.intValue("index") ?: 0
        val raw = json.objectValue("content_block") ?: JsonObject(emptyMap())
        val block = AnthropicBlock(
            index = index,
            type = raw.stringValue("type").orEmpty(),
            id = raw.stringValue("id").orEmpty(),
            name = raw.stringValue("name").orEmpty(),
            initialContent = raw,
            signature = StringBuilder(raw.stringValue("signature").orEmpty()),
        )
        raw.objectValue("input")
            ?.takeIf { it.isNotEmpty() }
            ?.let { block.arguments.append(it.toString()) }
        blocks[index] = block
        when (block.type) {
            BLOCK_TEXT -> {
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, index))
                appendVisibleDelta(block, raw.stringValue("text").orEmpty())
            }
            BLOCK_THINKING -> {
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.THINKING, index))
                appendVisibleDelta(block, raw.stringValue("thinking").orEmpty())
            }
            BLOCK_TOOL_USE -> onEvent(
                ProviderEvent.BlockStart(
                    kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                    index = index,
                    blockId = block.id.ifBlank { null },
                    name = block.name.ifBlank { null },
                ),
            )
        }
    }

    /**
     * 处理内容块增量。
     *
     * @param json 事件对象
     * @author Joker.X
     */
    private fun applyDelta(json: JsonObject) {
        val index = json.intValue("index") ?: 0
        val delta = json.objectValue("delta") ?: JsonObject(emptyMap())
        when (delta.stringValue("type")) {
            DELTA_TEXT -> appendVisibleDelta(
                blocks.getOrPut(index) { AnthropicBlock(index = index, type = BLOCK_TEXT) },
                delta.stringValue("text").orEmpty(),
            )
            DELTA_THINKING -> appendVisibleDelta(
                blocks.getOrPut(index) { AnthropicBlock(index = index, type = BLOCK_THINKING) },
                delta.stringValue("thinking").orEmpty(),
            )
            DELTA_SIGNATURE -> blocks[index]?.signature
                ?.append(delta.stringValue("signature").orEmpty())
            DELTA_INPUT_JSON -> {
                val partial = delta.stringValue("partial_json").orEmpty()
                if (partial.isNotEmpty()) {
                    val block = blocks.getOrPut(index) {
                        AnthropicBlock(index = index, type = BLOCK_TOOL_USE)
                    }
                    block.arguments.append(partial)
                    onEvent(
                        ProviderEvent.BlockDelta(
                            kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                            index = index,
                            delta = partial,
                        ),
                    )
                }
            }
        }
    }

    /**
     * 处理内容块结束。
     *
     * @param json 事件对象
     * @author Joker.X
     */
    private fun stopBlock(json: JsonObject) {
        val index = json.intValue("index") ?: 0
        val block = blocks[index] ?: return
        if (block.stopped) return
        block.stopped = true
        val kind = when (block.type) {
            BLOCK_TEXT -> AgentEvent.AssistantBlockKind.TEXT
            BLOCK_THINKING -> AgentEvent.AssistantBlockKind.THINKING
            BLOCK_TOOL_USE -> AgentEvent.AssistantBlockKind.TOOL_CALL
            else -> return
        }
        onEvent(
            ProviderEvent.BlockEnd(
                kind = kind,
                index = index,
                blockId = block.id.ifBlank { null },
                name = block.name.ifBlank { null },
                content = block.content(),
            ),
        )
    }

    /**
     * 追加可见增量。
     *
     * @param block 内容块
     * @param text 增量文本
     * @author Joker.X
     */
    private fun appendVisibleDelta(block: AnthropicBlock, text: String) {
        if (text.isEmpty()) return
        val kind = when (block.type) {
            BLOCK_TEXT -> {
                block.text.append(text)
                content.append(text)
                AgentEvent.AssistantBlockKind.TEXT
            }
            BLOCK_THINKING -> {
                block.thinking.append(text)
                reasoning.append(text)
                AgentEvent.AssistantBlockKind.THINKING
            }
            else -> return
        }
        onEvent(ProviderEvent.BlockDelta(kind, block.index, text))
    }

    /**
     * 合并并下发用量。
     *
     * @param delta 本次事件的用量
     * @author Joker.X
     */
    private fun mergeUsage(delta: AgentTokenUsage?) {
        delta ?: return
        val merged = usage?.mergedWith(delta) ?: delta
        usage = merged
        onEvent(ProviderEvent.Usage(merged, merged.contextTokens))
    }

    /**
     * 合并后到的用量字段。
     *
     * message_start 给出输入用量，message_delta 给出累计输出，兼容端点只在后者补发部分字段；
     * 后到的非空字段覆盖先到的，避免输出用量清空输入与上下文占用。
     *
     * @param later 后到的用量
     * @return 合并后的用量
     * @author Joker.X
     */
    private fun AgentTokenUsage.mergedWith(later: AgentTokenUsage): AgentTokenUsage = AgentTokenUsage(
        contextTokens = later.contextTokens ?: contextTokens,
        inputTokens = later.inputTokens ?: inputTokens,
        outputTokens = later.outputTokens ?: outputTokens,
        reasoningTokens = later.reasoningTokens ?: reasoningTokens,
        cachedTokens = later.cachedTokens ?: cachedTokens,
        cacheWriteTokens = later.cacheWriteTokens ?: cacheWriteTokens,
    )

    /**
     * 解析 Token 用量。
     *
     * Anthropic 不返回总 Token 数；本次请求实际占用的上下文是未缓存输入与缓存读写之和，
     * 自动压缩与用量展示都以它为准。
     *
     * @param usage 用量对象
     * @return 用量数据，未上报时返回 null
     * @author Joker.X
     */
    private fun parseUsage(usage: JsonObject?): AgentTokenUsage? {
        usage ?: return null
        val input = usage.intValue("input_tokens")
        val cacheRead = usage.intValue("cache_read_input_tokens")
        val cacheWrite = usage.intValue("cache_creation_input_tokens")
        return AgentTokenUsage(
            contextTokens = input?.let { it + (cacheRead ?: 0) + (cacheWrite ?: 0) },
            inputTokens = input,
            outputTokens = usage.intValue("output_tokens"),
            reasoningTokens = usage.intValue("thinking_output_tokens"),
            cachedTokens = cacheRead,
            cacheWriteTokens = cacheWrite,
        ).takeUnless { it.isEmpty }
    }

    /**
     * 投影用量为兼容协议字段。
     *
     * @return 用量 JSON 对象
     * @author Joker.X
     */
    private fun AgentTokenUsage.toJson(): JsonObject = buildJsonObject {
        inputTokens?.let { put("input_tokens", it) }
        outputTokens?.let { put("output_tokens", it) }
        reasoningTokens?.let { put("reasoning_tokens", it) }
        cachedTokens?.let { put("cached_tokens", it) }
        cacheWriteTokens?.let { put("cache_write_tokens", it) }
    }

    /** 单次响应中的内容块。 */
    private data class AnthropicBlock(
        val index: Int,
        var type: String = "",
        var id: String = "",
        var name: String = "",
        var stopped: Boolean = false,
        val initialContent: JsonObject = JsonObject(emptyMap()),
        val signature: StringBuilder = StringBuilder(),
        val text: StringBuilder = StringBuilder(),
        val thinking: StringBuilder = StringBuilder(),
        val arguments: StringBuilder = StringBuilder(),
    ) {

        /**
         * 返回块的完整文本。
         *
         * @return 正文、思考或工具参数文本
         * @author Joker.X
         */
        fun content(): String = when (type) {
            BLOCK_TEXT -> text.toString()
            BLOCK_THINKING -> thinking.toString()
            else -> arguments.toString()
        }

        /**
         * 投影为可回放的内容块。
         *
         * @param toolCallId 工具调用标识
         * @return 内容块，不可回放的块类型为 null
         * @author Joker.X
         */
        fun toContentBlockJson(toolCallId: String?): JsonObject? = when (type) {
            BLOCK_TEXT -> JsonObject(initialContent + ("text" to JsonPrimitive(text.toString())))
            BLOCK_THINKING -> {
                val withThinking = initialContent + ("thinking" to JsonPrimitive(thinking.toString()))
                if (signature.isNotEmpty()) {
                    JsonObject(withThinking + ("signature" to JsonPrimitive(signature.toString())))
                } else {
                    JsonObject(withThinking.filterKeys { it != "signature" })
                }
            }
            BLOCK_REDACTED_THINKING -> initialContent
            BLOCK_TOOL_USE -> JsonObject(
                initialContent +
                    ("id" to JsonPrimitive(toolCallId ?: id)) +
                    ("name" to JsonPrimitive(name)) +
                    ("input" to parseJsonObject(arguments.toString())),
            )
            else -> null
        }

        /**
         * 投影为统一工具调用结构。
         *
         * @param position 工具调用序号
         * @return 工具调用对象
         * @author Joker.X
         */
        fun toToolCallJson(position: Int): JsonObject = buildJsonObject {
            put("id", id.ifBlank { "tool_call_$position" })
            put("type", "function")
            put(
                "function",
                buildJsonObject {
                    put("name", name)
                    put("arguments", arguments.toString().ifBlank { "{}" })
                },
            )
        }
    }

    private companion object {

        /** SSE 结束标记。 */
        const val SSE_DONE = "[DONE]"

        /** 正文块类型。 */
        const val BLOCK_TEXT = "text"

        /** 思考块类型。 */
        const val BLOCK_THINKING = "thinking"

        /** 加密思考块类型。 */
        const val BLOCK_REDACTED_THINKING = "redacted_thinking"

        /** 工具调用块类型。 */
        const val BLOCK_TOOL_USE = "tool_use"

        /** 需要正常结束的内容块类型。 */
        val VISIBLE_BLOCK_TYPES = setOf(BLOCK_TEXT, BLOCK_THINKING, BLOCK_REDACTED_THINKING, BLOCK_TOOL_USE)

        /** 事件类型：错误。 */
        const val EVENT_ERROR = "error"

        /** 事件类型：消息开始。 */
        const val EVENT_MESSAGE_START = "message_start"

        /** 事件类型：内容块开始。 */
        const val EVENT_CONTENT_BLOCK_START = "content_block_start"

        /** 事件类型：内容块增量。 */
        const val EVENT_CONTENT_BLOCK_DELTA = "content_block_delta"

        /** 事件类型：内容块结束。 */
        const val EVENT_CONTENT_BLOCK_STOP = "content_block_stop"

        /** 事件类型：消息增量。 */
        const val EVENT_MESSAGE_DELTA = "message_delta"

        /** 事件类型：消息结束。 */
        const val EVENT_MESSAGE_STOP = "message_stop"

        /** 增量类型：正文。 */
        const val DELTA_TEXT = "text_delta"

        /** 增量类型：思考。 */
        const val DELTA_THINKING = "thinking_delta"

        /** 增量类型：思考签名。 */
        const val DELTA_SIGNATURE = "signature_delta"

        /** 增量类型：工具参数片段。 */
        const val DELTA_INPUT_JSON = "input_json_delta"
    }
}

/**
 * 解析工具参数 JSON。
 *
 * @param raw 参数 JSON 文本
 * @return 参数对象，无法解析时为空对象
 * @author Joker.X
 */
private fun parseJsonObject(raw: String): JsonObject =
    runCatching {
        Json.parseToJsonElement(raw.ifBlank { "{}" }).jsonObject
    }.getOrDefault(JsonObject(emptyMap()))
