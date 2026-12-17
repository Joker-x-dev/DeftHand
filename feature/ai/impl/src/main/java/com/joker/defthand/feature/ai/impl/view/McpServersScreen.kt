package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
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
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServersViewModel
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard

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
    // 服务器列表，已合并配置与连接状态。
    val servers by viewModel.servers.collectAsState()
    // 编辑草稿，null 表示弹层关闭。
    val editor by viewModel.editor.collectAsState()
    // 表单校验错误。
    val editorError by viewModel.editorError.collectAsState()
    // 连接测试状态。
    val testState by viewModel.testState.collectAsState()
    // 是否正在保存。
    val saving by viewModel.saving.collectAsState()
    // 待确认删除的服务器。
    val pendingDelete by viewModel.pendingDelete.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()
    // 本地 MCP 服务是否正在监听，用于顶部入口的状态摘要。
    val localHostStatus by McpServerHost.status.collectAsState()

    McpServersScreen(
        uiState = uiState,
        servers = servers,
        editor = editor,
        editorError = editorError,
        testState = testState,
        saving = saving,
        pendingDelete = pendingDelete,
        notice = notice,
        localHostRunning = localHostStatus.running,
        onRetry = viewModel::onRetry,
        onAddClick = viewModel::onAddClick,
        onEditClick = viewModel::onEditClick,
        onEditorDismiss = viewModel::onEditorDismiss,
        onEnabledChange = viewModel::onEnabledChange,
        onNameChange = viewModel::onNameChange,
        onUrlChange = viewModel::onUrlChange,
        onTokenChange = viewModel::onTokenChange,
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
    )
}

/**
 * MCP 服务器页骨架。
 *
 * 阶段分支只由 [uiState] 驱动；服务器列表、编辑弹层、删除确认与操作提示都是独立业务状态。
 * 操作结果通过 Snackbar 提示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param servers 服务器列表
 * @param editor 编辑草稿
 * @param editorError 表单校验错误
 * @param testState 连接测试状态
 * @param saving 是否正在保存
 * @param pendingDelete 待确认删除的服务器
 * @param notice 操作提示
 * @param localHostRunning 本地 MCP 服务是否正在监听
 * @param onRetry 读取失败后的重试回调
 * @param onAddClick 打开新增弹层回调
 * @param onEditClick 打开编辑弹层回调
 * @param onEditorDismiss 关闭编辑弹层回调
 * @param onEnabledChange 启停回调
 * @param onNameChange 名称输入回调
 * @param onUrlChange 地址输入回调
 * @param onTokenChange Token 输入回调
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
 * @author Joker.X
 */
@Composable
internal fun McpServersScreen(
    uiState: McpServersUiState = McpServersUiState.Loading,
    servers: List<McpServerCard> = emptyList(),
    editor: McpServerEditorDraft? = null,
    editorError: McpEditorError? = null,
    testState: McpServerTestState = McpServerTestState.Idle,
    saving: Boolean = false,
    pendingDelete: McpServerCard? = null,
    notice: McpServersNotice? = null,
    localHostRunning: Boolean = false,
    onRetry: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onEditClick: (McpServerCard) -> Unit = {},
    onEditorDismiss: () -> Unit = {},
    onEnabledChange: (McpServerCard, Boolean) -> Unit = { _, _ -> },
    onNameChange: (String) -> Unit = {},
    onUrlChange: (String) -> Unit = {},
    onTokenChange: (String) -> Unit = {},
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
    }
    LaunchedEffect(notice, noticeMessage) {
        if (notice != null && noticeMessage != null) {
            snackbarHostState.showSnackbar(noticeMessage)
            onNoticeConsumed()
        }
    }

    // 服务器列表读取成功后新增入口才可用，读取失败或加载中保持禁用。
    val canAdd = uiState == McpServersUiState.Success
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_mcp_title),
        onBackClick = { navigateBack() },
        topBarActions = {
            AppIconButton(onClick = onAddClick, enabled = canAdd) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                    contentDescription = stringResource(AiImplRes.string.ai_mcp_add),
                    tint = if (canAdd) AppColors.onSurface else AppColors.disabledOnSurface,
                )
            }
        },
        contentShouldConsumePadding = true,
        snackbarHostState = snackbarHostState,
    ) { paddingValues ->
        when (uiState) {
            McpServersUiState.Loading -> PageLoading()
            McpServersUiState.Error -> EmptyError(onRetryClick = onRetry)
            McpServersUiState.Success -> McpServersContent(
                contentPadding = paddingValues,
                servers = servers,
                localHostRunning = localHostRunning,
                onAdd = onAddClick,
                onEditClick = onEditClick,
                onEnabledChange = onEnabledChange,
            )
        }
    }

    McpServerEditorDialog(
        draft = editor,
        error = editorError,
        testState = testState,
        saving = saving,
        onDismiss = onEditorDismiss,
        onNameChange = onNameChange,
        onUrlChange = onUrlChange,
        onTokenChange = onTokenChange,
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
 * MCP 服务器页内容。
 *
 * 服务器列表、空态说明与安全提示都放在同一个可滚动页面内；空态直接给出添加入口说明，
 * 使用户在没有任何服务器时也知道下一步做什么。
 *
 * @param contentPadding 页面安全区边距
 * @param servers 服务器列表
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
    onEditClick: (McpServerCard) -> Unit,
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
                            onClick = { onEditClick(card) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 由编辑草稿构造删除确认条目。
 *
 * 弹层内的删除入口只需要标识与名称，使用草稿当下取值即可，避免为删除再读一次配置。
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
 * MCP 服务器页浅色预览。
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
 * MCP 服务器页深色预览，同时展示空列表形态。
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
