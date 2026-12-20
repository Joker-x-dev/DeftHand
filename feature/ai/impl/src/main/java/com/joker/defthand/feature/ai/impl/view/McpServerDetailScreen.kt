package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTablet
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupArrow
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.McpDeleteDialog
import com.joker.defthand.feature.ai.impl.component.McpOAuthAccountControls
import com.joker.defthand.feature.ai.impl.component.mcpFailureText
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerDetailData
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpRunSnapshot
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServersViewModel
import java.text.DateFormat
import java.util.Date

/**
 * MCP 服务器详情页路由入口。
 *
 * @param navKey 目标服务器详情路由
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun McpServerDetailRoute(
    navKey: AiRoutes.McpServerDetail,
    viewModel: McpServersViewModel = hiltViewModel<McpServersViewModel, McpServersViewModel.Factory>(
        creationCallback = { it.create(navKey.serverId) },
    ),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 服务器列表，已合并配置、连接状态与 OAuth 摘要。
    val servers by viewModel.servers.collectAsState()
    // 详情数据由当前导航条目的服务器标识决定。
    val detail by viewModel.detail.collectAsState()
    // 是否正在保存、刷新或授权。
    val saving by viewModel.saving.collectAsState()
    // OAuth 授权流程状态。
    val oauthFlow by viewModel.oauthFlow.collectAsState()
    // 待确认删除的服务器。
    val pendingDelete by viewModel.pendingDelete.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPageResume() }
    // 删除完成后退出详情，避免残留失效的服务器配置。
    LaunchedEffect(notice) {
        if (notice == McpServersNotice.DELETED) navigateBack()
    }

    McpServerDetailScreen(
        uiState = uiState,
        servers = servers,
        detail = detail,
        saving = saving,
        oauthFlow = oauthFlow,
        pendingDelete = pendingDelete,
        notice = notice,
        onRetry = viewModel::onRetry,
        onEnabledChange = viewModel::onEnabledChange,
        onOpenOAuthBrowser = viewModel::onOpenOAuthBrowser,
        onCancelOAuth = viewModel::cancelOAuthFlow,
        onDeleteRequest = viewModel::onDeleteRequest,
        onDeleteCancel = viewModel::onDeleteCancel,
        onDeleteConfirm = viewModel::onDeleteConfirm,
        onNoticeConsumed = viewModel::onNoticeConsumed,
        onDetailProtocolModeChange = viewModel::onDetailProtocolModeChange,
        onDetailAuthorizationTypeChange = viewModel::onDetailAuthorizationTypeChange,
        onDetailRefresh = viewModel::onRefreshTools,
        onDetailToolEnabledChange = viewModel::onToolEnabledChange,
        onDetailAllToolsEnabledChange = viewModel::onAllToolsEnabledChange,
        onDetailAuthorize = viewModel::onDetailAuthorize,
        onDetailClearOAuth = viewModel::onDetailClearOAuth,
        onDetailBearerTokenSubmit = viewModel::onBearerTokenSubmit,
        onDetailOAuthOptionsSubmit = viewModel::onDetailOAuthOptionsSubmit,
    )
}

/**
 * MCP 服务器详情页骨架。
 *
 * 操作提示通过 Snackbar 展示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param servers 服务器列表
 * @param detail 当前服务器详情，等待数据合并时为空
 * @param saving 是否正在进行保存、刷新或授权
 * @param oauthFlow OAuth 授权流程状态
 * @param pendingDelete 待确认删除的服务器
 * @param notice 操作提示
 * @param onRetry 读取失败后的重试回调
 * @param onEnabledChange 启停回调
 * @param onOpenOAuthBrowser 重新打开浏览器回调
 * @param onCancelOAuth 取消授权回调
 * @param onDeleteRequest 请求删除回调
 * @param onDeleteCancel 取消删除回调
 * @param onDeleteConfirm 确认删除回调
 * @param onNoticeConsumed 消费提示回调
 * @param onDetailProtocolModeChange 详情页协议模式变化回调
 * @param onDetailAuthorizationTypeChange 详情页认证方式变化回调
 * @param onDetailRefresh 详情页刷新工具回调
 * @param onDetailToolEnabledChange 详情页单个工具启停回调
 * @param onDetailAllToolsEnabledChange 详情页全部工具启停回调
 * @param onDetailAuthorize 详情页发起 OAuth 授权回调
 * @param onDetailClearOAuth 详情页清除 OAuth 授权回调
 * @param onDetailBearerTokenSubmit 详情页提交 Bearer 令牌回调
 * @param onDetailOAuthOptionsSubmit 详情页提交 OAuth 高级选项回调
 * @author Joker.X
 */
@Composable
internal fun McpServerDetailScreen(
    uiState: McpServersUiState = McpServersUiState.Loading,
    servers: List<McpServerCard> = emptyList(),
    detail: McpServerDetailData? = null,
    saving: Boolean = false,
    oauthFlow: McpOAuthFlowState = McpOAuthFlowState.Idle,
    pendingDelete: McpServerCard? = null,
    notice: McpServersNotice? = null,
    onRetry: () -> Unit = {},
    onEnabledChange: (McpServerCard, Boolean) -> Unit = { _, _ -> },
    onOpenOAuthBrowser: () -> Unit = {},
    onCancelOAuth: () -> Unit = {},
    onDeleteRequest: (McpServerCard) -> Unit = {},
    onDeleteCancel: () -> Unit = {},
    onDeleteConfirm: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
    onDetailProtocolModeChange: (String) -> Unit = {},
    onDetailAuthorizationTypeChange: (String) -> Unit = {},
    onDetailRefresh: () -> Unit = {},
    onDetailToolEnabledChange: (String, Boolean) -> Unit = { _, _ -> },
    onDetailAllToolsEnabledChange: (Boolean) -> Unit = {},
    onDetailAuthorize: () -> Unit = {},
    onDetailClearOAuth: () -> Unit = {},
    onDetailBearerTokenSubmit: (String) -> Unit = {},
    onDetailOAuthOptionsSubmit: (String, String, String) -> Unit = { _, _, _ -> },
) {
    val snackbarHostState = rememberMcpNoticeHost(notice, onNoticeConsumed)
    val authorizing = oauthFlow is McpOAuthFlowState.Discovering || oauthFlow is McpOAuthFlowState.WaitingForBrowser
    // 详情页的编辑入口在保存或授权期间禁用，避免并发修改同一配置；刷新还要求服务器已启用。
    val canEdit = uiState == McpServersUiState.Success && detail != null && !saving && !authorizing
    val canRefresh = canEdit && detail.config.enabled
    AppScaffold(
        titleText = detail?.config?.name ?: stringResource(AiImplRes.string.ai_mcp_title),
        onBackClick = { navigateBack() },
        topBarActions = {
            if (detail != null) {
                // 编辑入口打开完整表单，可修改自定义请求头与 OAuth 高级选项。
                AppIconButton(
                    onClick = { AiNavigator.toMcpServerEditor(detail.config.id) },
                    enabled = canEdit,
                ) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                        contentDescription = stringResource(AiImplRes.string.ai_mcp_edit_title),
                        tint = if (canEdit) AppColors.onSurface else AppColors.disabledOnSurface,
                    )
                }
                AppIconButton(onClick = onDetailRefresh, enabled = canRefresh) {
                    CommonIcon(
                        painter = painterResource(AiImplRes.drawable.ic_tabler_refresh),
                        contentDescription = stringResource(AiImplRes.string.ai_mcp_refresh_tools),
                        tint = if (canRefresh) AppColors.onSurface else AppColors.disabledOnSurface,
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
        snackbarHostState = snackbarHostState,
    ) { paddingValues ->
        when (uiState) {
            McpServersUiState.Loading -> PageLoading()
            McpServersUiState.Error -> EmptyError(onRetryClick = onRetry)
            McpServersUiState.Success -> if (detail != null) {
                McpServerDetailContent(
                    detail = detail,
                    oauthFlow = oauthFlow,
                    saving = saving,
                    activeRunToolCount = servers.filter { it.enabled }.sumOf { it.enabledToolCount },
                    contentPadding = paddingValues,
                    onEnabledChange = { enabled ->
                        onEnabledChange(detailCard(detail, servers), enabled)
                    },
                    onAuthorizationTypeChange = onDetailAuthorizationTypeChange,
                    onProtocolModeChange = onDetailProtocolModeChange,
                    onRefresh = onDetailRefresh,
                    onToolEnabledChange = onDetailToolEnabledChange,
                    onAllToolsEnabledChange = onDetailAllToolsEnabledChange,
                    onAuthorize = onDetailAuthorize,
                    onClearOAuth = onDetailClearOAuth,
                    onOpenBrowser = onOpenOAuthBrowser,
                    onCancelOAuth = onCancelOAuth,
                    onBearerTokenSubmit = onDetailBearerTokenSubmit,
                    onOAuthOptionsSubmit = onDetailOAuthOptionsSubmit,
                    onDeleteRequest = { onDeleteRequest(detailCard(detail, servers)) },
                )
            } else {
                // 仓库配置、运行状态和授权摘要首次合并前不展示其他页面。
                PageLoading()
            }
        }
    }

    McpDeleteDialog(
        card = pendingDelete,
        onConfirm = onDeleteConfirm,
        onDismiss = onDeleteCancel,
    )
}

/**
 * 由详情数据找到列表条目标识。
 *
 * @param detail 详情数据
 * @param servers 服务器列表
 * @return 对应列表条目，未找到时回落详情配置构造删除确认条目
 * @author Joker.X
 */
private fun detailCard(detail: McpServerDetailData, servers: List<McpServerCard>): McpServerCard =
    servers.firstOrNull { it.id == detail.config.id } ?: McpServerCard(
        id = detail.config.id,
        name = detail.config.name,
        url = detail.config.url,
        enabled = detail.config.enabled,
    )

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
        item(key = "mcp-detail-settings") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "enabled") {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_mcp_enable_server),
                            summary = detailStatusText(detail) + "\n" + config.url,
                            checked = config.enabled,
                            onCheckedChange = onEnabledChange,
                            enabled = !saving,
                        )
                    }
                    item(key = "protocol") {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_mcp_protocol_mode),
                            items = listOf(
                                stringResource(AiImplRes.string.ai_mcp_protocol_auto),
                                stringResource(AiImplRes.string.ai_mcp_protocol_latest),
                                stringResource(AiImplRes.string.ai_mcp_protocol_legacy),
                            ),
                            selectedIndex = McpProtocolMode.values.indexOf(config.protocolMode).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                McpProtocolMode.values.getOrNull(index)?.let(onProtocolModeChange)
                            },
                            enabled = !saving && !authorizing,
                        )
                    }
                    item(key = "auth") {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_mcp_auth_method),
                            items = listOf(
                                stringResource(AiImplRes.string.ai_mcp_auth_none),
                                stringResource(AiImplRes.string.ai_mcp_auth_bearer),
                                stringResource(AiImplRes.string.ai_mcp_auth_oauth),
                            ),
                            selectedIndex = authModes.indexOf(config.authorizationType).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                authModes.getOrNull(index)?.let(onAuthorizationTypeChange)
                            },
                            enabled = !saving && !authorizing,
                        )
                    }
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
        item(key = "mcp-detail-last-refresh") {
            AppText(
                text = stringResource(
                    AiImplRes.string.ai_mcp_last_refreshed,
                    config.lastRefreshedAt?.let { timestamp ->
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))
                    } ?: stringResource(AiImplRes.string.ai_mcp_never_refreshed),
                ),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
            )
        }
        item(key = "mcp-detail-tools-heading") {
            val enabledCount = detail.enabledToolCount
            val allEnabled = enabledCount == config.tools.size
            SectionHeading(
                titleText = stringResource(
                    AiImplRes.string.ai_mcp_tools_header,
                    enabledCount,
                    config.tools.size,
                ),
                topSpacing = SpaceVerticalXSmall,
                actionResId = when {
                    config.tools.isEmpty() || saving -> null
                    allEnabled -> AiImplRes.string.ai_mcp_tools_all_off
                    else -> AiImplRes.string.ai_mcp_tools_all_on
                },
                onActionClick = { onAllToolsEnabledChange(!allEnabled) },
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
                initialPasswordVisible = false,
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
                    initialPasswordVisible = false,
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
 * MCP 工具行。主区域负责展开说明，分隔线右侧的开关独立控制工具启停。
 *
 * @param tool 远端工具定义
 * @param checked 工具启用状态
 * @param enabled 是否允许操作
 * @param onCheckedChange 工具启停回调
 * @param initiallyExpanded 首次展示时是否展开说明
 */
@Composable
private fun McpToolRow(
    tool: McpToolDefinition,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    initiallyExpanded: Boolean = false,
) {
    // 懒列表回收行后按工具名称恢复展开状态。
    var expanded by rememberSaveable(tool.name) { mutableStateOf(initiallyExpanded) }
    val description = tool.description.trim()
    val showRawName = tool.title.isNotBlank() && tool.title != tool.name
    val readOnly = tool.readOnlyHint == true
    val expandable = description.isNotEmpty()
    val actionLabel = stringResource(
        if (expanded) AiImplRes.string.ai_mcp_tool_collapse else AiImplRes.string.ai_mcp_tool_expand,
    )
    AppSwitchWithDividerPreference(
        title = tool.displayName,
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
        onClick = if (expandable) ({ expanded = !expanded }) else null,
        endActions = if (expandable) {
            {
                AppExpandableGroupArrow(
                    expanded = expanded,
                    modifier = Modifier.semantics { contentDescription = actionLabel },
                )
            }
        } else null,
        bottomAction = {
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                AppTag(
                    text = stringResource(
                        if (readOnly) AiImplRes.string.ai_mcp_tool_read_only else AiImplRes.string.ai_mcp_tool_may_modify,
                    ),
                    containerColor = if (readOnly) AppColors.secondaryContainer else null,
                    contentColor = if (readOnly) AppColors.onSecondaryContainer else null,
                    tone = if (readOnly) AppTagTone.NEUTRAL else AppTagTone.WARNING,
                )
                if (showRawName) {
                    AppText(
                        text = tool.name,
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                        maxLines = if (expanded || !expandable) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
    AppExpandableGroupContent(expanded = expanded && expandable) {
        AppText(
            text = description,
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurface,
            modifier = Modifier.padding(
                start = SpaceHorizontalLarge,
                end = SpaceHorizontalLarge,
                bottom = SpaceVerticalMedium,
            ),
        )
    }
}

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

/** 工具说明展开与折叠状态，覆盖只读和可能修改数据两种权限。 */
@ComponentPreviewLightAndDark
@Preview(name = "工具说明", locale = "zh-rCN", widthDp = 360, showBackground = true)
@Composable
private fun McpToolRowPreview() {
    val data = McpServersPreviewData.detail
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            data.config.tools.forEachIndexed { index, tool ->
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    McpToolRow(
                        tool = tool,
                        initiallyExpanded = index == 0,
                        checked = data.isToolEnabled(tool.name),
                        enabled = true,
                        onCheckedChange = {},
                    )
                }
            }
        }
    }
}

/**
 * MCP 服务器详情页浅色预览，覆盖手机、折叠屏与平板。
 *
 * 展示 OAuth 服务器设置、已授权状态与工具目录（只读提示与长说明折叠）。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun McpServerDetailScreenPreview() {
    AppTheme {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            servers = McpServersPreviewData.cards,
            detail = McpServersPreviewData.detail,
        )
    }
}

/**
 * MCP 服务器详情页深色预览。
 *
 * 展示目录截断、目录模式提示与全部工具启停状态。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun McpServerDetailScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            servers = listOf(McpServersPreviewData.connected),
            detail = McpServersPreviewData.truncatedDetail,
        )
    }
}

/**
 * MCP 服务器详情页 OAuth 等待浏览器预览。
 *
 * 展示详情页授权流程等待、重新打开浏览器与取消操作，以及禁用状态的授权选项。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun McpServerDetailOAuthWaitingPreview() {
    AppTheme {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            servers = emptyList(),
            detail = McpServersPreviewData.detail,
            oauthFlow = McpOAuthFlowState.WaitingForBrowser("https://auth.example.com/authorize"),
        )
    }
}

/**
 * MCP 服务器详情页空工具预览。
 *
 * 展示未发现工具时的空态提示与刷新入口，用于检查浅色下的空态排版。
 *
 * @author Joker.X
 */
@ScreenPreviewPhoneAndTablet
@Composable
private fun McpServerDetailScreenEmptyPreview() {
    AppTheme {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            servers = emptyList(),
            detail = McpServersPreviewData.emptyToolsDetail,
        )
    }
}

/** 中文长工具目录预览，覆盖批量启用与未连接状态。 */
@Preview(name = "工具目录", locale = "zh-rCN", widthDp = 384, heightDp = 854)
@Preview(name = "窄屏工具目录", locale = "zh-rCN", widthDp = 320, heightDp = 720)
@Composable
private fun McpServerDirectoryPreview() {
    AppTheme {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            detail = McpServersPreviewData.directory,
        )
    }
}

/** 中文深色工具目录，覆盖批量停用与长说明省略。 */
@Preview(name = "深色工具目录", locale = "zh-rCN", widthDp = 384, heightDp = 854)
@Composable
private fun McpServerDirectoryDarkPreview() {
    val directory = McpServersPreviewData.directory
    AppTheme(darkTheme = true) {
        McpServerDetailScreen(
            uiState = McpServersUiState.Success,
            detail = directory.copy(
                config = directory.config.copy(enabledToolNames = directory.config.tools.map { it.name }.toSet()),
            ),
        )
    }
}
