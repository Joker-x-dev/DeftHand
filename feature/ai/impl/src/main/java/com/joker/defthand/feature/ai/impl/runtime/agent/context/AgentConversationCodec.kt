package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.providerMessageText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import java.util.UUID

/**
 * 上下文会话编解码。
 *
 * 在冻结的 [ConversationMessage] 与 Provider 归一化消息之间双向转换，并为会话持久化提供统一 JSON 编解码。
 * Provider 返回的助手消息可能携带不透明字段（思考签名块、Responses 输出条目、Gemini 原生步骤），这些字段只在
 * 当前运行内有效，不属于会话快照结构；转换时以 `_context_` 前缀的内部标记保留会话语义字段，其余字段由调用方
 * 通过原始消息保留。
 *
 * 所有 JSON 处理使用 kotlinx.serialization，不依赖其他 JSON 库。
 *
 * @author Joker.X
 */
internal object AgentConversationCodec {

    /** 消息标识内部标记。 */
    private const val MESSAGE_ID_MARKER = "_context_message_id"

    /** 上下文摘要消息标记。 */
    private const val CONTEXT_SUMMARY_MARKER = "_context_summary"

    /** 摘要覆盖用户轮数标记。 */
    private const val COMPACTED_USER_TURNS_MARKER = "_context_compacted_users"

    /** 摘要覆盖轮次序号标记。 */
    private const val SUMMARY_THROUGH_USER_TURN_MARKER = "_context_summary_through_user"

    /** 压缩归档标识标记。 */
    private const val ARCHIVE_ID_MARKER = "_context_archive_id"

    /** 图片内容省略提示。 */
    private const val IMAGE_OMITTED_TEXT = "[图片内容已省略]"

    /** 会话 JSON 编解码配置。 */
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    /**
     * 把会话消息投影为 Provider 请求消息。
     *
     * 内容优先使用多模态 JSON，工具调用与思考内容按字段存在性附加；会话内部标记不会进入业务字段。
     *
     * @param message 会话消息
     * @return 归一化 Provider 消息
     * @author Joker.X
     */
    fun toProviderMessage(message: ConversationMessage): JsonObject = buildJsonObject {
        put("role", message.role)
        if (message.messageId.isNotBlank()) put(MESSAGE_ID_MARKER, message.messageId)
        if (message.contextSummary) put(CONTEXT_SUMMARY_MARKER, true)
        if (message.compactedUserTurns > 0) put(COMPACTED_USER_TURNS_MARKER, message.compactedUserTurns)
        if (message.summaryThroughUserTurn > 0) {
            put(SUMMARY_THROUGH_USER_TURN_MARKER, message.summaryThroughUserTurn)
        }
        if (message.compactionArchiveId.isNotBlank()) put(ARCHIVE_ID_MARKER, message.compactionArchiveId)
        put("content", contentElement(message))
        if (message.toolCallId.isNotBlank()) put("tool_call_id", message.toolCallId)
        if (message.reasoningContent.isNotBlank()) put("reasoning_content", message.reasoningContent)
        toolCallsElement(message.toolCallsJson)?.let { calls -> put("tool_calls", calls) }
    }

    /**
     * 把 Provider 归一化消息还原为会话消息。
     *
     * 非文本内容整体保存为 [ConversationMessage.contentJson]，工具调用数组保存为
     * [ConversationMessage.toolCallsJson]，其余协议字段忽略。
     *
     * @param message 归一化 Provider 消息
     * @return 会话消息
     * @author Joker.X
     */
    fun fromProviderMessage(message: JsonObject): ConversationMessage {
        val content = message["content"]
        val contentText = when (content) {
            null, is JsonNull -> ""
            is JsonPrimitive -> content.contentOrNull.orEmpty()
            else -> ""
        }
        val contentJson = when (content) {
            null, is JsonNull, is JsonPrimitive -> ""
            else -> content.toString()
        }
        return ConversationMessage(
            role = message.stringField("role").orEmpty(),
            content = contentText,
            contentJson = contentJson,
            toolCallId = message.stringField("tool_call_id").orEmpty(),
            reasoningContent = message.stringField("reasoning_content").orEmpty(),
            toolCallsJson = (message["tool_calls"] as? JsonArray)?.toString().orEmpty(),
            contextSummary = message.booleanField(CONTEXT_SUMMARY_MARKER),
            compactedUserTurns = message.intField(COMPACTED_USER_TURNS_MARKER) ?: 0,
            summaryThroughUserTurn = message.intField(SUMMARY_THROUGH_USER_TURN_MARKER) ?: 0,
            messageId = message.stringField(MESSAGE_ID_MARKER).orEmpty(),
            compactionArchiveId = message.stringField(ARCHIVE_ID_MARKER).orEmpty(),
        )
    }

    /**
     * 编码会话消息列表。
     *
     * @param messages 会话消息列表
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(messages: List<ConversationMessage>): String = json.encodeToString(messages)

    /**
     * 解码会话消息列表。
     *
     * @param raw JSON 文本，为空表示无会话
     * @return 会话消息列表，文本为空时返回空列表
     * @throws IllegalArgumentException JSON 结构与会话消息不兼容时
     * @author Joker.X
     */
    fun decode(raw: String?): List<ConversationMessage> =
        if (raw.isNullOrBlank()) emptyList() else json.decodeFromString<List<ConversationMessage>>(raw)

    /**
     * 解析消息携带的工具调用。
     *
     * @param message 会话消息
     * @return 工具调用列表，无工具调用或结构非法时返回空列表
     * @author Joker.X
     */
    fun parseToolCalls(message: ConversationMessage): List<ToolCall> =
        parseToolCalls(message.toolCallsJson)

    /**
     * 解析工具调用 JSON。
     *
     * 重复的调用标识按出现顺序追加序号，保证同一批次内的调用标识唯一，便于工具结果配对。
     *
     * @param raw 工具调用 JSON 文本
     * @return 工具调用列表，结构非法时返回空列表
     * @author Joker.X
     */
    fun parseToolCalls(raw: String): List<ToolCall> {
        if (raw.isBlank()) return emptyList()
        val calls = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            ?: return emptyList()
        val usedIds = mutableSetOf<String>()
        return calls.mapIndexedNotNull { index, element ->
            val call = element as? JsonObject ?: return@mapIndexedNotNull null
            val function = call["function"] as? JsonObject
            val rawId = call.stringField("id").orEmpty().ifBlank { "tool_call_$index" }
            val stableId = if (usedIds.add(rawId)) {
                rawId
            } else {
                generateSequence(1) { it + 1 }
                    .map { suffix -> "${rawId}_$suffix" }
                    .first(usedIds::add)
            }
            ToolCall(
                id = stableId,
                name = function?.stringField("name").orEmpty().ifBlank { "unknown_tool" },
                argumentsJson = argumentsText(function?.get("arguments")),
            )
        }
    }

    /**
     * 生成摘要请求使用的历史文本。
     *
     * 只保留角色、正文、工具名与工具参数，多模态图片折叠为省略提示；旧摘要随历史正文一并进入摘要输入，
     * 由摘要指令负责合并与去重。
     *
     * @param messages 待摘要的历史消息
     * @return 逐行历史文本，无有效内容时为空字符串
     * @author Joker.X
     */
    fun summaryTranscript(messages: List<ConversationMessage>): String {
        val toolNames = buildMap {
            messages.forEach { message ->
                parseToolCalls(message).forEach { call -> put(call.id, call.name) }
            }
        }
        return messages.mapNotNull { message -> summaryText(message, toolNames) }.joinToString("\n")
    }

    /**
     * 读取消息文本。
     *
     * @param message 会话消息
     * @return 正文文本，多模态内容按文本片段拼接，无文本时为省略提示
     * @author Joker.X
     */
    private fun textOf(message: ConversationMessage): String {
        if (message.contentJson.isBlank()) return message.content.trim()
        val element = runCatching { json.parseToJsonElement(message.contentJson) }.getOrNull()
            ?: return message.content.trim()
        val folded = providerMessageText(element).trim()
        return folded.ifBlank { IMAGE_OMITTED_TEXT }
    }

    /**
     * 生成单条消息的摘要输入行。
     *
     * @param message 会话消息
     * @param toolNames 工具调用标识到工具名的映射
     * @return 摘要输入行，无正文也无工具调用时为 null
     * @author Joker.X
     */
    private fun summaryText(
        message: ConversationMessage,
        toolNames: Map<String, String>,
    ): String? {
        val content = textOf(message)
        if (message.role == AgentMessageRoles.TOOL) {
            val name = toolNames[message.toolCallId]?.let { toolName -> "（$toolName）" }.orEmpty()
            return if (content.isBlank()) null else "工具结果$name：$content"
        }
        val calls = parseToolCalls(message)
        if (content.isBlank() && calls.isEmpty()) return null
        val role = when (message.role) {
            AgentMessageRoles.USER -> "用户"
            AgentMessageRoles.ASSISTANT -> "助手"
            AgentMessageRoles.SYSTEM -> "系统"
            else -> message.role
        }
        val toolSuffix = if (calls.isEmpty()) {
            ""
        } else {
            calls.joinToString(separator = "；", prefix = "；调用工具：") { call ->
                "${call.name}(${call.argumentsJson})"
            }
        }
        return "$role：$content$toolSuffix"
    }

    /**
     * 计算消息内容字段。
     *
     * @param message 会话消息
     * @return 多模态内容元素，无多模态内容时返回文本
     * @author Joker.X
     */
    private fun contentElement(message: ConversationMessage): JsonElement {
        if (message.contentJson.isBlank()) return JsonPrimitive(message.content)
        return runCatching { json.parseToJsonElement(message.contentJson) }.getOrNull()
            ?: JsonPrimitive(message.content)
    }

    /**
     * 计算工具调用字段。
     *
     * @param raw 工具调用 JSON 文本
     * @return 工具调用数组，文本为空或不是数组时返回 null
     * @author Joker.X
     */
    private fun toolCallsElement(raw: String): JsonElement? {
        if (raw.isBlank()) return null
        return runCatching { json.parseToJsonElement(raw) }.getOrNull()?.takeIf { it is JsonArray }
    }

    /**
     * 折算工具参数文本。
     *
     * @param element 参数 JSON 元素
     * @return 参数文本，缺失时返回空对象文本
     * @author Joker.X
     */
    private fun argumentsText(element: JsonElement?): String = when (element) {
        null, is JsonNull -> "{}"
        is JsonPrimitive -> element.contentOrNull?.ifBlank { "{}" } ?: "{}"
        else -> element.toString()
    }

    /**
     * 把正文中的 XML 工具调用还原为结构化调用。
     *
     * 部分模型会在正文输出 <tool_call><function=...> 形式；该格式不属于标准 tool_calls，
     * 但语义等价，需要进入同一套执行链并从展示正文中移除。
     *
     * @param text 助手正文
     * @return 工具调用列表，不存在时为 emptyList
     * @author Joker.X
     */
    fun parseTextToolCalls(text: String): List<ToolCall> {
        if (!text.contains("<tool_call")) return emptyList()
        val block = Regex(
            "<tool_call>\\s*<function=([^>]+)>(.*?)</function>\\s*</tool_call>",
            RegexOption.DOT_MATCHES_ALL,
        )
        val parameter = Regex(
            "<parameter=([^>]+)>(.*?)</parameter>",
            RegexOption.DOT_MATCHES_ALL,
        )
        return block.findAll(text).mapNotNull { match ->
            val name = match.groupValues[1].trim()
            if (name.isBlank()) return@mapNotNull null
            val arguments = buildJsonObject {
                parameter.findAll(match.groupValues[2]).forEach { item ->
                    put(item.groupValues[1].trim(), item.groupValues[2].trim())
                }
            }
            ToolCall(
                id = "text-" + UUID.randomUUID(),
                name = name,
                argumentsJson = arguments.toString(),
            )
        }.toList()
    }

    /**
     * 把结构化工具调用编码为标准 tool_calls JSON。
     *
     * @param calls 工具调用
     * @return OpenAI 兼容的 tool_calls 数组
     * @author Joker.X
     */
    fun toolCallsJson(calls: List<ToolCall>): JsonArray = buildJsonArray {
        calls.forEach { call ->
            add(
                buildJsonObject {
                    put("id", call.id)
                    put("type", "function")
                    put(
                        "function",
                        buildJsonObject {
                            put("name", call.name)
                            put("arguments", call.argumentsJson)
                        },
                    )
                },
            )
        }
    }

    /**
     * 读取字符串字段。
     *
     * @param key 字段名
     * @return 字段文本，缺失或非标量时为 null
     * @author Joker.X
     */
    private fun JsonObject.stringField(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    /**
     * 读取布尔字段。
     *
     * @param key 字段名
     * @return 字段布尔值，缺失或非布尔时为 false
     * @author Joker.X
     */
    private fun JsonObject.booleanField(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false

    /**
     * 读取整数字段。
     *
     * @param key 字段名
     * @return 字段整数，缺失或无法解析时为 null
     * @author Joker.X
     */
    private fun JsonObject.intField(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
}
