package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 事件流响应正文的 JSON 载荷提取。
 *
 * MCP 允许服务端以 `text/event-stream` 返回响应，事件流中可能先出现服务端通知再出现本次请求的
 * 响应。提取时逐个事件解析 JSON，优先取请求标识匹配的那一条，没有匹配项时取最后一条，使解析层
 * 只需要处理一个 JSON-RPC 响应文档；正文本身已是 JSON 时原样返回。
 *
 * @author Joker.X
 */
internal object McpSsePayload {

    /** 事件流响应头的判定片段。 */
    private const val EVENT_STREAM = "text/event-stream"

    /**
     * 从传输层响应中提取 JSON 文本。
     *
     * @param response 传输层响应
     * @param expectedId 本次请求标识，用于在多个事件中定位响应
     * @return 待解析的 JSON 文本
     * @throws McpFailure.InvalidResponse 正文为空时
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
     * 从事件流中挑选本次请求对应的载荷。
     *
     * @param body 事件流正文
     * @param expectedId 本次请求标识
     * @return 选中的 JSON 文本，没有任何 data 行时为 null
     * @author Joker.X
     */
    private fun pickEvent(body: String, expectedId: Long): String? {
        val events = collectEvents(body)
        if (events.isEmpty()) return null
        val matched = events.firstOrNull { event -> idOf(event) == expectedId }
        return matched ?: events.last()
    }

    /**
     * 按空行切分事件并提取 data 行。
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

        body.lineSequence().forEach { line ->
            when {
                line.isEmpty() -> flush()
                line.startsWith(":") -> Unit
                line.startsWith("data:") ->
                    dataLines.add(line.removePrefix("data:").removePrefix(" "))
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
        val element = runCatching { McpJsonRpc.json.parseToJsonElement(text) }.getOrNull()
            ?: return null
        val json = element as? JsonObject ?: return null
        return (json["id"] as? JsonPrimitive)?.content?.toLongOrNull()
    }
}
