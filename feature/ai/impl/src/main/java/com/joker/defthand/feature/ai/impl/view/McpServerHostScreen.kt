package com.joker.defthand.feature.ai.impl.view

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogListItem
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.dialog.AppListDialog
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.preview.McpServerHostPreviewData
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpExposureTier
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpLocalNetworkPermission
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerClientConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerConfirmation
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHostSettings
import com.joker.defthand.feature.ai.impl.state.McpServerHostUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServerHostViewModel
import androidx.compose.foundation.layout.PaddingValues

/**
 * 本地 MCP 服务设置页路由入口。
 *
 * 逐项收集页面阶段、服务配置、运行状态、访问令牌、可用分级与权限状态，并把用户操作转交 ViewModel。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun McpServerHostRoute(
    viewModel: McpServerHostViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 服务配置：启停、局域网、端口、开放分级、Root 与敏感确认开关。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 服务运行状态：是否监听、实际端口、局域网地址与启动异常。
    val status by viewModel.status.collectAsStateWithLifecycle()
    // 明文访问令牌，仅在页面内存中保留。
    val token by viewModel.token.collectAsStateWithLifecycle()
    // 当前设备与配置下存在可用工具的分级；null 表示尚未计算完成。
    val availableTiers by viewModel.availableTiers.collectAsStateWithLifecycle()
    // 系统通知是否可用，决定敏感确认开关与敏感调用的处理方式。
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    // 本地网络权限是否已具备，开启局域网访问时用于提示授权。
    val localNetworkGranted by viewModel.localNetworkGranted.collectAsStateWithLifecycle()
    // 设备是否具备可用的 Root 能力。
    val rootAvailable by viewModel.rootAvailable.collectAsStateWithLifecycle()
    // 最近调用记录，用于展示最近 24 小时条数。
    val recentCalls by viewModel.recentCalls.collectAsStateWithLifecycle()

    // 从系统设置或授权弹层返回时重新读取权限、Root 与可用分级。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPageResumed()
    }

    McpServerHostScreen(
        uiState = uiState,
        settings = settings,
        status = status,
        token = token,
        availableTiers = availableTiers,
        notificationsEnabled = notificationsEnabled,
        localNetworkGranted = localNetworkGranted,
        rootAvailable = rootAvailable,
        recentCalls = recentCalls,
        onRetry = viewModel::retry,
        onEnabledChange = viewModel::onEnabledChange,
        onLanEnabledChange = viewModel::onLanEnabledChange,
        onPortChange = viewModel::onPortChange,
        onTierEnabledChange = viewModel::onTierEnabledChange,
        onAllowRootChange = viewModel::onAllowRootChange,
        onConfirmSensitiveChange = viewModel::onConfirmSensitiveChange,
        onRegenerateToken = viewModel::regenerateToken,
        onRefreshPermissions = viewModel::onPageResumed,
    )
}

/**
 * 本地 MCP 服务设置页骨架。
 *
 * 阶段分支只由 [uiState] 驱动；关闭服务时只保留总开关，其余连接、分级与安全配置一并隐藏。
 * 本地网络权限被拒绝时给出前往系统设置的引导弹层。
 *
 * @param uiState 页面阶段
 * @param settings 服务配置
 * @param status 服务运行状态
 * @param token 明文访问令牌
 * @param availableTiers 当前设备存在可用工具的分级
 * @param notificationsEnabled 系统通知是否可用
 * @param localNetworkGranted 本地网络权限是否已具备
 * @param rootAvailable 是否具备 Root 能力
 * @param recentCalls 内存中的最近调用记录
 * @param nowMs 当前时间毫秒数，用于统计最近 24 小时调用条数
 * @param onRetry 读取失败后的重试回调
 * @param onEnabledChange 服务总开关回调
 * @param onLanEnabledChange 局域网访问开关回调
 * @param onPortChange 首选端口变更回调
 * @param onTierEnabledChange 单个开放分级开关回调
 * @param onAllowRootChange 允许 Root 开关回调
 * @param onConfirmSensitiveChange 敏感调用确认开关回调
 * @param onRegenerateToken 重新生成访问令牌回调
 * @param onRefreshPermissions 权限状态刷新回调
 * @author Joker.X
 */
@Composable
internal fun McpServerHostScreen(
    uiState: McpServerHostUiState = McpServerHostUiState.Loading,
    settings: McpServerHostSettings = McpServerHostSettings(),
    status: McpServerHost.Status = McpServerHost.Status(),
    token: String? = null,
    availableTiers: Set<McpExposureTier>? = null,
    notificationsEnabled: Boolean = true,
    localNetworkGranted: Boolean = true,
    rootAvailable: Boolean = false,
    recentCalls: List<McpServerCallRecord> = emptyList(),
    nowMs: Long = System.currentTimeMillis(),
    onRetry: () -> Unit = {},
    onEnabledChange: (Boolean) -> Unit = {},
    onLanEnabledChange: (Boolean) -> Unit = {},
    onPortChange: (Int) -> Unit = {},
    onTierEnabledChange: (McpExposureTier, Boolean) -> Unit = { _, _ -> },
    onAllowRootChange: (Boolean) -> Unit = {},
    onConfirmSensitiveChange: (Boolean) -> Unit = {},
    onRegenerateToken: () -> Unit = {},
    onRefreshPermissions: () -> Unit = {},
) {
    val context = LocalContext.current
    // 本地网络权限引导弹层，仅在用户拒绝系统授权后展示。
    var showLocalNetworkGuide by remember { mutableStateOf(false) }
    val localNetworkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onRefreshPermissions()
        if (!granted) {
            // 未授权时回退开关，避免服务已绑定到局域网却无法被其他设备连接
            onLanEnabledChange(false)
            showLocalNetworkGuide = true
        }
    }
    val requestLocalNetwork = {
        if (!McpLocalNetworkPermission.isRequired() || McpLocalNetworkPermission.isGranted(context)) {
            onRefreshPermissions()
        } else {
            localNetworkLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    AppScaffold(
        titleText = stringResource(AiImplRes.string.mcp_host_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            McpServerHostUiState.Loading -> PageLoading()
            McpServerHostUiState.Error -> EmptyError(onRetryClick = onRetry)
            McpServerHostUiState.Success -> McpServerHostContent(
                contentPadding = paddingValues,
                settings = settings,
                status = status,
                token = token,
                availableTiers = availableTiers,
                notificationsEnabled = notificationsEnabled,
                localNetworkGranted = localNetworkGranted,
                rootAvailable = rootAvailable,
                recentCalls = recentCalls,
                nowMs = nowMs,
                onEnabledChange = onEnabledChange,
                onLanEnabledChange = onLanEnabledChange,
                onPortChange = onPortChange,
                onTierEnabledChange = onTierEnabledChange,
                onAllowRootChange = onAllowRootChange,
                onConfirmSensitiveChange = onConfirmSensitiveChange,
                onRegenerateToken = onRegenerateToken,
                onRequestLocalNetwork = requestLocalNetwork,
            )
        }
    }
    AppConfirmDialog(
        show = showLocalNetworkGuide,
        onDismissRequest = { showLocalNetworkGuide = false },
        title = stringResource(AiImplRes.string.mcp_host_lan),
        summary = stringResource(AiImplRes.string.mcp_host_lan_permission_missing),
        confirmText = stringResource(AiImplRes.string.mcp_host_open_settings),
        onConfirm = {
            showLocalNetworkGuide = false
            openAppSystemPage(context)
        },
        onCancel = { showLocalNetworkGuide = false },
    )
}

/**
 * 本地 MCP 服务设置页内容。
 *
 * 页面由总开关、连接配置、开放能力与安全活动四个分组构成；端口、开放高级分级、允许 Root 与
 * 重新生成令牌都需要二次确认，避免误操作放宽外部客户端权限。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 服务配置
 * @param status 服务运行状态
 * @param token 明文访问令牌
 * @param availableTiers 当前设备存在可用工具的分级
 * @param notificationsEnabled 系统通知是否可用
 * @param localNetworkGranted 本地网络权限是否已具备
 * @param rootAvailable 是否具备 Root 能力
 * @param recentCalls 内存中的最近调用记录
 * @param nowMs 当前时间毫秒数，用于统计最近 24 小时调用条数
 * @param onEnabledChange 服务总开关回调
 * @param onLanEnabledChange 局域网访问开关回调
 * @param onPortChange 首选端口变更回调
 * @param onTierEnabledChange 单个开放分级开关回调
 * @param onAllowRootChange 允许 Root 开关回调
 * @param onConfirmSensitiveChange 敏感调用确认开关回调
 * @param onRegenerateToken 重新生成访问令牌回调
 * @param onRequestLocalNetwork 请求或刷新本地网络权限回调
 * @author Joker.X
 */
@Composable
private fun McpServerHostContent(
    contentPadding: PaddingValues,
    settings: McpServerHostSettings,
    status: McpServerHost.Status,
    token: String?,
    availableTiers: Set<McpExposureTier>?,
    notificationsEnabled: Boolean,
    localNetworkGranted: Boolean,
    rootAvailable: Boolean,
    recentCalls: List<McpServerCallRecord>,
    nowMs: Long,
    onEnabledChange: (Boolean) -> Unit,
    onLanEnabledChange: (Boolean) -> Unit,
    onPortChange: (Int) -> Unit,
    onTierEnabledChange: (McpExposureTier, Boolean) -> Unit,
    onAllowRootChange: (Boolean) -> Unit,
    onConfirmSensitiveChange: (Boolean) -> Unit,
    onRegenerateToken: () -> Unit,
    onRequestLocalNetwork: () -> Unit,
) {
    val context = LocalContext.current
    // 端口输入弹层是否展示。
    var showPortDialog by remember { mutableStateOf(false) }
    // 端口输入草稿，确认前只停留在界面。
    var portDraft by remember { mutableStateOf("") }
    // 令牌操作列表是否展示。
    var showTokenMenu by remember { mutableStateOf(false) }
    // 重新生成令牌的二次确认是否展示。
    var showRegenerateConfirm by remember { mutableStateOf(false) }
    // 等待确认开放的高级分级，null 表示没有待确认分级。
    var pendingTier by remember { mutableStateOf<McpExposureTier?>(null) }
    // 允许 Root 的二次确认是否展示。
    var showRootConfirm by remember { mutableStateOf(false) }

    val port = status.port ?: settings.port
    // 开启局域网时客户端多在另一台设备上，地址与复制的配置都优先使用局域网地址。
    val urls = McpServerClientConfig.endpointUrls(settings.lanEnabled, status.lanAddresses, port)
    val primaryUrl = urls.first()
    val recentCallCount = McpServerClientConfig.recentCalls(recentCalls, nowMs).size
    val copiedLabel = stringResource(AiImplRes.string.mcp_host_copied)
    // 复制配置文本：包含令牌的文本标记为敏感内容，避免出现在剪贴板预览中。
    val copyText: (String, Boolean) -> Unit = { text, sensitive ->
        copyWithSensitivity(context, text, sensitive)
        Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
    }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "mcp-host-switch") {
            AppCard {
                AppListGroup {
                    item {
                        val summary = when {
                            status.error == McpServerHost.StatusError.FOREGROUND_REJECTED ->
                                stringResource(AiImplRes.string.mcp_host_status_foreground_rejected)
                            status.error == McpServerHost.StatusError.BIND_FAILED ->
                                stringResource(AiImplRes.string.mcp_host_status_bind_failed)
                            status.running -> stringResource(AiImplRes.string.mcp_host_status_running) + " · " + primaryUrl
                            settings.enabled -> stringResource(AiImplRes.string.mcp_host_status_stopped)
                            else -> stringResource(AiImplRes.string.mcp_host_entry_summary)
                        }
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.mcp_host_enable),
                            summary = summary,
                            checked = settings.enabled,
                            onCheckedChange = onEnabledChange,
                        )
                    }
                }
            }
        }
        // 关闭时服务完全不监听（包括本机地址），其余设置一并隐藏。
        if (!settings.enabled) return@MiuixPageLazyColumn

        item(key = "mcp-host-connection-heading") {
            SectionHeading(titleResId = AiImplRes.string.mcp_host_group_connection)
        }
        item(key = "mcp-host-connection") {
            AppCard {
                AppListGroup {
                    item {
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.mcp_host_url),
                            summary = urls.joinToString("\n"),
                            onClick = { copyText(primaryUrl, false) },
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.mcp_host_token),
                            summary = stringResource(AiImplRes.string.mcp_host_token_summary),
                            onClick = { showTokenMenu = true },
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.mcp_host_lan),
                            summary = stringResource(
                                if (settings.lanEnabled && !localNetworkGranted) {
                                    AiImplRes.string.mcp_host_lan_permission_missing
                                } else {
                                    AiImplRes.string.mcp_host_lan_summary
                                },
                            ),
                            checked = settings.lanEnabled,
                            onCheckedChange = { enabled ->
                                onLanEnabledChange(enabled)
                                if (enabled) onRequestLocalNetwork()
                            },
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.mcp_host_port),
                            endActions = {
                                AppText(
                                    text = settings.port.toString(),
                                    level = AppTextLevel.CAPTION,
                                    color = AppColors.onSurfaceVariantActions,
                                )
                            },
                            onClick = {
                                portDraft = settings.port.toString()
                                showPortDialog = true
                            },
                        )
                    }
                }
            }
        }

        item(key = "mcp-host-tiers-heading") {
            SectionHeading(titleResId = AiImplRes.string.mcp_host_group_tiers)
        }
        item(key = "mcp-host-tiers") {
            AppCard {
                AppListGroup {
                    McpExposureTier.entries.forEach { tier ->
                        item(key = tier.wireValue) {
                            // 本机缺少所需权限或工具被关闭时置灰并按关闭展示。
                            // 可用分级尚未计算完成时按不可用展示，避免提前开放没有工具的分级
                            val available = availableTiers?.contains(tier) == true
                            AppSwitchPreference(
                                title = stringResource(McpServerConfirmation.tierTitleRes(tier)),
                                summary = stringResource(mcpTierSummaryRes(tier)),
                                checked = tier in settings.tiers && available,
                                enabled = available,
                                onCheckedChange = { enabled ->
                                    when {
                                        !enabled -> onTierEnabledChange(tier, false)
                                        tier.defaultEnabled -> onTierEnabledChange(tier, true)
                                        else -> pendingTier = tier
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "mcp-host-security-heading") {
            SectionHeading(titleResId = AiImplRes.string.mcp_host_group_security)
        }
        item(key = "mcp-host-security") {
            AppCard {
                AppListGroup {
                    item {
                        if (notificationsEnabled) {
                            AppSwitchPreference(
                                title = stringResource(AiImplRes.string.mcp_host_confirm_sensitive),
                                summary = stringResource(AiImplRes.string.mcp_host_confirm_sensitive_summary),
                                checked = settings.confirmSensitive,
                                onCheckedChange = onConfirmSensitiveChange,
                            )
                        } else {
                            // 通知不可用时敏感调用会被拒绝，点击该行前往系统通知设置。
                            AppArrowPreference(
                                title = stringResource(AiImplRes.string.mcp_host_confirm_sensitive),
                                summary = stringResource(AiImplRes.string.mcp_host_notification_missing),
                                onClick = { openNotificationSettings(context) },
                            )
                        }
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.mcp_host_allow_root),
                            summary = stringResource(AiImplRes.string.mcp_host_allow_root_summary),
                            checked = settings.allowRoot && rootAvailable,
                            enabled = rootAvailable,
                            onCheckedChange = { enabled ->
                                if (enabled) showRootConfirm = true else onAllowRootChange(false)
                            },
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.mcp_host_calls),
                            summary = stringResource(AiImplRes.string.mcp_host_calls_summary, recentCallCount),
                            onClick = { AiNavigator.toMcpServerCalls() },
                        )
                    }
                }
            }
        }
    }

    // 端口输入：合法范围内才允许确认，越界或非数字在输入框摘要处即时提示。
    val parsedPort = McpServerClientConfig.parsePort(portDraft)
    AppInputDialog(
        show = showPortDialog,
        value = portDraft,
        onValueChange = { input -> portDraft = input.filter { it.isDigit() }.take(5) },
        onDismissRequest = { showPortDialog = false },
        title = stringResource(AiImplRes.string.mcp_host_port),
        summary = if (portDraft.isNotEmpty() && parsedPort == null) {
            stringResource(AiImplRes.string.mcp_host_port_invalid)
        } else {
            null
        },
        label = stringResource(AiImplRes.string.mcp_host_port),
        maxLength = 5,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
        confirmEnabled = parsedPort != null,
        onConfirm = { input ->
            val value = McpServerClientConfig.parsePort(input) ?: return@AppInputDialog
            onPortChange(value)
        },
        onCancel = { showPortDialog = false },
    )

    // 令牌操作列表：未读取到令牌时只保留重新生成入口。
    val tokenMenuItems = buildList {
        if (token != null) {
            add(AppDialogListItem(text = stringResource(AiImplRes.string.mcp_host_copy_claude_code)))
            add(AppDialogListItem(text = stringResource(AiImplRes.string.mcp_host_copy_json)))
            add(AppDialogListItem(text = stringResource(AiImplRes.string.mcp_host_copy_token)))
        }
        add(AppDialogListItem(text = stringResource(AiImplRes.string.mcp_host_token_regenerate)))
    }
    AppListDialog(
        show = showTokenMenu,
        title = stringResource(AiImplRes.string.mcp_host_token),
        items = tokenMenuItems,
        onItemClick = { index ->
            showTokenMenu = false
            val currentToken = token
            if (currentToken == null) {
                showRegenerateConfirm = true
            } else {
                when (index) {
                    0 -> copyText(McpServerClientConfig.claudeCodeCommand(primaryUrl, currentToken), true)
                    1 -> copyText(McpServerClientConfig.jsonConfig(primaryUrl, currentToken), true)
                    2 -> copyText(currentToken, true)
                    else -> showRegenerateConfirm = true
                }
            }
        },
        onDismissRequest = { showTokenMenu = false },
    )

    AppConfirmDialog(
        show = pendingTier != null,
        onDismissRequest = { pendingTier = null },
        title = pendingTier?.let { tier ->
            stringResource(
                AiImplRes.string.mcp_host_tier_enable_title,
                stringResource(McpServerConfirmation.tierTitleRes(tier)),
            )
        },
        summary = pendingTier?.let { tier ->
            stringResource(
                AiImplRes.string.mcp_host_tier_enable_message,
                stringResource(mcpTierSummaryRes(tier)),
            )
        },
        confirmText = stringResource(AiImplRes.string.mcp_host_enable_action),
        destructive = true,
        onConfirm = {
            val tier = pendingTier
            pendingTier = null
            if (tier != null) onTierEnabledChange(tier, true)
        },
        onCancel = { pendingTier = null },
    )

    AppConfirmDialog(
        show = showRootConfirm,
        onDismissRequest = { showRootConfirm = false },
        title = stringResource(AiImplRes.string.mcp_host_allow_root),
        summary = stringResource(AiImplRes.string.mcp_host_allow_root_message),
        confirmText = stringResource(AiImplRes.string.mcp_host_enable_action),
        destructive = true,
        onConfirm = {
            showRootConfirm = false
            onAllowRootChange(true)
        },
        onCancel = { showRootConfirm = false },
    )

    AppConfirmDialog(
        show = showRegenerateConfirm,
        onDismissRequest = { showRegenerateConfirm = false },
        title = stringResource(AiImplRes.string.mcp_host_token_regenerate),
        summary = stringResource(AiImplRes.string.mcp_host_token_regenerate_summary),
        confirmText = stringResource(AiImplRes.string.mcp_host_token_regenerate),
        destructive = true,
        onConfirm = {
            showRegenerateConfirm = false
            onRegenerateToken()
        },
        onCancel = { showRegenerateConfirm = false },
    )
}

/**
 * 复制文本到系统剪贴板，敏感内容附加隐私标记。
 *
 * @param context 应用上下文
 * @param text 待复制文本
 * @param sensitive 是否为包含令牌的敏感内容
 */
private fun copyWithSensitivity(context: Context, text: String, sensitive: Boolean) {
    runCatching {
        val clip = ClipData.newPlainText("DeftHand MCP", text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
}

/** 打开系统通知设置页。 */
private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }.onFailure { openAppSystemPage(context) }
}

/** 打开本应用的系统详情页，用于手动授予本地网络等权限。 */
private fun openAppSystemPage(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName),
            ),
        )
    }
}

/**
 * 获取分级说明的字符串资源。
 *
 * @param tier 工具所属分级
 * @return 分级说明资源标识
 */
private fun mcpTierSummaryRes(tier: McpExposureTier): Int = when (tier) {
    McpExposureTier.BASIC -> AiImplRes.string.mcp_tier_basic_summary
    McpExposureTier.DEVICE_CONTROL -> AiImplRes.string.mcp_tier_device_control_summary
    McpExposureTier.SCREEN -> AiImplRes.string.mcp_tier_screen_summary
    McpExposureTier.PERSONAL -> AiImplRes.string.mcp_tier_personal_summary
    McpExposureTier.CREDENTIALS -> AiImplRes.string.mcp_tier_credentials_summary
    McpExposureTier.SYSTEM_MODIFY -> AiImplRes.string.mcp_tier_system_modify_summary
    McpExposureTier.TERMINAL -> AiImplRes.string.mcp_tier_terminal_summary
    McpExposureTier.WEB -> AiImplRes.string.mcp_tier_web_summary
}

/** 本地 MCP 服务设置页浅色预览：运行中、开放局域网且已开放屏幕分级。 */
@ScreenPreview
@Composable
private fun McpServerHostScreenPreview() {
    AppTheme {
        McpServerHostScreen(
            uiState = McpServerHostUiState.Success,
            settings = McpServerHostPreviewData.enabledSettings,
            status = McpServerHostPreviewData.runningStatus,
            token = McpServerHostPreviewData.PREVIEW_TOKEN,
            availableTiers = McpExposureTier.entries.toSet(),
            notificationsEnabled = true,
            localNetworkGranted = true,
            rootAvailable = true,
            recentCalls = listOf(McpServerHostPreviewData.successCall, McpServerHostPreviewData.expiredCall),
            nowMs = McpServerHostPreviewData.NOW_MS,
        )
    }
}

/** 本地 MCP 服务设置页深色预览：默认关闭状态，仅展示总开关。 */
@ScreenPreviewDark
@Composable
private fun McpServerHostScreenDarkPreview() {
    AppTheme(darkTheme = true) {
        McpServerHostScreen(
            uiState = McpServerHostUiState.Success,
            settings = McpServerHostPreviewData.disabledSettings,
            status = McpServerHostPreviewData.stoppedStatus,
            token = null,
            availableTiers = McpExposureTier.defaults,
            notificationsEnabled = false,
            localNetworkGranted = false,
            rootAvailable = false,
        )
    }
}

/** 本地 MCP 服务设置页浅色预览：端口监听失败与通知不可用状态。 */
@ScreenPreview
@Composable
private fun McpServerHostScreenBindFailedPreview() {
    AppTheme {
        McpServerHostScreen(
            uiState = McpServerHostUiState.Success,
            settings = McpServerHostPreviewData.enabledSettings.copy(lanEnabled = false, tiers = McpExposureTier.defaults),
            status = McpServerHostPreviewData.bindFailedStatus,
            token = McpServerHostPreviewData.PREVIEW_TOKEN,
            availableTiers = setOf(McpExposureTier.BASIC, McpExposureTier.DEVICE_CONTROL),
            notificationsEnabled = false,
            localNetworkGranted = false,
            rootAvailable = false,
        )
    }
}
