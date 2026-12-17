package com.joker.defthand.feature.ai.impl.runtime.debug

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.model.AiConversation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * 调试页数据格式化。
 *
 * 把消息行、会话信息与运行记录整理为可读文本；消息字段保留数据库原始列名与取值，
 * JSON 字段仅在体积可控时格式化缩进，避免大报文拖慢页面绘制。
 *
 * @author Joker.X
 */
internal object AgentDebugFormatter {

    /** 允许格式化缩进的 JSON 文本长度上限。 */
    private const val PRETTY_JSON_LIMIT = 20_000

    /** 单段原始数据展示的最大字符数。 */
    private const val PAYLOAD_LIMIT = 80_000

    private val prettyJson = Json { prettyPrint = true }

    /**
     * 提取消息行在调试页展示的字段。
     *
     * 字段按数据库列名与值成对返回，跳过默认空值与空 JSON 数组。
     *
     * @param message 消息行
     * @return 非默认字段列表
     * @author Joker.X
     */
    fun messageFields(message: AiMessageEntity): List<Pair<String, String>> {
        val fields = mutableListOf<Pair<String, String>>()
        fields += "id" to message.id
        fields += "conversationId" to message.conversationId
        fields += "sortIndex" to message.sortIndex.toString()
        fields += "type" to message.type
        message.content.takeIf { it.isNotEmpty() }?.let { fields += "content" to it }
        message.reasoningContent.takeIf { it.isNotEmpty() }?.let { fields += "reasoningContent" to it }
        message.contentJson.takeIf { it.isNotEmpty() }?.let { fields += "contentJson" to formatJson(it) }
        message.toolCallId?.takeIf { it.isNotEmpty() }?.let { fields += "toolCallId" to it }
        message.toolCallsJson.takeIf { it.isNotEmpty() && it != "[]" }?.let {
            fields += "toolCallsJson" to formatJson(it)
        }
        if (message.contextSummary) fields += "contextSummary" to "true"
        if (message.compactedUserTurns != 0) {
            fields += "compactedUserTurns" to message.compactedUserTurns.toString()
        }
        if (message.summaryThroughUserTurn != 0) {
            fields += "summaryThroughUserTurn" to message.summaryThroughUserTurn.toString()
        }
        message.compactionArchiveId.takeIf { it.isNotEmpty() }?.let {
            fields += "compactionArchiveId" to it
        }
        message.status.takeIf { it.isNotEmpty() }?.let { fields += "status" to it }
        if (message.isEdited) fields += "isEdited" to "true"
        message.imagesJson.takeIf { it.isNotEmpty() && it != "[]" }?.let {
            fields += "imagesJson" to formatJson(it)
        }
        message.imagePath?.takeIf { it.isNotEmpty() }?.let { fields += "imagePath" to it }
        if (message.imageCount != 0) fields += "imageCount" to message.imageCount.toString()
        message.toolName?.takeIf { it.isNotEmpty() }?.let { fields += "toolName" to it }
        message.toolStatus?.takeIf { it.isNotEmpty() }?.let { fields += "toolStatus" to it }
        message.argumentsSummary?.takeIf { it.isNotEmpty() }?.let {
            fields += "argumentsSummary" to formatJson(it)
        }
        message.resultSummary?.takeIf { it.isNotEmpty() }?.let {
            fields += "resultSummary" to formatJson(it)
        }
        message.toolsJson.takeIf { it.isNotEmpty() && it != "[]" }?.let {
            fields += "toolsJson" to formatJson(it)
        }
        message.contextTokens?.let { fields += "contextTokens" to it.toString() }
        message.inputTokens?.let { fields += "inputTokens" to it.toString() }
        message.outputTokens?.let { fields += "outputTokens" to it.toString() }
        message.reasoningTokens?.let { fields += "reasoningTokens" to it.toString() }
        message.cachedTokens?.let { fields += "cachedTokens" to it.toString() }
        message.cacheWriteTokens?.let { fields += "cacheWriteTokens" to it.toString() }
        message.stepCount?.let { fields += "stepCount" to it.toString() }
        message.llmMs?.let { fields += "llmMs" to it.toString() }
        message.toolMs?.let { fields += "toolMs" to it.toString() }
        message.ttftMs?.let { fields += "ttftMs" to it.toString() }
        message.ttftSteps?.let { fields += "ttftSteps" to it.toString() }
        message.decodeMs?.let { fields += "decodeMs" to it.toString() }
        message.decodeTokens?.let { fields += "decodeTokens" to it.toString() }
        message.elapsedSeconds?.let { fields += "elapsedSeconds" to it.toString() }
        fields += "createdAt" to formatDateTime(message.createdAt)
        return fields
    }

    /**
     * 格式化 JSON 文本。
     *
     * 非 JSON 文本原样返回；超过长度上限的 JSON 保持紧凑，防止单条文本过大影响绘制。
     *
     * @param raw 原始文本
     * @return 展示文本
     * @author Joker.X
     */
    fun formatJson(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return raw
        val first = text.first()
        if ((first != '{' && first != '[') || text.length > PRETTY_JSON_LIMIT) return raw
        return runCatching {
            prettyJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(text))
        }.getOrDefault(raw)
    }

    /**
     * 格式化单条运行记录详情。
     *
     * @param record 调试记录
     * @return 展示文本
     * @author Joker.X
     */
    fun formatTraceDetail(record: AgentDebugTrace.Record): String = formatJson(record.detail)

    /**
     * 格式化可能超长的原始数据。
     *
     * 超过展示上限时截断并附带截断提示，避免超大报文拖慢页面绘制。
     *
     * @param raw 原始文本
     * @param limit 最大字符数
     * @return 展示文本
     * @author Joker.X
     */
    fun formatPayload(raw: String, limit: Int = PAYLOAD_LIMIT): String {
        val text = if (raw.length <= limit) raw else raw.take(limit) + "\n…（已截断）"
        return formatJson(text)
    }

    /**
     * 格式化字符数量为易读文本。
     *
     * @param chars 字符数
     * @return 字符数文本
     * @author Joker.X
     */
    fun formatCharCount(chars: Int): String = when {
        chars >= 10_000 -> String.format(Locale.getDefault(), "%.1f 万字符", chars / 10_000.0)
        else -> chars.toString() + " 字符"
    }

    /**
     * 导出整段会话调试文本。
     *
     * @param conversation 当前会话信息，未加载到时为 null
     * @param conversationId 当前会话标识
     * @param messages 当前会话的全部消息行
     * @param traces 当前会话的运行期原始记录
     * @return 便于复制或保存的纯文本
     * @author Joker.X
     */
    fun exportConversation(
        conversation: AiConversation?,
        conversationId: String?,
        messages: List<AiMessageEntity>,
        traces: List<AgentDebugTrace.Record>,
    ): String = buildString {
        appendLine("===== 会话 =====")
        appendLine("conversationId: " + (conversationId ?: ""))
        if (conversation != null) {
            appendLine("title: " + conversation.title)
            appendLine("createdAt: " + formatDateTime(conversation.createdAt))
            appendLine("updatedAt: " + formatDateTime(conversation.updatedAt))
            appendLine("messageCount: " + conversation.messageCount)
            appendLine("status: " + conversation.status)
            if (conversation.preview.isNotBlank()) appendLine("preview: " + conversation.preview)
        }
        appendLine()
        appendLine("===== 消息记录（" + messages.size + "） =====")
        messages.forEach { message ->
            appendLine(formatMessage(message))
            appendLine()
        }
        appendLine("===== 运行原始数据（" + traces.size + "） =====")
        traces.forEach { record ->
            appendLine(formatTrace(record))
            appendLine()
        }
    }

    /**
     * 格式化单条消息行。
     *
     * @param message 消息行
     * @return 纯文本
     * @author Joker.X
     */
    fun formatMessage(message: AiMessageEntity): String = buildString {
        append("消息 #").append(message.sortIndex).append(" ").append(message.type).append(" ").append(message.status)
        appendLine()
        messageFields(message).forEach { (name, value) ->
            append(name).append(": ")
            if (value.contains('\n')) {
                appendLine()
                append(value)
                appendLine()
            } else {
                appendLine(value)
            }
        }
    }

    /**
     * 格式化单条运行记录。
     *
     * @param record 调试记录
     * @return 纯文本
     * @author Joker.X
     */
    fun formatTrace(record: AgentDebugTrace.Record): String = buildString {
        append("[").append(formatClock(record.timestamp)).append("] #").append(record.sequence)
        append(" r").append(record.round).append(" ").append(record.kind.label).append(" ").append(record.title)
        appendLine()
        val detail = formatTraceDetail(record)
        if (detail.isNotBlank()) append(detail)
    }

    /**
     * 格式化时间戳为日期时间文本。
     *
     * @param timestamp 毫秒时间戳
     * @return 日期时间文本
     * @author Joker.X
     */
    fun formatDateTime(timestamp: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

    /**
     * 格式化时间戳为时分秒文本。
     *
     * @param timestamp 毫秒时间戳
     * @return 时分秒文本
     * @author Joker.X
     */
    fun formatClock(timestamp: Long): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))
}
