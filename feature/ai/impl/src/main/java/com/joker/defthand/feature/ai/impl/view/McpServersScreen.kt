package com.joker.defthand.feature.ai.impl.view

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTablet
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTabletDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.impl.component.McpDeleteDialog
import com.joker.defthand.feature.ai.impl.component.McpServerEditorDialog
import com.joker.defthand.feature.ai.impl.component.McpServerRow
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerDetailData
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServersViewModel
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun McpServersRoute(
    viewModel: McpServersViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 服务器列表，已合并配置、连接状态与 OAuth 摘要。
    val servers by viewModel.servers.collectAsState()
    // 当前详情数据，null 表示列表页。
    val detail by viewModel.detail.collectAsState()
    // 新增/编辑草稿，null 表示弹层关闭。
    val editor by viewModel.editor.collectAsState()
    // 表单校验错误。
    val editorError by viewModel.editorError.collectAsState()
    // 连接测试状态。
    val testState by viewModel.testState.collectAsState()
    // 是否正在保存、刷新或授权。
    val saving by viewModel.saving.collectAsState()
    // OAuth 授权流程状态。
    val oauthFlow by viewModel.oauthFlow.collectAsState()
    // OAuth 高级选项展开状态。
    val oauthAdvancedExpanded by viewModel.oauthAdvancedExpanded.collectAsState()
    // 待确认删除的服务器。
    val pendingDelete by viewModel.pendingDelete.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()
    // 本地 MCP 服务是否正在监听，用于顶部入口的状态摘要。
    val localHostStatus by McpServerHost.status.collectAsState()

    McpServersScreen(
        uiState = uiState,
        servers = servers,
        detail = detail,
        editor = editor,
        editorError = editorError,
        testState = testState,
        saving = saving,
        oauthFlow = oauthFlow,
        oauthAdvancedExpanded = oauthAdvancedExpanded,
        pendingDelete = pendingDelete,
        notice = notice,
        localHostRunning = localHostStatus.running,
        onRetry = viewModel::onRetry,
        onAddClick = viewModel::onAddClick,
        onServerSelected = viewModel::onServerSelected,
        onDetailBack = viewModel::onDetailBack,
        onEditClick = viewModel::onEditClick,
        onEditorDismiss = viewModel::onEditorDismiss,
        onEnabledChange = viewModel::onEnabledChange,
        onNameChange = viewModel::onNameChange,
        onUrlChange = viewModel::onUrlChange,
        onProtocolModeChange = viewModel::onProtocolModeChange,
        onAuthorizationTypeChange = viewModel::onAuthorizationTypeChange,
        onTokenChange = viewModel::onTokenChange,
        onOAuthClientIdChange = viewModel::onOAuthClientIdChange,
        onOAuthClientSecretChange = viewModel::onOAuthClientSecretChange,
        onOAuthScopeChange = viewModel::onOAuthScopeChange,
        onOAuthAdvancedToggle = viewModel::onOAuthAdvancedToggle,
        onOpenOAuthBrowser = viewModel::onOpenOAuthBrowser,
        onCancelOAuth = viewModel::cancelOAuthFlow,
        onHeaderAdd = viewModel::onHeaderAdd,
        onHeaderRemove = viewModel::onHeaderRemove,
        onHeaderNameChange = viewModel::onHeaderNameChange,
        onHeaderValueChange = viewModel::onHeaderValueChange,
        onTestConnection = viewModel::onTestConnection,
        onSave = viewModel::onSave,
        onDeleteRequest = viewModel::onDeleteRequest,
        onDeleteCancel = viewModel::onDeleteCancel,
        onDeleteConfirm = viewModel::onDeleteConfirm,
        onNoticeConsumed = viewModel::onNoticeConsumed,
        onDetailProtocolModeChange = viewModel::onDetailProtocolModeChange,
        onDetailProfileChange = viewModel::onDetailProfileChange,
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
 * MCP 服务器页骨架。
 *
 * 页面阶段只由 [uiState] 驱动；选中详情时仍留在本路由内展示详情内容并通过返回手势回到列表。
 * 操作提示通过 Snackbar 展示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param servers 服务器列表
 * @param detail 当前详情数据，null 表示列表页
 * @param editor 编辑草稿
 * @param editorError 表单校验错误
 * @param testState 连接测试状态
 * @param saving 是否正在进行保存、刷新或授权
 * @param oauthFlow OAuth 授权流程状态
 * @param oauthAdvancedExpanded OAuth 高级选项区是否展开
 * @param pendingDelete 待确认删除的服务器
 * @param notice 操作提示
 * @param localHostRunning 本地 MCP 服务是否正在监听
 * @param onRetry 读取失败后的重试回调
 * @param onAddClick 打开新增弹层回调
 * @param onServerSelected 进入服务器详情回调
 * @param onDetailBack 详情返回列表回调
 * @param onEditClick 打开编辑弹层回调
 * @param onEditorDismiss 关闭编辑弹层回调
 * @param onEnabledChange 启停回调
 * @param onNameChange 名称输入回调
 * @param onUrlChange 地址输入回调
 * @param onProtocolModeChange 协议模式变化回调
 * @param onAuthorizationTypeChange 认证方式变化回调
 * @param onTokenChange Token 输入回调
 * @param onOAuthClientIdChange OAuth Client ID 输入回调
 * @param onOAuthClientSecretChange OAuth Client Secret 输入回调
 * @param onOAuthScopeChange OAuth Scope 输入回调
 * @param onOAuthAdvancedToggle OAuth 高级选项展开切换回调
 * @param onOpenOAuthBrowser 重新打开浏览器回调
 * @param onCancelOAuth 取消授权回调
 * @param onHeaderAdd 添加请求头回调
 * @param onHeaderRemove 删除请求头回调
 * @param onHeaderNameChange 请求头名称输入回调
 * @param onHeaderValueChange 请求头取值输入回调
 * @param onTestConnection 测试连接回调
 * @param onSave 保存回调
 * @param onDeleteRequest 请求删除回调
 * @param onDeleteCancel 取消删除回调
 * @param onDeleteConfirm 确认删除回调
 * @param onNoticeConsumed 消费提示回调
 * @param onDetailProtocolModeChange 详情页协议模式变化回调
 * @param onDetailProfileChange 详情页名称与地址保存回调
 * @param onDetailAuthorizationTypeChange 详情页认证方式变化回调
 * @param onEditClick 详情页打开编辑弹层回调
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
internal fun McpServersScreen(
    uiState: McpServersUiState = McpServersUiState.Loading,
    servers: List<McpServerCard> = emptyList(),
    detail: McpServerDetailData? = null,
    editor: McpServerEditorDraft? = null,
    editorError: McpEditorError? = null,
    testState: McpServerTestState = McpServerTestState.Idle,
    saving: Boolean = false,
    oauthFlow: McpOAuthFlowState = McpOAuthFlowState.Idle,
    oauthAdvancedExpanded: Boolean = false,
    pendingDelete: McpServerCard? = null,
    notice: McpServersNotice? = null,
    localHostRunning: Boolean = false,
    onRetry: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onServerSelected: (McpServerCard) -> Unit = {},
    onDetailBack: () -> Unit = {},
    onEditClick: (McpServerCard) -> Unit = {},
    onEditorDismiss: () -> Unit = {},
    onEnabledChange: (McpServerCard, Boolean) -> Unit = { _, _ -> },
    onNameChange: (String) -> Unit = {},
    onUrlChange: (String) -> Unit = {},
    onProtocolModeChange: (String) -> Unit = {},
    onAuthorizationTypeChange: (String) -> Unit = {},
    onTokenChange: (String) -> Unit = {},
    onOAuthClientIdChange: (String) -> Unit = {},
    onOAuthClientSecretChange: (String) -> Unit = {},
    onOAuthScopeChange: (String) -> Unit = {},
    onOAuthAdvancedToggle: () -> Unit = {},
    onOpenOAuthBrowser: () -> Unit = {},
    onCancelOAuth: () -> Unit = {},
    onHeaderAdd: () -> Unit = {},
    onHeaderRemove: (Int) -> Unit = {},
    onHeaderNameChange: (Int, String) -> Unit = { _, _ -> },
    onHeaderValueChange: (Int, String) -> Unit = { _, _ -> },
    onTestConnection: () -> Unit = {},
    onSave: () -> Unit = {},
    onDeleteRequest: (McpServerCard) -> Unit = {},
    onDeleteCancel: () -> Unit = {},
    onDeleteConfirm: () -> Unit = {},
    onNoticeConsumed: () -> Unit = {},
    onDetailProtocolModeChange: (String) -> Unit = {},
    onDetailProfileChange: (String, String) -> Unit = { _, _ -> },
    onDetailAuthorizationTypeChange: (String) -> Unit = {},
    onDetailRefresh: () -> Unit = {},
    onDetailToolEnabledChange: (String, Boolean) -> Unit = { _, _ -> },
    onDetailAllToolsEnabledChange: (Boolean) -> Unit = {},
    onDetailAuthorize: () -> Unit = {},
    onDetailClearOAuth: () -> Unit = {},
    onDetailBearerTokenSubmit: (String) -> Unit = {},
    onDetailOAuthOptionsSubmit: (String, String, String) -> Unit = { _, _, _ -> },
) {
    val snackbarHostState = remember { SnackbarHostState() }
    // 提示文案在组合阶段解析，页面不持有资源 id。
    val noticeMessage = when (notice) {
        null -> null
        McpServersNotice.SAVED -> stringResource(AiImplRes.string.ai_mcp_notice_saved)
        McpServersNotice.DELETED -> stringResource(AiImplRes.string.ai_mcp_notice_deleted)
        McpServersNotice.SAVE_FAILED -> stringResource(AiImplRes.string.ai_mcp_notice_save_failed)
        McpServersNotice.DELETE_FAILED -> stringResource(AiImplRes.string.ai_mcp_notice_delete_failed)
        McpServersNotice.TOGGLE_FAILED -> stringResource(AiImplRes.string.ai_mcp_notice_toggle_failed)
        McpServersNotice.OAUTH_DETECTED -> stringResource(AiImplRes.string.ai_mcp_notice_oauth_required)
        McpServersNotice.OAUTH_AUTHORIZED -> stringResource(AiImplRes.string.ai_mcp_notice_oauth_authorized)
        McpServersNotice.OAUTH_CLEARED -> stringResource(AiImplRes.string.ai_mcp_notice_oauth_cleared)
        McpServersNotice.REFRESHED -> stringResource(AiImplRes.string.ai_mcp_notice_refreshed)
        McpServersNotice.REFRESHED_TRUNCATED -> stringResource(AiImplRes.string.ai_mcp_notice_refreshed_truncated)
        McpServersNotice.REFRESH_FAILED -> stringResource(AiImplRes.string.ai_mcp_notice_refresh_failed)
        McpServersNotice.TOKEN_UPDATED -> stringResource(AiImplRes.string.ai_mcp_notice_token_updated)
        McpServersNotice.TOKEN_UPDATE_REQUIRED -> stringResource(AiImplRes.string.ai_mcp_notice_token_required)
        McpServersNotice.OAUTH_OPTIONS_SAVED -> stringResource(AiImplRes.string.ai_mcp_notice_oauth_options_saved)
        McpServersNotice.PROFILE_SAVED -> stringResource(AiImplRes.string.ai_mcp_notice_profile_saved)
        McpServersNotice.INVALID_PROFILE -> stringResource(AiImplRes.string.ai_mcp_notice_invalid_profile)
    }
    LaunchedEffect(notice, noticeMessage) {
        if (notice != null && noticeMessage != null) {
            snackbarHostState.showSnackbar(noticeMessage)
            onNoticeConsumed()
        }
    }

    BackHandler(enabled = detail != null) { onDetailBack() }
    val authorizing = oauthFlow is McpOAuthFlowState.Discovering || oauthFlow is McpOAuthFlowState.WaitingForBrowser
    // 列表读取成功后新增入口可用，读取失败或加载中保持禁用。
    val canAdd = uiState == McpServersUiState.Success && detail == null && !saving
    // 详情页的编辑入口在保存或授权期间禁用，避免并发修改同一配置；刷新还要求服务器已启用。
    val canEdit = uiState == McpServersUiState.Success && detail != null && !saving && !authorizing
    val canRefresh = uiState == McpServersUiState.Success && detail != null && !saving && !authorizing &&
        detail?.config?.enabled == true
    AppScaffold(
        titleText = detail?.config?.name ?: stringResource(AiImplRes.string.ai_mcp_title),
        onBackClick = { if (detail != null) onDetailBack() else navigateBack() },
        topBarActions = {
            if (detail != null) {
                // 编辑入口打开完整表单，可修改自定义请求头与 OAuth 高级选项。
                AppIconButton(
                    onClick = { detailCard(detail, servers).let(onEditClick) },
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
            } else {
                AppIconButton(onClick = onAddClick, enabled = canAdd) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                        contentDescription = stringResource(AiImplRes.string.ai_mcp_add),
                        tint = if (canAdd) AppColors.onSurface else AppColors.disabledOnSurface,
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
                        servers.firstOrNull { it.id == detail.config.id }?.let { card -> onEnabledChange(card, enabled) }
                    },
                    onProfileChange = onDetailProfileChange,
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
                    onDeleteRequest = { detailCard(detail, servers)?.let(onDeleteRequest) },
                )
            } else {
                McpServersContent(
                    contentPadding = paddingValues,
                    servers = servers,
                    localHostRunning = localHostRunning,
                    onAdd = onAddClick,
                    onServerSelected = onServerSelected,
                    onEnabledChange = onEnabledChange,
                )
            }
        }
    }

    McpServerEditorDialog(
        draft = editor,
        error = editorError,
        testState = testState,
        oauthFlow = oauthFlow,
        oauthAdvancedExpanded = oauthAdvancedExpanded,
        saving = saving,
        onDismiss = onEditorDismiss,
        onNameChange = onNameChange,
        onUrlChange = onUrlChange,
        onProtocolModeChange = onProtocolModeChange,
        onAuthorizationTypeChange = onAuthorizationTypeChange,
        onTokenChange = onTokenChange,
        onOAuthClientIdChange = onOAuthClientIdChange,
        onOAuthClientSecretChange = onOAuthClientSecretChange,
        onOAuthScopeChange = onOAuthScopeChange,
        onOAuthAdvancedToggle = onOAuthAdvancedToggle,
        onOpenOAuthBrowser = onOpenOAuthBrowser,
        onCancelOAuth = onCancelOAuth,
        onHeaderAdd = onHeaderAdd,
        onHeaderRemove = onHeaderRemove,
        onHeaderNameChange = onHeaderNameChange,
        onHeaderValueChange = onHeaderValueChange,
        onTest = onTestConnection,
        onSave = onSave,
        onDelete = { editor?.let { draft -> onDeleteRequest(toCard(draft)) } },
    )
    McpDeleteDialog(
        card = pendingDelete,
        onConfirm = onDeleteConfirm,
        onDismiss = onDeleteCancel,
    )
}

/**
 * MCP 服务器列表内容。
 *
 * 服务器列表、空态说明都放在同一个可滚动页面内；空态直接给出添加入口说明，
 * 使用户在没有任何服务器时也知道下一步做什么。列表条目点击进入详情，开关直接控制启停。
 *
 * @param contentPadding 页面安全区边距
 * @param servers 服务器列表
 * @param onAdd 打开新增弹层回调
 * @param onServerSelected 点击条目进入详情回调
 * @param localHostRunning 本地 MCP 服务是否正在监听
 * @param onEditClick 打开编辑弹层回调
 * @param onEnabledChange 启停回调
 * @author Joker.X
 */
@Composable
private fun McpServersContent(
    contentPadding: PaddingValues,
    servers: List<McpServerCard>,
    localHostRunning: Boolean,
    onAdd: () -> Unit,
    onServerSelected: (McpServerCard) -> Unit,
    onEnabledChange: (McpServerCard, Boolean) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "mcp-server-host-entry") {
            // 本地 MCP 服务入口：开放本机工具给外部客户端，与外部服务器配置同页展示。
            McpServerHostEntryCard(running = localHostRunning)
        }
        item(key = "mcp-servers-heading") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_mcp_section_servers,
                topSpacing = 0.dp,
                actionText = servers.size.toString(),
            )
        }
        item(key = "mcp-servers-card") {
            AppCard {
                if (servers.isEmpty()) {
                    EmptyData(
                        modifier = Modifier.height(EmptyCardHeight),
                        message = AiImplRes.string.ai_mcp_empty_title,
                        subtitle = AiImplRes.string.ai_mcp_empty_summary,
                        retryButtonText = AiImplRes.string.ai_mcp_add,
                        onRetryClick = onAdd,
                    )
                } else {
                    servers.forEach { card ->
                        McpServerRow(
                            card = card,
                            onEnabledChange = { enabled -> onEnabledChange(card, enabled) },
                            onClick = { onServerSelected(card) },
                        )
                    }
                }
            }
        }
    }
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
 * 由编辑草稿构造删除确认条目。
 *
 * @param draft 编辑草稿
 * @return 待确认删除的条目
 * @author Joker.X
 */
private fun toCard(draft: McpServerEditorDraft): McpServerCard = McpServerCard(
    id = draft.serverId,
    name = draft.name,
    url = draft.url,
    enabled = draft.enabled,
)

/**
 * MCP 服务器列表页浅色预览，覆盖手机与平板。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun McpServersScreenPreview() {
    AppTheme {
        McpServersScreen(
            uiState = McpServersUiState.Success,
            servers = McpServersPreviewData.cards,
        )
    }
}

/**
 * MCP 服务器页深色预览，展示空列表形态。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun McpServersScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        McpServersScreen(
            uiState = McpServersUiState.Success,
            servers = emptyList(),
        )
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
        McpServersScreen(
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
        McpServersScreen(
            uiState = McpServersUiState.Success,
            servers = listOf(McpServersPreviewData.connected),
            detail = McpServersPreviewData.truncatedDetail,
        )
    }
}

/**
 * MCP 服务器列表加载中预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun McpServersScreenLoadingPreview() {
    AppTheme {
        McpServersScreen(uiState = McpServersUiState.Loading)
    }
}

/**
 * MCP 服务器列表读取失败预览。
 *
 * 展示读取失败时的错误说明与重试入口，便于检查空态操作排布。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun McpServersScreenErrorPreview() {
    AppTheme {
        McpServersScreen(uiState = McpServersUiState.Error)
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
        McpServersScreen(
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
        McpServersScreen(
            uiState = McpServersUiState.Success,
            servers = emptyList(),
            detail = McpServersPreviewData.emptyToolsDetail,
        )
    }
}
