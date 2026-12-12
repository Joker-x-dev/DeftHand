package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus

/**
 * MCP 服务器页预览数据。
 *
 * 覆盖已连接、连接失败与停用三种条目，使预览能同时验证状态文案、工具数量与开关形态；
 * 数据为固定值，不读取网络或本地存储。
 *
 * @author Joker.X
 */
internal object McpServersPreviewData {

    /** 已连接且工具已全部登记。 */
    val connected = McpServerCard(
        id = "preview-connected",
        name = "Weather API",
        url = "https://mcp.example.com/weather",
        enabled = true,
        status = McpConnectionStatus.CONNECTED,
        protocolVersion = "2025-06-18",
        toolCount = 4,
        registeredCount = 4,
    )

    /** 连接失败且带有分类原因。 */
    val failed = McpServerCard(
        id = "preview-failed",
        name = "Internal docs",
        url = "https://mcp.example.internal/docs",
        enabled = true,
        status = McpConnectionStatus.FAILED,
        failureCode = McpFailureCode.CONNECTION,
        failureDetail = "connect timed out",
    )

    /** 已停用，不参与工具发现。 */
    val disabled = McpServerCard(
        id = "preview-disabled",
        name = "Ticket desk",
        url = "https://mcp.example.com/tickets",
        enabled = false,
        status = McpConnectionStatus.IDLE,
    )

    /** 列表预览条目。 */
    val cards = listOf(connected, failed, disabled)
}
