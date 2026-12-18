package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * OpenAI Chat Completions 协议实现。
 *
 * 覆盖绝大多数 OpenAI 兼容服务商：按模型配置编码请求体、以 SSE 流式接收正文与思考增量、
 * 把流式工具调用参数拼装为完整调用数组，并把响应归一化为统一助手消息。
 * 服务商差异通过来源类型收敛到请求字段，协议实现不按品牌分支。
 *
 * @param agentHttpClient 模型请求客户端
 * @author Joker.X
 */
@Singleton
internal class OpenAiChatCompletionsProvider @Inject constructor(
    private val agentHttpClient: AgentHttpClient,
    private val authorizer: SubscriptionRequestAuthorizer,
) : AgentProviderClient {

    /** 协议类型。 */
    override val providerType: String = ProviderTypes.OPENAI_COMPATIBLE

    /** 协议能力声明。 */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.CHAT_COMPLETIONS,
        streamingText = true,
        streamingToolCalls = true,
        imageInput = true,
        toolResultImages = false,
        strictTools = false,
        parallelToolCalls = false,
    )

    /**
     * 执行一次 Chat Completions 请求。
     *
     * @param request 协议无关的模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 已定稿的助手消息响应
     * @throws AgentModelFailure 服务商返回错误或流未正常结束时
     * @author Joker.X
     */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        val config = request.effectiveConfig
        require(config.openAiEndpointMode == OpenAiEndpointMode.CHAT_COMPLETIONS) {
            "当前 Provider 未配置为 Chat Completions API"
        }
        val url = ProviderUrls.openAiChatCompletionsUrl(config.baseUrl)
        val headers = Headers.Builder()
            .add("Content-Type", JSON_MEDIA_TYPE_HEADER)
            .add("Accept", "text/event-stream")
            .apply {
                if (config.apiKey.isNotBlank() && !ProviderAuthModes.isOAuth(config.authMode)) {
                    add("Authorization", "Bearer ${config.apiKey}")
                }
            }
            .also {
                ProviderRequestHeaders.mergeInto(
                    it,
                    config.baseUrl,
                    config.customHeaders,
                    request.sessionId,
                    authMode = config.authMode,
                    model = config.model,
                )
            }
            .build()

        val requestJson = buildRequestJson(config, request.messages, request.effectiveTools, request.purpose)
        val requestMessages = requestJson.arrayValue("messages") ?: JsonArray(emptyList())
        val existingToolCallIds = ChatToolCallHistory.referencedIds(request.messages) +
            ChatToolCallHistory.referencedIds(requestMessages)
        val httpRequest = Request.Builder()
            .url(url)
            .headers(headers)
            .post(requestJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runControl.throwIfCancelled()
        onEvent(ProviderEvent.RequestStarted)
        val client = agentHttpClient.modelClient(request.purpose)
        return authorizer.execute(
            providerId = config.credentialKey, authMode = config.authMode, request = httpRequest,
            controller = runControl, client = client,
        ) { response ->
            onEvent(ProviderEvent.ResponseHeaders(response.code))
            if (!response.isSuccessful) {
                throw AgentModelFailure.http(
                    response.code,
                    response.peekBody(MAX_ERROR_BODY_BYTES).string(),
                )
            }
            val assistantMessage = readStreamingAssistantMessage(
                response.body.byteStream(),
                runControl,
                existingToolCallIds,
                onEvent,
            )
            onEvent(ProviderEvent.Completed(assistantMessage.stringValue("finish_reason")))
            ProviderResponse(assistantMessage)
        }
    }

    /**
     * 构建 Chat Completions 请求体。
     *
     * 上下文压缩请求允许携带工具声明但禁止调用，其余非对话用途不发布工具；
     * 额外请求体与自定义字段在协议字段之后合并，使用户扩展可以覆盖默认取值。
     *
     * @param config 模型配置
     * @param messages 已投影的对话消息
     * @param tools 已投影的工具声明
     * @param purpose 请求用途
     * @return 请求体
     * @throws AgentModelFailure 自定义请求体不是合法 JSON 对象时
     * @author Joker.X
     */
    internal fun buildRequestJson(
        config: ModelConfig,
        messages: JsonArray,
        tools: JsonArray,
        purpose: ProviderRequestPurpose = ProviderRequestPurpose.CHAT,
    ): JsonObject {
        val sourceType = ProviderSourceRegistry.resolve(config)
        val request = linkedMapOf<String, JsonElement>()
        if (purpose == ProviderRequestPurpose.COMPACTION) {
            mergeExtraBody(request, config.extraBodyJson)
            RequestBodyMerge.mergeCustomBody(request, config.customBody)
            COMPACTION_FORBIDDEN_FIELDS.forEach { request.remove(it) }
            request.putValue("model", config.model)
            request.putValue("stream", true)
            request.putValue("messages", OpenAiRequestMessages.forChatCompletions(messages))
            if (tools.isNotEmpty()) {
                request.putValue("tools", tools)
                request.putValue("tool_choice", "none")
            }
            if (sourceType != ProviderSourceTypes.OPENROUTER) {
                request.putValue("stream_options", buildJsonObject { put("include_usage", true) })
            }
            ProviderReasoning.applyOpenAiCompatibleRequest(request, config)
        } else {
            request.putValue("model", config.model)
            request.putValue("stream", true)
            request.putValue("messages", OpenAiRequestMessages.forChatCompletions(messages))
            if (purpose.allowsTools) {
                request.putValue("tools", tools)
                request.putValue("tool_choice", "auto")
            }
            if (sourceType != ProviderSourceTypes.OPENROUTER) {
                request.putValue("stream_options", buildJsonObject { put("include_usage", true) })
            }
            mergeExtraBody(request, config.extraBodyJson)
            RequestBodyMerge.mergeCustomBody(request, config.customBody)
            ProviderReasoning.applyOpenAiCompatibleRequest(request, config)
        }
        return JsonObject(request)
    }

    /**
     * 读取流式响应并归一化为助手消息。
     *
     * 正文与思考分别累积，正文增量以文本块下发、工具调用参数以独立的工具块下发；
     * 工具调用标识在流结束后统一补齐，保证结束事件与历史引用同一标识。
     *
     * @param stream 响应字节流
     * @param runControl 运行控制入口
     * @param existingToolCallIds 历史消息中已引用的工具调用标识
     * @param onEvent 流式事件回调
     * @return 归一化后的助手消息
     * @throws AgentModelFailure 流内错误、流未正常结束或上下文超限时
     * @author Joker.X
     */
    private fun readStreamingAssistantMessage(
        stream: InputStream,
        runControl: AgentRunControl,
        existingToolCallIds: Set<String>,
        onEvent: (ProviderEvent) -> Unit,
    ): JsonObject {
        val content = StringBuilder()
        val reasoningContent = StringBuilder()
        val toolCalls = linkedMapOf<Int, StreamingToolCall>()
        var usage: AgentTokenUsage? = null
        var sawStreamData = false
        var sawDone = false
        var finishReason: String? = null
        var nextContentIndex = 0
        var activeVisibleBlock: StreamingVisibleBlock? = null

        fun finishActiveVisibleBlock() {
            val block = activeVisibleBlock ?: return
            onEvent(
                ProviderEvent.BlockEnd(
                    kind = block.kind,
                    index = block.contentIndex,
                    content = block.content.toString(),
                ),
            )
            activeVisibleBlock = null
        }

        fun appendVisibleDelta(kind: AgentEvent.AssistantBlockKind, delta: String) {
            if (delta.isEmpty()) return
            val current = activeVisibleBlock
            val block = if (current?.kind == kind) {
                current
            } else {
                if (current != null) {
                    onEvent(
                        ProviderEvent.BlockEnd(
                            kind = current.kind,
                            index = current.contentIndex,
                            content = current.content.toString(),
                        ),
                    )
                }
                StreamingVisibleBlock(kind, nextContentIndex++).also { created ->
                    activeVisibleBlock = created
                    onEvent(ProviderEvent.BlockStart(kind, created.contentIndex))
                }
            }
            block.content.append(delta)
            onEvent(ProviderEvent.BlockDelta(kind, block.contentIndex, delta))
        }

        readProviderSse(stream, runControl) { _, data ->
            val payload = data.trim()
            if (payload == "[DONE]") {
                sawDone = true
                return@readProviderSse false
            }
            // 只把可解析的 JSON 分片计入有效数据，心跳与保活行不影响流完整性判定。
            val chunk = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull()
                ?: return@readProviderSse true
            sawStreamData = true
            throwStreamingErrorIfPresent(chunk)
            parseUsage(chunk)?.let { parsedUsage ->
                usage = parsedUsage
                onEvent(ProviderEvent.Usage(parsedUsage))
            }
            val choice = (chunk.arrayValue("choices")?.firstOrNull()) as? JsonObject
                ?: return@readProviderSse true
            val reason = choice.stringValue("finish_reason")
            if (!reason.isNullOrBlank() && reason != "null") finishReason = reason
            if (reason == "error") {
                throw AgentModelFailure("PROVIDER_STREAM_ABORTED", false, "模型接口以 error 结束本轮响应。")
            }
            val delta = choice.objectValue("delta") ?: JsonObject(emptyMap())
            val reasoningDelta = visibleReasoningDelta(delta)
            if (reasoningDelta.isNotEmpty()) {
                reasoningContent.append(reasoningDelta)
                appendVisibleDelta(AgentEvent.AssistantBlockKind.THINKING, reasoningDelta)
            }
            if (!delta.isMissingOrNull("content")) {
                val text = delta.stringValue("content").orEmpty()
                if (text.isNotEmpty()) {
                    content.append(text)
                    appendVisibleDelta(AgentEvent.AssistantBlockKind.TEXT, text)
                }
            }
            val deltaToolCalls = delta.arrayValue("tool_calls") ?: JsonArray(emptyList())
            if (deltaToolCalls.isNotEmpty()) finishActiveVisibleBlock()
            deltaToolCalls.forEachIndexed { position, element ->
                val item = element as? JsonObject ?: return@forEachIndexed
                val index = item.intValue("index") ?: position
                val call = toolCalls.getOrPut(index) {
                    StreamingToolCall(index = index, contentIndex = nextContentIndex++).also { created ->
                        onEvent(
                            ProviderEvent.BlockStart(
                                kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                                index = created.contentIndex,
                            ),
                        )
                    }
                }
                if (!item.isMissingOrNull("id")) {
                    item.stringValue("id")?.takeIf { it.isNotBlank() }?.let { call.id = it }
                }
                if (!item.isMissingOrNull("type")) {
                    call.type = item.stringValue("type").orEmpty().ifBlank { "function" }
                }
                val function = item.objectValue("function")
                val nameDelta = function?.let { if (it.isMissingOrNull("name")) "" else it.stringValue("name").orEmpty() }
                    .orEmpty()
                val argsDelta = function?.let {
                    if (it.isMissingOrNull("arguments")) "" else it.stringValue("arguments").orEmpty()
                }.orEmpty()
                if (nameDelta.isNotEmpty()) call.name.append(nameDelta)
                if (argsDelta.isNotEmpty()) {
                    call.arguments.append(argsDelta)
                    onEvent(
                        ProviderEvent.BlockDelta(
                            kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                            index = call.contentIndex,
                            delta = argsDelta,
                        ),
                    )
                }
            }
            if (finishReason != null) finishActiveVisibleBlock()
            true
        }

        if (!sawStreamData) throw AgentModelFailure.incompleteStream("模型接口未返回 SSE data chunk")
        if (!sawDone && finishReason == null) {
            throw AgentModelFailure.incompleteStream("模型接口 SSE 流未正常结束")
        }

        finishActiveVisibleBlock()
        resolveToolCallIds(toolCalls.values, existingToolCallIds)
        toolCalls.values.sortedBy { it.contentIndex }.forEach { call ->
            onEvent(
                ProviderEvent.BlockEnd(
                    kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                    index = call.contentIndex,
                    blockId = call.id,
                    name = call.name.toString().ifBlank { null },
                    content = call.arguments.toString(),
                ),
            )
        }

        return buildJsonObject {
            put("role", AgentMessageRoles.ASSISTANT)
            put("content", content.toString())
            put("reasoning_content", reasoningContent.toString())
            put("finish_reason", finishReason.orEmpty())
            usage?.let { put("usage", it.toJson()) }
            if (toolCalls.isNotEmpty()) {
                putJsonArray("tool_calls") {
                    toolCalls.values.sortedBy { it.index }.forEach { call -> add(call.toJson()) }
                }
            }
        }
    }

    /**
     * 补齐流式工具调用标识。
     *
     * 服务端已提供的标识原样保留；缺失或与历史冲突的标识重新生成，生成值同时避开历史引用，
     * 保证结束事件、历史与后续工具结果使用同一标识。
     *
     * @param calls 本次响应中的工具调用
     * @param existingToolCallIds 历史消息中已引用的标识
     * @author Joker.X
     */
    private fun resolveToolCallIds(calls: Collection<StreamingToolCall>, existingToolCallIds: Set<String>) {
        if (calls.isEmpty()) return
        val reservedIds = existingToolCallIds.toMutableSet().apply {
            calls.mapNotNullTo(this) { it.id }
        }
        val assignedIds = existingToolCallIds.toMutableSet()
        val prefix = "call_defthand_${UUID.randomUUID().toString().replace("-", "")}_"
        var nextId = 0
        calls.sortedBy { it.index }.forEach { call ->
            if (call.id?.let(assignedIds::add) != true) {
                var generated: String
                do {
                    generated = "${prefix}${nextId++}"
                } while (!reservedIds.add(generated))
                call.id = generated
                assignedIds += generated
            }
        }
    }

    /**
     * 提取可见思考增量。
     *
     * 同一分片的纯文本字段与结构化明细可能重复携带相同思考，只消费一种表示。
     *
     * @param delta 流式增量对象
     * @return 思考增量文本
     * @author Joker.X
     */
    private fun visibleReasoningDelta(delta: JsonObject): String {
        for (key in listOf("reasoning_content", "reasoning")) {
            delta.stringValue(key)?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val details = delta.arrayValue("reasoning_details") ?: return ""
        return buildString {
            details.forEach { element ->
                val detail = element as? JsonObject ?: return@forEach
                val key = when (detail.stringValue("type")) {
                    "reasoning.text" -> "text"
                    "reasoning.summary" -> "summary"
                    else -> return@forEach
                }
                detail.stringValue(key)?.let { append(it) }
            }
        }
    }

    /**
     * 合并服务商额外请求体。
     *
     * @param request 请求构建器
     * @param extraBodyJson 额外请求体 JSON 文本
     * @throws AgentModelFailure 文本不是合法 JSON 对象时
     * @author Joker.X
     */
    private fun mergeExtraBody(request: MutableMap<String, JsonElement>, extraBodyJson: String) {
        if (extraBodyJson.isBlank()) return
        val extraBody = runCatching {
            Json.parseToJsonElement(extraBodyJson).jsonObject
        }.getOrElse {
            throw AgentModelFailure(
                "INVALID_EXTRA_BODY",
                false,
                "自定义请求体不是合法 JSON 对象，请检查服务商配置。",
            )
        }
        extraBody.forEach { (key, value) -> request[key] = value }
    }

    /**
     * 抛出流内错误。
     *
     * @param chunk 流式分片
     * @throws AgentModelFailure 分片携带错误对象时
     * @author Joker.X
     */
    private fun throwStreamingErrorIfPresent(chunk: JsonObject) {
        val streamError = chunk.objectValue("error") ?: return
        val code = streamError.stringValue("code")?.takeIf { it.isNotBlank() && it != "null" }
        val errorType = streamError.objectValue("metadata")
            ?.stringValue("error_type")
            ?.takeIf { it.isNotBlank() && it != "null" }
        val context = listOfNotNull(
            code?.let { "code=$it" },
            errorType?.let { "type=$it" },
        ).joinToString(", ")
        val message = streamError.stringValue("message")
            .orEmpty()
            .ifBlank { "未提供错误信息" }
            .compactError()
        throw AgentModelFailure.stream(
            streamError,
            "模型接口 SSE 返回错误${context.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}：$message",
        )
    }

    /**
     * 解析 Token 用量。
     *
     * 兼容各端点对缓存命中与思考 Token 的不同字段命名，服务商未上报的字段保持未知。
     *
     * @param chunk 流式分片
     * @return 用量数据，分片不含用量时为 null
     * @author Joker.X
     */
    private fun parseUsage(chunk: JsonObject): AgentTokenUsage? {
        val usage = chunk.objectValue("usage") ?: return null
        val cacheMiss = usage.firstIntValue("prompt_cache_miss_tokens")
        val explicitCached = usage.nestedIntValue("prompt_tokens_details", childKey = "cached_tokens")
            ?: usage.firstIntValue("cache_read_input_tokens", "prompt_cache_hit_tokens", "cached_tokens")
        val rawInput = usage.firstIntValue("prompt_tokens", "input_tokens")
            ?: if (explicitCached != null && cacheMiss != null) explicitCached + cacheMiss else null
        val resolvedCached = explicitCached
            ?: if (rawInput != null && cacheMiss != null) {
                (rawInput - cacheMiss).coerceAtLeast(0)
            } else {
                null
            }
        val cacheWrite = usage.nestedIntValue("prompt_tokens_details", childKey = "cache_write_tokens")
            ?: usage.firstIntValue("cache_creation_input_tokens", "cache_write_tokens")
        return AgentTokenUsage(
            contextTokens = usage.firstIntValue("total_tokens"),
            inputTokens = rawInput,
            outputTokens = usage.firstIntValue("completion_tokens", "output_tokens"),
            reasoningTokens = usage.nestedIntValue(
                "completion_tokens_details",
                "output_tokens_details",
                childKey = "reasoning_tokens",
            ),
            // 各端点缓存字段不同：OpenAI 嵌套在 prompt_tokens_details，DeepSeek 用 prompt_cache_hit_tokens，
            // 部分端点直接放在顶层 cached_tokens。
            cachedTokens = resolvedCached,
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
        contextTokens?.let { put("total_tokens", it) }
        inputTokens?.let { put("input_tokens", it) }
        outputTokens?.let { put("output_tokens", it) }
        reasoningTokens?.let { put("reasoning_tokens", it) }
        cachedTokens?.let { put("cached_tokens", it) }
        cacheWriteTokens?.let { put("cache_write_tokens", it) }
    }

    /**
     * 压缩错误文本长度。
     *
     * @return 单行且长度受限的错误文本
     * @author Joker.X
     */
    private fun String.compactError(): String =
        replace('\n', ' ')
            .replace('\r', ' ')
            .let { if (it.length > MAX_ERROR_CHARS) it.take(MAX_ERROR_CHARS) + "..." else it }

    /** 本次响应中累积的工具调用。 */
    private data class StreamingToolCall(
        val index: Int,
        val contentIndex: Int,
        var id: String? = null,
        var type: String = "function",
        val name: StringBuilder = StringBuilder(),
        val arguments: StringBuilder = StringBuilder(),
    ) {

        /**
         * 投影为兼容协议的工具调用对象。
         *
         * @return 工具调用 JSON 对象
         * @author Joker.X
         */
        fun toJson(): JsonObject = buildJsonObject {
            put("id", requireNotNull(id))
            put("type", type.ifBlank { "function" })
            putJsonObject("function") {
                put("name", name.toString().trim())
                put("arguments", arguments.toString())
            }
        }
    }

    /** 连续下发的可见输出块。 */
    private data class StreamingVisibleBlock(
        val kind: AgentEvent.AssistantBlockKind,
        val contentIndex: Int,
        val content: StringBuilder = StringBuilder(),
    )

    private companion object {

        /** 错误文本最大字符数。 */
        const val MAX_ERROR_CHARS = 600

        /** 错误响应体最多读取字节数。 */
        const val MAX_ERROR_BODY_BYTES = 16_384L

        /** JSON 请求内容类型。 */
        const val JSON_MEDIA_TYPE_HEADER = "application/json; charset=utf-8"

        /** 请求体媒体类型。 */
        val JSON_MEDIA_TYPE = JSON_MEDIA_TYPE_HEADER.toMediaType()

        /** 上下文压缩请求必须剔除的字段。 */
        val COMPACTION_FORBIDDEN_FIELDS = setOf(
            "model", "stream", "messages", "input", "instructions", "system",
            "system_instruction", "tools", "tool_choice", "stream_options",
        )
    }
}
