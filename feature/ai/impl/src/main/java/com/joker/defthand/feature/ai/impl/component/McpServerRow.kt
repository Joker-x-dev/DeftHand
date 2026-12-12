package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * MCP 服务器列表项。
 *
 * 名称与端点地址、连接状态作为标题与摘要，左侧点击进入编辑，右侧开关独立控制启停；
 * 竖分隔线与两段各自的按压反馈由 COUI 带分隔线设置项绘制。
 * 摘要给出协议版本与工具数量，同名冲突单独占一行，使用户知道有多少远端工具没有登记成功。
 *
 * @param card 服务器列表条目
 * @param onEnabledChange 启停开关变化回调
 * @param onClick 整行点击回调
 * @author Joker.X
 */
@Composable
internal fun McpServerRow(
    card: McpServerCard,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    AppSwitchWithDividerPreference(
        title = card.name,
        summary = mcpServerSummary(card),
        checked = card.enabled,
        onCheckedChange = onEnabledChange,
        onClick = onClick,
    )
}

/**
 * 组合列表项摘要文本。
 *
 * 第一行是端点地址，第二行是连接状态；失败时附带原因，工具被同名拒绝时追加一行冲突说明。
 *
 * @param card 服务器列表条目
 * @return 摘要文本
 * @author Joker.X
 */
@Composable
internal fun mcpServerSummary(card: McpServerCard): String {
    val statusLine = when (card.status) {
        McpConnectionStatus.IDLE -> stringResource(AiImplRes.string.ai_mcp_status_idle)
        McpConnectionStatus.CONNECTING -> stringResource(AiImplRes.string.ai_mcp_status_connecting)
        McpConnectionStatus.CONNECTED -> stringResource(
            AiImplRes.string.ai_mcp_status_connected_detail,
            card.protocolVersion,
            card.toolCount,
        )

        McpConnectionStatus.FAILED -> stringResource(
            AiImplRes.string.ai_mcp_status_failed_detail,
            mcpFailureText(card.failureCode, card.failureDetail),
        )
    }
    val conflictLine = if (card.conflictCount > 0) {
        "\n" + stringResource(AiImplRes.string.ai_mcp_conflict_note, card.conflictCount)
    } else {
        ""
    }
    return card.url + "\n" + statusLine + conflictLine
}

/**
 * 组合失败说明文本。
 *
 * 失败类别映射为固定文案，服务端返回的说明截断后追加，便于用户定位认证或地址问题。
 *
 * @param code 失败类别，null 表示没有失败
 * @param detail 失败说明
 * @return 可展示的失败说明
 * @author Joker.X
 */
@Composable
internal fun mcpFailureText(code: McpFailureCode?, detail: String): String {
    val base = stringResource(mcpFailureTextRes(code))
    val trimmed = detail.trim().take(MAX_DETAIL_CHARS)
    return if (trimmed.isEmpty()) base else base + " · " + trimmed
}

/**
 * 失败类别对应的文案资源。
 *
 * @param code 失败类别，null 时回落为连接失败
 * @return 字符串资源 id
 * @author Joker.X
 */
@StringRes
internal fun mcpFailureTextRes(code: McpFailureCode?): Int = when (code) {
    McpFailureCode.INVALID_ENDPOINT -> AiImplRes.string.ai_mcp_failure_invalid_endpoint
    McpFailureCode.HTTP_STATUS -> AiImplRes.string.ai_mcp_failure_http_status
    McpFailureCode.PROTOCOL -> AiImplRes.string.ai_mcp_failure_protocol
    McpFailureCode.INVALID_RESPONSE -> AiImplRes.string.ai_mcp_failure_invalid_response
    McpFailureCode.UNSUPPORTED_PROTOCOL -> AiImplRes.string.ai_mcp_failure_unsupported_protocol
    McpFailureCode.TOOL_ERROR -> AiImplRes.string.ai_mcp_failure_tool_error
    McpFailureCode.CLOSED -> AiImplRes.string.ai_mcp_failure_closed
    McpFailureCode.UNKNOWN -> AiImplRes.string.ai_mcp_failure_unknown
    McpFailureCode.CONNECTION, null -> AiImplRes.string.ai_mcp_failure_connection
}

/** 失败说明最大展示字符数。 */
private const val MAX_DETAIL_CHARS = 120
/**
 * 服务器列表项浅色与深色预览。
 *
 * 覆盖已连接、失败与停用三种状态，便于同时检查状态文案、冲突提示与开关形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerRowPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            AppCard {
                AppListGroup {
                    McpServersPreviewData.cards.forEach { card ->
                        item(key = card.id) {
                            McpServerRow(
                                card = card,
                                onEnabledChange = {},
                                onClick = {},
                            )
                        }
                    }
                }
            }
        }
    }
}