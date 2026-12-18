package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolResult

/**
 * 可在协程中取消的工具执行入口。
 *
 * 内置 Agent 主循环与本地 MCP 外部会话都通过该入口调用工具，使等待共享闸门与工具自身的
 * 挂起操作都响应调用方协程的取消。
 *
 * @author Joker.X
 */
internal interface AgentSuspendingToolExecutor {

    /**
     * 在协程中执行一次工具调用。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    suspend fun runTool(toolCall: ToolCall): ToolResult
}
