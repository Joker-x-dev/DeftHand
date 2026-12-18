package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 事件流响应正文的 JSON 载荷提取。
 *
 * 服务端以 `text/event-stream` 返回时，逐个事件解析 JSON-RPC 报文并返回请求标识匹配的那一条；
 * 解析兼容多行 data、注释行、CRLF 与末尾没有空行的事件，非事件流正文原样交给 JSON 解析层。
 *
 * @author Joker.X
 */
internal object McpSsePayload {

    /** 事件流内容类型片段。 */
    private const val EVENT_STREAM = "text/event-stream"

    /**
     * 从传输层响应中提取匹配本次请求的 JSON 文本。
     *
     * @param response 传输层响应
     * @param expectedId 本次请求标识
     * @return 待解析的 JSON 文本
     * @throws McpFailure.InvalidResponse 正文为空或事件流中没有匹配响应时
     * @author Joker.X
     */
    fun extract(response: McpHttpResponse, expectedId: Long): String {
        val body = response.body
        val text = if (response.contentType.contains(EVENT_STREAM, ignoreCase = true)) {
            pickEvent(body, expectedId)
        } else {
            body.trim()
        }
        if (text.isNullOrEmpty()) throw McpFailure.InvalidResponse("响应正文为空")
        return text
    }

    /**
     * 从事件流中挑选请求标识匹配的载荷。
     *
     * @param body 事件流正文
     * @param expectedId 本次请求标识
     * @return 匹配的 JSON 文本，没有匹配事件时为 null
     * @author Joker.X
     */
    private fun pickEvent(body: String, expectedId: Long): String? {
        val events = collectEvents(body)
        return events.firstOrNull { event -> idOf(event) == expectedId }
    }

    /**
     * 按空行切分事件并合并 data 行。
     *
     * @param body 事件流正文
     * @return 每个事件的 JSON 文本
     * @author Joker.X
     */
    private fun collectEvents(body: String): List<String> {
        val events = mutableListOf<String>()
        val dataLines = mutableListOf<String>()
        fun flush() {
            if (dataLines.isEmpty()) return
            events.add(dataLines.joinToString("\n"))
            dataLines.clear()
        }
        body.split('\n').forEach { rawLine ->
            val line = rawLine.removeSuffix("\r")
            when {
                line.isEmpty() -> flush()
                line.startsWith(":") -> Unit
                line.startsWith("data:") -> dataLines.add(line.removePrefix("data:").removePrefix(" "))
            }
        }
        flush()
        return events
    }

    /**
     * 读取事件载荷中的 JSON-RPC 请求标识。
     *
     * @param text 事件载荷
     * @return 请求标识，解析失败或不是对象时为 null
     * @author Joker.X
     */
    private fun idOf(text: String): Long? {
        val element = runCatching { McpJsonRpc.json.parseToJsonElement(text) }.getOrNull() ?: return null
        val json = element as? JsonObject ?: return null
        return (json["id"] as? JsonPrimitive)?.content?.toLongOrNull()
    }
}
