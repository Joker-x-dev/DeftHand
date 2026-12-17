package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.serialization.json.JsonObject

/**
 * 本地 MCP 服务停止时用于中断尚未开始的工具调用。
 *
 * @author Joker.X
 */
internal class McpServerStoppedException : RuntimeException("Local MCP server stopped")

/**
 * 外部 MCP 客户端共享的工具执行会话。
 *
 * 调用逐个串行执行，避免外部并发请求同时操作屏幕或终端会话；每次调用经 DeftHand 的工具执行入口分派到
 * 真实执行器，参数校验、无障碍连接复核与异常收敛与内置 Agent 完全一致。
 *
 * @param executor 工具执行入口
 * @author Joker.X
 */
internal class McpExternalSession(
    private val executor: ToolExecutor,
) : AutoCloseable {

    /** 公平互斥锁，按到达顺序串行执行外部调用。 */
    private val lock = ReentrantLock(true)

    /** 会话是否已关闭。 */
    @Volatile
    private var closed = false

    /**
     * 执行一次工具调用。
     *
     * @param name 工具名
     * @param arguments 工具参数对象
     * @return 工具执行结果
     * @throws McpServerStoppedException 会话已停止时
     */
    fun execute(name: String, arguments: JsonObject): ToolResult = lock.withLock {
        if (closed) throw McpServerStoppedException()
        val call = ToolCall(id = "mcp-" + UUID.randomUUID(), name = name, argumentsJson = arguments.toString())
        executor.execute(call)
    }

    /** 标记会话关闭，后续调用直接按已停止处理。 */
    override fun close() {
        closed = true
    }
}
