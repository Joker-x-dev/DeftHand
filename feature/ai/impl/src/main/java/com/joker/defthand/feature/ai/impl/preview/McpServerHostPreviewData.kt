package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpExposureTier
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHostSettings

/**
 * 本地 MCP 服务设置页与调用记录页的静态预览数据。
 *
 * 数据全部为固定值，不读取配置、访问令牌或调用记录，不触发网络与磁盘访问。
 *
 * @author Joker.X
 */
internal object McpServerHostPreviewData {

    /** 预览使用的固定当前时间毫秒数。 */
    const val NOW_MS: Long = 1_790_000_060_000L

    /** 预览使用的占位访问令牌，不是真实凭据。 */
    const val PREVIEW_TOKEN = "dh_previewToken00000000000000000000000000000000"

    /** 已启用、开放局域网且运行中的配置。 */
    val enabledSettings = McpServerHostSettings(
        enabled = true,
        lanEnabled = true,
        port = 8790,
        tiers = setOf(McpExposureTier.BASIC, McpExposureTier.DEVICE_CONTROL, McpExposureTier.SCREEN),
        allowRoot = false,
        confirmSensitive = true,
    )

    /** 默认关闭状态的配置。 */
    val disabledSettings = McpServerHostSettings()

    /** 正在监听并具备局域网地址的状态。 */
    val runningStatus = McpServerHost.Status(
        running = true,
        port = 8790,
        lanAddresses = listOf("192.168.1.20"),
    )

    /** 尚未启动服务的状态。 */
    val stoppedStatus = McpServerHost.Status()

    /** 启动失败的状态，用于展示异常原因。 */
    val bindFailedStatus = McpServerHost.Status(error = McpServerHost.StatusError.BIND_FAILED)

    /** 三十分钟前的成功调用。 */
    val successCall = McpServerCallRecord(
        atEpochMs = NOW_MS - 30 * 60 * 1000L,
        clientName = "claude-code",
        toolName = "device_status",
        ok = true,
        code = null,
        durationMs = 42,
    )

    /** 敏感调用被拒绝的记录。 */
    val deniedCall = McpServerCallRecord(
        atEpochMs = NOW_MS - 5 * 60 * 1000L,
        clientName = "workstation",
        toolName = "get_clipboard",
        ok = false,
        code = "USER_DENIED",
        durationMs = 18,
    )

    /** 调用记录预览列表，按时间倒序。 */
    val recentCalls = listOf(deniedCall, successCall)

    /** 超过 24 小时的调用记录，不应出现在调用记录页。 */
    val expiredCall = McpServerCallRecord(
        atEpochMs = NOW_MS - 25 * 60 * 60 * 1000L,
        clientName = "claude-code",
        toolName = "get_current_context",
        ok = true,
        code = null,
        durationMs = 12,
    )
}
