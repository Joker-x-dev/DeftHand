package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.component.message

/**
 * OpenAI Responses 流式错误映射。
 *
 * 把事件内错误对象、顶层错误事件与终态失败统一收敛为 [AgentModelFailure]，
 * 并对模型返回的错误文本做单行化与长度截断，避免把整段响应写入日志。
 *
 * @author Joker.X
 */
internal object OpenAiResponsesErrors {

    /** 错误文本最大字符数。 */
    private const val MAX_ERROR_CHARS = 600

    /**
     * 抛出事件内的错误对象。
     *
     * @param event 流式事件
     * @throws AgentModelFailure 事件携带错误对象时
     * @author Joker.X
     */
    internal fun throwEventError(event: JsonObject) {
        val error = event.objectValue("error") ?: return
        val message = error.stringValue("message").orEmpty()
            .ifBlank { "未提供错误信息" }
            .compactError()
        val type = error.stringValue("type").orEmpty().ifBlank { null }
        throw AgentModelFailure.stream(
            error,
            "模型接口 SSE 返回错误${type?.let { " (type=$it)" }.orEmpty()}：$message",
        )
    }

    /**
     * 抛出顶层错误事件。
     *
     * @param event 流式事件
     * @throws AgentModelFailure 始终抛出
     * @author Joker.X
     */
    internal fun throwTopLevelEventError(event: JsonObject): Nothing {
        val message = event.stringValue("message").orEmpty()
            .ifBlank { "未提供错误信息" }
            .compactError()
        val code = event.stringValue("code").orEmpty().ifBlank { null }
        throw AgentModelFailure.stream(
            event,
            "模型接口 SSE 返回错误${code?.let { " (code=$it)" }.orEmpty()}：$message",
        )
    }

    /**
     * 抛出终态失败。
     *
     * @param response 终态响应
     * @throws AgentModelFailure 始终抛出
     * @author Joker.X
     */
    internal fun throwResponseFailure(response: JsonObject): Nothing {
        val error = response.objectValue("error")
        val message = error?.stringValue("message").orEmpty()
            .ifBlank { "未提供错误信息" }
        throw AgentModelFailure.stream(
            error ?: JsonObject(emptyMap()),
            "模型接口 Responses 请求失败：${message.compactError()}",
        )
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
}
