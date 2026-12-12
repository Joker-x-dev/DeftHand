package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * SSE 分帧读取。
 *
 * 只负责 SSE 协议的分帧与字段拆解：把 `event:` 与连续的 `data:` 行聚合为一次回调，
 * 空行表示一个事件结束，流结束时的残留缓冲同样派发。事件语义由各协议实现自行解释，
 * 回调返回 false 即结束读取，不等待服务端关闭连接。
 *
 * @param stream 响应字节流，读取结束后由本函数关闭
 * @param runControl 运行控制入口，逐行检查取消
 * @param onEvent 事件回调，参数为事件名与已拼接的数据内容；返回 false 表示停止读取
 * @throws java.util.concurrent.CancellationException 运行已取消时
 * @author Joker.X
 */
internal fun readProviderSse(
    stream: InputStream,
    runControl: AgentRunControl,
    onEvent: (event: String, data: String) -> Boolean,
) {
    var event = ""
    val dataLines = mutableListOf<String>()

    fun dispatch(): Boolean {
        val name = event
        val payload = dataLines.joinToString("\n")
        event = ""
        dataLines.clear()
        if (payload.isBlank()) return true
        runControl.throwIfCancelled()
        return onEvent(name, payload)
    }

    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
        while (true) {
            runControl.throwIfCancelled()
            val line = reader.readLine()
            if (line == null) {
                dispatch()
                break
            }
            when {
                line.isEmpty() -> if (!dispatch()) break
                line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                line.startsWith("data:") -> dataLines += line.removePrefix("data:").removePrefix(" ")
            }
        }
    }
}
