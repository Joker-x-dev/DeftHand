package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.foundation.layout.padding
import com.joker.defthand.core.ui.component.list.animatedPageItem
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.McpServerRow
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.preview.McpServersPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServersViewModel

/**
 * MCP 服务器页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun McpServersRoute(
    viewModel: McpServersViewModel = hiltViewModel<McpServersViewModel, McpServersViewModel.Factory>(
        creationCallback = { it.create(null) },
    ),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 服务器列表，已合并配置、连接状态与 OAuth 摘要。
    val servers by viewModel.servers.collectAsState()
    // 最近一次操作结果提示。
    val notice by viewModel.notice.collectAsState()
    // 本地 MCP 服务是否正在监听，用于顶部入口的状态摘要。
    val localHostStatus by McpServerHost.status.collectAsState()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onPageResume() }
    McpServersScreen(
        uiState = uiState,
        servers = servers,
        notice = notice,
        localHostRunning = localHostStatus.running,
        onRetry = viewModel::onRetry,
        onAddClick = { AiNavigator.toMcpServerEditor() },
        onServerSelected = { AiNavigator.toMcpServerDetail(it.id) },
        onEnabledChange = viewModel::onEnabledChange,
        onNoticeConsumed = viewModel::onNoticeConsumed,
    )
}

/**
 * MCP 服务器页骨架。
 *
 * 操作提示通过 Snackbar 展示并立即消费，避免重组时重复弹出。
 *
 * @param uiState 页面阶段
 * @param servers 服务器列表
 * @param notice 操作提示
 * @param localHostRunning 本地 MCP 服务是否正在监听
 * @param onRetry 读取失败后的重试回调
 * @param onAddClick 打开新增页面回调
 * @param onServerSelected 进入服务器详情回调
 * @param onEnabledChange 启停回调
 * @param onNoticeConsumed 消费提示回调
 * @author Joker.X
 */
@Composable
internal fun McpServersScreen(
    uiState: McpServersUiState = McpServersUiState.Loading,
    servers: List<McpServerCard> = emptyList(),
    notice: McpServersNotice? = null,
    localHostRunning: Boolean = false,
    onRetry: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onServerSelected: (McpServerCard) -> Unit = {},
    onEnabledChange: (McpServerCard, Boolean) -> Unit = { _, _ -> },
    onNoticeConsumed: () -> Unit = {},
) {
    McpNoticeEffect(notice, onNoticeConsumed)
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
    ) { paddingValues ->
        when (uiState) {
            McpServersUiState.Loading -> PageLoading()
            McpServersUiState.Error -> EmptyError(onRetryClick = onRetry)
            McpServersUiState.Success -> McpServersContent(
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

/**
 * 服务器列表与详情共用的操作反馈。
 * @param notice 待展示的提示
 * @param onNoticeConsumed 提示消费回调
 */
@Composable
internal fun McpNoticeEffect(
    notice: McpServersNotice?,
    onNoticeConsumed: () -> Unit,
) {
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
            AppSnackbar.show(message = noticeMessage)
            onNoticeConsumed()
        }
    }
}

/**
 * MCP 服务器列表内容。
 *
 * 服务器列表、空态说明都放在同一个可滚动页面内；空态直接给出添加入口说明，
 * 使用户在没有任何服务器时也知道下一步做什么。列表条目点击进入详情，开关直接控制启停。
 *
 * @param contentPadding 页面安全区边距
 * @param servers 服务器列表
 * @param onAdd 打开新增页面回调
 * @param onServerSelected 点击条目进入详情回调
 * @param localHostRunning 本地 MCP 服务是否正在监听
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
        animatedPageItem(key = "mcp-server-host-entry") {
            // 本地 MCP 服务入口：开放本机工具给外部客户端，与外部服务器配置同页展示。
            McpServerHostEntryCard(running = localHostRunning)
        }
        animatedPageItem(key = "mcp-servers-card") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_mcp_section_servers)) {
                    AppText(
                        text = servers.size.toString(),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceSecondary,
                    )
                }
                AppCard(modifier = Modifier.animateContentSize()) {
                    if (servers.isEmpty()) {
                        EmptyData(
                            modifier = Modifier.height(EmptyCardHeight),
                            message = AiImplRes.string.ai_mcp_empty_title,
                            subtitle = AiImplRes.string.ai_mcp_empty_summary,
                            retryButtonText = AiImplRes.string.ai_mcp_add,
                            onRetryClick = onAdd,
                        )
                    } else {
                        AppListGroup {
                            servers.forEach { card ->
                                item(key = card.id) {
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
        }
    }
}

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
