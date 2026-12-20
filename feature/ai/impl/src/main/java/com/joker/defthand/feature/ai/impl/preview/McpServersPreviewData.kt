package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.model.McpOAuthCredentialSummary
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerDetailData
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus

/**
 * MCP 服务器页与详情页预览数据。
 *
 * 覆盖已连接、连接失败、停用、OAuth 待授权与目录截断状态；详情数据包含只读工具、可能修改工具与长说明，
 * 便于同时检查开关、提示文案与折叠排版。数据为固定值，不读取网络或本地存储。
 *
 * @author Joker.X
 */
internal object McpServersPreviewData {

    /** 天气工具声明。 */
    private val weatherTool = McpToolDefinition(
        name = "get_weather",
        title = "查询天气",
        description = "查询指定城市的实时天气与未来三日预报。返回温度、湿度与空气质量。",
        inputSchemaJson = "{\"type\":\"object\",\"properties\":{\"city\":{\"type\":\"string\"}}}",
        readOnlyHint = true,
    )

    /** 较长说明的工具声明。 */
    private val forecastTool = McpToolDefinition(
        name = "prepare_forecast_report",
        title = "生成天气报告",
        description = "汇总多个城市的天气并生成报告。\n- 需要指定时间范围\n- 可能写入云端报告空间\n- 返回报告链接",
        inputSchemaJson = "{\"type\":\"object\"}",
    )

    /** 已连接且工具已全部登记。 */
    val connected = McpServerCard(
        id = "preview-connected",
        name = "Weather API",
        url = "https://mcp.example.com/weather",
        enabled = true,
        protocolMode = McpProtocolMode.AUTO,
        authorizationType = McpAuthorizationType.BEARER,
        enabledToolCount = 2,
        toolCount = 2,
        lastProtocolVersion = McpProtocolMode.LATEST,
        status = McpConnectionStatus.CONNECTED,
        protocolVersion = McpProtocolMode.LATEST,
        registeredCount = 2,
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

    /** OAuth 服务器等待授权。 */
    val oauthPending = McpServerCard(
        id = "preview-oauth",
        name = "Notes",
        url = "https://notes.example.com/mcp",
        enabled = true,
        authorizationType = McpAuthorizationType.OAUTH,
        enabledToolCount = 1,
        toolCount = 3,
        truncated = true,
        oauthNeedsAuthorization = true,
        status = McpConnectionStatus.IDLE,
    )

    /** 列表预览条目。 */
    val cards = listOf(connected, failed, disabled, oauthPending)

    /** 包含工具的服务器配置。 */
    val detailConfig = McpServerConfig(
        id = "preview-detail",
        name = "Weather API",
        url = "https://mcp.example.com/weather",
        enabled = true,
        protocolMode = McpProtocolMode.AUTO,
        authorizationType = McpAuthorizationType.OAUTH,
        tools = listOf(weatherTool, forecastTool),
        enabledToolNames = setOf(weatherTool.name),
        lastProtocolVersion = McpProtocolMode.LATEST,
        lastRefreshedAt = 1_700_000_000_000L,
    )

    /** 详情页预览数据。 */
    val detail = McpServerDetailData(
        config = detailConfig,
        status = McpConnectionStatus.CONNECTED,
        oauth = McpOAuthCredentialSummary(
            isAuthorized = true,
            scope = "weather:read weather:report",
            customClientId = "weather-client",
        ),
    )

    /** 未连接的本地服务器，长工具目录仅供布局预览。 */
    val directory = McpServerDetailData(
        config = detailConfig.copy(
            name = "mt",
            url = "http://127.0.0.1:8787/mcp",
            authorizationType = McpAuthorizationType.NONE,
            enabledToolNames = emptySet(),
            tools = List(89) { index ->
                when (index) {
                    0 -> weatherTool.copy(
                        title = "Get Device Info",
                        name = "mt_device_get_info",
                        description = "Get system, architecture, memory, storage, and version information for the Android device, including available storage and the installed system version.",
                    )
                    1 -> forecastTool.copy(title = "Open APK", name = "mt_apk_workspace_open", description = "Open an APK workspace.")
                    else -> weatherTool.copy(name = "weather_$index")
                }
            },
        ),
        status = McpConnectionStatus.IDLE,
    )

    /** 目录截断时的详情预览数据。 */
    val truncatedDetail = detail.copy(
        config = detailConfig.copy(
            toolsTruncationReason = McpDiscoveryTruncation.TOOL_LIMIT,
            enabledToolNames = setOf(weatherTool.name, forecastTool.name),
        ),
    )

    /** 空工具目录的详情预览数据。 */
    val emptyToolsDetail = detail.copy(
        config = detailConfig.copy(tools = emptyList(), enabledToolNames = emptySet()),
        status = McpConnectionStatus.IDLE,
    )

    /** 授权失效的凭据摘要。 */
    val reauthCredential = McpOAuthCredentialSummary(
        isAuthorized = false,
        needsReauthorization = true,
        scope = "notes:read",
    )

    /** 已授权凭据样例，用于协议与刷新单元测试。 */
    val credential = McpOAuthCredential(
        accessToken = "preview-access",
        refreshToken = "preview-refresh",
        expiresAt = 1_700_003_600_000L,
        scope = "notes:read",
        clientId = "preview-client",
        tokenEndpointAuthMethod = "none",
        issuer = "https://auth.example.com",
        authorizationEndpoint = "https://auth.example.com/authorize",
        tokenEndpoint = "https://auth.example.com/token",
        revocationEndpoint = "https://auth.example.com/revoke",
        resource = "https://notes.example.com/mcp",
    )
}
