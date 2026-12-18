package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import java.text.DateFormat
import java.util.Date
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.component.McpOAuthAccountControls
import com.joker.defthand.feature.ai.impl.component.mcpFailureText
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerDetailData
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunSnapshot
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器详情内容。
 *
 * 展示服务器设置（名称、地址、启停、协议模式、认证方式与对应凭据操作）、OAuth 授权状态与高级选项入口、
 * 工具目录（逐个启停、只读/可能修改提示、说明展开、截断原因与目录模式提示）以及删除入口。
 * 弹层（Bearer 令牌更新、OAuth 高级选项）由本内容持有输入草稿并通过回调提交，不直接访问仓库或网络。
 *
 * @param detail 详情渲染数据
 * @param oauthFlow OAuth 授权流程状态
 * @param saving 是否正在执行刷新或授权
 * @param activeRunToolCount 当前所有服务器启用工具总数，用于目录模式提示
 * @param contentPadding 页面安全区边距
 * @param onEnabledChange 服务器启停回调
 * @param onProfileChange 名称与地址保存回调
 * @param onAuthorizationTypeChange 认证方式切换回调
 * @param onProtocolModeChange 协议模式切换回调
 * @param onRefresh 刷新工具目录回调
 * @param onToolEnabledChange 单个工具启停回调
 * @param onAllToolsEnabledChange 当前服务器全部工具启停回调
 * @param onAuthorize 发起 OAuth 授权
 * @param onClearOAuth 清除 OAuth 授权
 * @param onOpenBrowser 重新打开浏览器
 * @param onCancelOAuth 取消授权
 * @param onBearerTokenSubmit 提交新 Bearer 令牌
 * @param onOAuthOptionsSubmit 提交 OAuth 高级选项
 * @param onDeleteRequest 请求删除服务器
 * @author Joker.X
 */
@Composable
internal fun McpServerDetailContent(
    detail: McpServerDetailData,
    oauthFlow: McpOAuthFlowState,
    saving: Boolean,
    activeRunToolCount: Int,
    contentPadding: PaddingValues,
    onEnabledChange: (Boolean) -> Unit,
    onProfileChange: (String, String) -> Unit,
    onAuthorizationTypeChange: (String) -> Unit,
    onProtocolModeChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onToolEnabledChange: (String, Boolean) -> Unit,
    onAllToolsEnabledChange: (Boolean) -> Unit,
    onAuthorize: () -> Unit,
    onClearOAuth: () -> Unit,
    onOpenBrowser: () -> Unit,
    onCancelOAuth: () -> Unit,
    onBearerTokenSubmit: (String) -> Unit,
    onOAuthOptionsSubmit: (String, String, String) -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val config = detail.config
    // 输入草稿随所属条目与已保存取值重置，编辑弹层或外部保存更新配置后显示最新值。
    var name by remember(config.id, config.name) { mutableStateOf(config.name) }
    var url by remember(config.id, config.url) { mutableStateOf(config.url) }
    var showTokenDialog by remember(config.id) { mutableStateOf(false) }
    var tokenInput by remember(config.id) { mutableStateOf("") }
    var showOAuthDialog by remember(config.id) { mutableStateOf(false) }
    var oauthClientId by remember(config.id) { mutableStateOf(detail.oauth?.customClientId.orEmpty()) }
    var oauthClientSecret by remember(config.id) { mutableStateOf("") }
    var oauthScope by remember(config.id) { mutableStateOf(detail.oauth?.customScope.orEmpty()) }
    val authorizing = oauthFlow is McpOAuthFlowState.Discovering || oauthFlow is McpOAuthFlowState.WaitingForBrowser
    val authModes = McpAuthorizationType.values
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "mcp-detail-settings-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_mcp_detail_settings, topSpacing = 0.dp)
        }
        item(key = "mcp-detail-profile") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppColumn(
                    modifier = Modifier.padding(SpaceHorizontalMedium),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppInputView(
                        value = name,
                        onValueChange = { name = it },
                        title = stringResource(AiImplRes.string.ai_mcp_name),
                        enabled = !saving,
                        showClearButton = true,
                    )
                    AppInputView(
                        value = url,
                        onValueChange = { url = it },
                        title = stringResource(AiImplRes.string.ai_mcp_url),
                        enabled = !saving,
                        showClearButton = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    AppTextButton(
                        text = stringResource(AiImplRes.string.ai_mcp_profile_save),
                        onClick = { onProfileChange(name, url) },
                        enabled = !saving && name.isNotBlank() && url.isNotBlank() &&
                            (name.trim() != config.name || url.trim() != config.url),
                        modifier = Modifier.fillMaxWidth(),
                        tone = AppTextButtonTone.PRIMARY,
                    )
                }
            }
        }
        item(key = "mcp-detail-settings") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_mcp_enable_server),
                    summary = detailStatusText(detail),
                    checked = config.enabled,
                    onCheckedChange = onEnabledChange,
                    enabled = !saving,
                )
                AppBasicComponent(
                    title = stringResource(
                        AiImplRes.string.ai_mcp_last_refreshed,
                        config.lastRefreshedAt?.let { timestamp ->
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
                        } ?: stringResource(AiImplRes.string.ai_mcp_never_refreshed),
                    ),
                )
                AppColumn(modifier = Modifier.padding(SpaceHorizontalMedium)) {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_mcp_protocol_mode),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    AppSegmentButton(
                        items = listOf(
                            stringResource(AiImplRes.string.ai_mcp_protocol_auto),
                            stringResource(AiImplRes.string.ai_mcp_protocol_latest),
                            stringResource(AiImplRes.string.ai_mcp_protocol_legacy),
                        ),
                        selectedIndex = McpProtocolMode.values.indexOf(config.protocolMode).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            McpProtocolMode.values.getOrNull(index)?.let(onProtocolModeChange)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving && !authorizing,
                    )
                }
                AppColumn(modifier = Modifier.padding(SpaceHorizontalMedium)) {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_mcp_auth_method),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    AppSegmentButton(
                        items = listOf(
                            stringResource(AiImplRes.string.ai_mcp_auth_none),
                            stringResource(AiImplRes.string.ai_mcp_auth_bearer),
                            stringResource(AiImplRes.string.ai_mcp_auth_oauth),
                        ),
                        selectedIndex = authModes.indexOf(config.authorizationType).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            authModes.getOrNull(index)?.let(onAuthorizationTypeChange)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving && !authorizing,
                    )
                }
                when (config.authorizationType) {
                    McpAuthorizationType.BEARER -> {
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.ai_mcp_update_token),
                            summary = stringResource(AiImplRes.string.ai_mcp_token_configured),
                            enabled = !saving && !authorizing,
                            onClick = {
                                tokenInput = ""
                                showTokenDialog = true
                            },
                        )
                    }

                    McpAuthorizationType.OAUTH -> {
                        AppColumn(modifier = Modifier.padding(SpaceHorizontalMedium)) {
                            McpOAuthAccountControls(
                                credential = detail.oauth,
                                authorizing = authorizing,
                                flow = oauthFlow,
                                enabled = !saving,
                                onAuthorize = onAuthorize,
                                onClear = onClearOAuth,
                                onOpenBrowser = onOpenBrowser,
                                onCancel = onCancelOAuth,
                            )
                        }
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.ai_mcp_oauth_advanced),
                            summary = detail.oauth?.customClientId?.takeIf { it.isNotBlank() }
                                ?: stringResource(AiImplRes.string.ai_mcp_oauth_advanced_summary),
                            enabled = !saving && !authorizing,
                            onClick = {
                                oauthClientId = detail.oauth?.customClientId.orEmpty()
                                oauthScope = detail.oauth?.customScope.orEmpty()
                                oauthClientSecret = ""
                                showOAuthDialog = true
                            },
                        )
                    }
                }
            }
        }
        item(key = "mcp-detail-tools-heading") {
            val enabledCount = detail.enabledToolCount
            SectionHeading(
                titleText = stringResource(
                    AiImplRes.string.ai_mcp_tools_header,
                    enabledCount,
                    config.tools.size,
                ),
                topSpacing = SpaceVerticalMedium,
            )
        }
        if (activeRunToolCount > McpRunSnapshot.DIRECT_TOOL_LIMIT) {
            item(key = "mcp-detail-catalog-hint") {
                AppText(
                    text = stringResource(
                        AiImplRes.string.ai_mcp_catalog_mode_hint,
                        activeRunToolCount,
                        McpRunSnapshot.DIRECT_TOOL_LIMIT,
                    ),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        detail.truncation?.let { reason ->
            item(key = "mcp-detail-truncated") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_mcp_tools_truncated_title, config.tools.size),
                        titleColor = AppColors.error,
                        summary = stringResource(truncationTextRes(reason)),
                    )
                }
            }
        }
        if (config.tools.isEmpty()) {
            item(key = "mcp-detail-tools-empty") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_mcp_tools_empty),
                        summary = stringResource(AiImplRes.string.ai_mcp_refresh_hint),
                        endActions = {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_mcp_refresh_tools),
                                onClick = onRefresh,
                                enabled = !saving && !authorizing && config.enabled,
                                tone = AppTextButtonTone.PRIMARY,
                            )
                        },
                    )
                }
            }
        } else {
            val allEnabled = detail.enabledToolCount == config.tools.size
            item(key = "mcp-detail-tools-actions") {
                AppRow(
                    padding = SpaceVerticalSmall,
                    horizontalArrangement = Arrangement.End,
                ) {
                    AppTextButton(
                        text = stringResource(
                            if (allEnabled) AiImplRes.string.ai_mcp_tools_all_off else AiImplRes.string.ai_mcp_tools_all_on,
                        ),
                        onClick = { onAllToolsEnabledChange(!allEnabled) },
                        enabled = !saving,
                    )
                }
            }
            config.tools.forEach { tool ->
                item(key = "mcp-detail-tool-${tool.name}") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        McpToolRow(
                            tool = tool,
                            checked = detail.isToolEnabled(tool.name),
                            enabled = !saving,
                            onCheckedChange = { enabled -> onToolEnabledChange(tool.name, enabled) },
                        )
                    }
                }
            }
        }
        item(key = "mcp-detail-delete") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_delete),
                    summary = stringResource(AiImplRes.string.ai_mcp_detail_delete_summary),
                    titleColor = AppColors.error,
                    enabled = !saving,
                    onClick = onDeleteRequest,
                )
            }
        }
    }

    AppConfirmDialog(
        show = showTokenDialog,
        onDismissRequest = { showTokenDialog = false },
        title = stringResource(AiImplRes.string.ai_mcp_update_token),
        summary = stringResource(AiImplRes.string.ai_mcp_update_token_summary),
        actions = listOf(
            AppDialogAction(text = stringResource(AiImplRes.string.ai_mcp_cancel), onClick = { showTokenDialog = false }),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_mcp_save),
                onClick = {
                    showTokenDialog = false
                    onBearerTokenSubmit(tokenInput)
                },
            ),
        ),
        customContent = {
            AppInputView(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                title = stringResource(AiImplRes.string.ai_mcp_bearer_token),
                showClearButton = true,
                showPasswordToggle = true,
            )
        },
    )

    AppConfirmDialog(
        show = showOAuthDialog,
        onDismissRequest = { showOAuthDialog = false },
        title = stringResource(AiImplRes.string.ai_mcp_oauth_advanced),
        summary = stringResource(AiImplRes.string.ai_mcp_oauth_advanced_summary),
        actions = listOf(
            AppDialogAction(text = stringResource(AiImplRes.string.ai_mcp_cancel), onClick = { showOAuthDialog = false }),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_mcp_save),
                onClick = {
                    showOAuthDialog = false
                    onOAuthOptionsSubmit(oauthClientId, oauthClientSecret, oauthScope)
                },
            ),
        ),
        customContent = {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppInputView(
                    value = oauthClientId,
                    onValueChange = { oauthClientId = it },
                    title = stringResource(AiImplRes.string.ai_mcp_oauth_client_id),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                AppInputView(
                    value = oauthClientSecret,
                    onValueChange = { oauthClientSecret = it },
                    title = stringResource(
                        if (detail.oauth?.hasCustomClientSecret == true) {
                            AiImplRes.string.ai_mcp_oauth_client_secret_saved
                        } else {
                            AiImplRes.string.ai_mcp_oauth_client_secret
                        },
                    ),
                    showClearButton = true,
                    showPasswordToggle = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                AppInputView(
                    value = oauthScope,
                    onValueChange = { oauthScope = it },
                    title = stringResource(AiImplRes.string.ai_mcp_oauth_scope),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
            }
        },
    )
}

/**
 * 单个远端工具的开关行。
 *
 * 顶行展示工具标题（缺省为原始名称）与开关，标题与原始名称不同时附原始名称；第二行展示只读或
 * 可能修改数据的提示与说明摘要，说明过长时提供展开/收起并显示完整说明。
 *
 * @param tool 远端工具定义
 * @param checked 是否启用
 * @param enabled 是否允许切换
 * @param onCheckedChange 启停回调
 * @author Joker.X
 */
@Composable
private fun McpToolRow(
    tool: McpToolDefinition,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    var expanded by remember(tool.name) { mutableStateOf(false) }
    val title = tool.displayName
    val showRawName = tool.title.isNotBlank() && tool.title != tool.name
    val fallbackSummary = stringResource(
        if (tool.readOnlyHint == true) AiImplRes.string.ai_mcp_tool_read_only else AiImplRes.string.ai_mcp_tool_may_modify,
    )
    val rawDescription = tool.description.trim()
    val collapsed = remember(rawDescription, fallbackSummary) {
        if (rawDescription.isBlank()) fallbackSummary else collapseDescriptionPreview(rawDescription)
    }
    val longDescription = rawDescription.count { it == '\n' } >= 2 || rawDescription.length > 90
    AppColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpaceVerticalSmall),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppSwitchPreference(
            title = title,
            summary = if (showRawName) tool.name else null,
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
        AppColumn(
            modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            AppText(
                text = fallbackSummary,
                level = AppTextLevel.LABEL,
                color = if (tool.readOnlyHint == true) AppColors.primary else AppColors.onSurfaceVariantSummary,
            )
            AppText(
                text = if (expanded) rawDescription.ifBlank { fallbackSummary } else collapsed,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (rawDescription.isNotBlank() && longDescription) {
                AppTextButton(
                    text = stringResource(
                        if (expanded) AiImplRes.string.ai_mcp_tool_collapse else AiImplRes.string.ai_mcp_tool_expand,
                    ),
                    onClick = { expanded = !expanded },
                    enabled = true,
                )
            }
        }
    }
}

/**
 * 把工具说明收敛为紧凑的折叠预览文本。
 *
 * 去除常见 Markdown 标题与列表前缀，将非空行以间隔符连接，便于两行以内展示。
 *
 * @param raw 原始说明
 * @return 折叠预览文本
 * @author Joker.X
 */
internal fun collapseDescriptionPreview(raw: String): String =
    raw.lineSequence()
        .map { line ->
            line.trim()
                .removePrefix("### ")
                .removePrefix("## ")
                .removePrefix("# ")
                .removePrefix("- ")
                .removePrefix("* ")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .joinToString(" · ")

/**
 * 详情页连接状态摘要。
 *
 * @param detail 详情数据
 * @return 连接状态与失败说明的可展示文本
 * @author Joker.X
 */
@Composable
private fun detailStatusText(detail: McpServerDetailData): String = when (detail.status) {
    McpConnectionStatus.IDLE -> stringResource(AiImplRes.string.ai_mcp_status_idle)
    McpConnectionStatus.CONNECTING -> stringResource(AiImplRes.string.ai_mcp_status_connecting)
    McpConnectionStatus.CONNECTED -> stringResource(
        AiImplRes.string.ai_mcp_status_connected_detail,
        detail.config.lastProtocolVersion.orEmpty(),
        detail.config.tools.size,
    )

    McpConnectionStatus.FAILED -> stringResource(
        AiImplRes.string.ai_mcp_status_failed_detail,
        mcpFailureText(detail.failureCode, detail.failureDetail),
    )
}

/**
 * 截断原因对应的说明文案资源。
 *
 * @param reason 截断原因
 * @return 字符串资源 id
 * @author Joker.X
 */
private fun truncationTextRes(reason: McpDiscoveryTruncation): Int = when (reason) {
    McpDiscoveryTruncation.TOOL_LIMIT -> AiImplRes.string.ai_mcp_tools_truncated_tool_limit
    McpDiscoveryTruncation.PAGE_LIMIT -> AiImplRes.string.ai_mcp_tools_truncated_page_limit
    McpDiscoveryTruncation.SIZE_LIMIT -> AiImplRes.string.ai_mcp_tools_truncated_size_limit
    McpDiscoveryTruncation.CURSOR_LOOP -> AiImplRes.string.ai_mcp_tools_truncated_cursor_loop
}

/**
 * 远端工具行浅色与深色预览。
 *
 * 展示只读工具、可能修改数据工具的提示、长说明折叠与展开入口、目录截断与目录模式提示，
 * 用于检查工具列表的间距与文字排布。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpToolRowPreview() {
    val data = com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData.truncatedDetail
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            AppText(
                text = stringResource(AiImplRes.string.ai_mcp_catalog_mode_hint, 70, McpRunSnapshot.DIRECT_TOOL_LIMIT),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
            )
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_tools_truncated_title, data.config.tools.size),
                    titleColor = AppColors.error,
                    summary = stringResource(truncationTextRes(McpDiscoveryTruncation.TOOL_LIMIT)),
                )
            }
            data.config.tools.forEach { tool ->
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    McpToolRow(
                        tool = tool,
                        checked = data.isToolEnabled(tool.name),
                        enabled = true,
                        onCheckedChange = {},
                    )
                }
            }
        }
    }
}
