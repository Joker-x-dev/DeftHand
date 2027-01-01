package com.joker.defthand.feature.system.impl.view

import com.joker.defthand.core.automation.privilege.PrivilegeTransport
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityLauncher
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes
import com.joker.defthand.feature.system.impl.data.PermissionSettingsEntry
import com.joker.defthand.feature.system.impl.component.PermissionListRow
import com.joker.defthand.feature.system.impl.component.permissionSection
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.runtimePermissions
import com.joker.defthand.feature.system.impl.pairing.setup.PairingSettingsLauncher
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeAdbViewModel
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeRootViewModel
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeWirelessViewModel

/**
 * 高级权限入口与系统权限回调。
 *
 * 负责补齐本地网络运行时权限、发起通知权限申请，并收集配对会话与能力状态；
 * 用户点击开始配对后由 ViewModel 触发自动引导或回退手动流程。
 *
 * @param adbViewModel 命令与复制操作
 * @param rootViewModel 特权服务状态与 Root 操作
 * @param viewModel 无线配对状态与操作
 * @author Joker.X
 */
@Composable
internal fun PrivilegeServiceRoute(
    adbViewModel: PrivilegeAdbViewModel = hiltViewModel(),
    rootViewModel: PrivilegeRootViewModel = hiltViewModel(),
    viewModel: PrivilegeWirelessViewModel = hiltViewModel(),
) {
    // 各连接方式共享同一份特权服务连接与启动状态。
    val service by rootViewModel.uiState.collectAsState()
    // 当前连接最近一次触摸提交的返回结果。
    val touchSubmission by rootViewModel.touchSubmission.collectAsState()
    // 当前配对状态。
    val pairingStatus by viewModel.pairingStatus.collectAsState()
    // 配对服务发现状态。
    val pairingDiscovery by viewModel.pairingDiscovery.collectAsState()
    // 配对会话是否进行中。
    val pairingActive by viewModel.pairingActive.collectAsState()
    // 是否处于重新配对流程。
    val pairingRepairing by viewModel.pairingRepairing.collectAsState()
    // 通知权限是否已开启。
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsState()
    // 无障碍通道是否可用。
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsState()
    // 配对通知渠道健康度。
    val channelHealth by viewModel.channelHealth.collectAsState()
    val context = LocalContext.current
    // 本地网络运行时权限随系统版本变化，未授予时系统会拦截 NSD 发现并弹出「选择要连接的设备」弹层。
    val localNetworkPermission = remember {
        PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(Build.VERSION.SDK_INT).firstOrNull()
    }
    // 授权结果：仅当由开始配对触发时才继续流程，避免进入页面的预申请误触发配对。
    var pendingStart by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (pendingStart) {
            pendingStart = false
            if (granted) {
                viewModel.onStartPairing()
            } else {
                PermissionSettingsEntry.offerAppSettings(context, PermissionHealthItemId.LOCAL_NETWORK)
            }
        }
    }
    // 通知权限变化后刷新渠道健康度。
    LaunchedEffect(notificationsEnabled) {
        viewModel.refreshChannelHealth()
    }
    // 返回页面时重新读取渠道健康度，覆盖用户在系统通知设置中的调整。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        rootViewModel.refreshShizuku()
        viewModel.refreshChannelHealth()
    }
    // 开始配对前补齐本地网络权限，取消不经过权限申请。
    val startPairing: () -> Unit = {
        val granted = localNetworkPermission == null ||
            ContextCompat.checkSelfPermission(context, localNetworkPermission) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.onStartPairing()
        } else {
            pendingStart = true
            permissionLauncher.launch(localNetworkPermission)
        }
    }
    // 通知入口：未授权时发起动态申请，已授权但渠道异常时跳系统通知设置。
    val requestNotification: () -> Unit = {
        if (notificationsEnabled) {
            PairingSettingsLauncher.openNotificationSettings(context)
        } else {
            CapabilityLauncher.launch(context, Capability.NOTIFY)
        }
    }

    PrivilegeServiceScreen(
        service = service,
        adbCommand = adbViewModel.adbCommand,
        onCopy = adbViewModel::onCopyAdbCommand,
        onRefresh = rootViewModel::refresh,
        onStart = rootViewModel::startByRoot,
        onShizuku = rootViewModel::connectShizuku,
        onDisconnect = rootViewModel::confirmDisconnect,
        touchSubmission = touchSubmission,
    ) {
        PrivilegeWirelessGroup(
            starting = service.starting,
            connected = service.privilegeConnected,
            pairingStatus = pairingStatus,
            pairingDiscovery = pairingDiscovery,
            pairingActive = pairingActive,
            pairingRepairing = pairingRepairing,
            notificationsEnabled = notificationsEnabled,
            accessibilityEnabled = accessibilityEnabled,
            channelHealth = channelHealth,
            onStartPairing = startPairing,
            onCancelPairing = viewModel::onCancelPairing,
            onRePair = viewModel::onRePair,
            onRequestNotification = requestNotification,
            onOpenAccessibilitySettings = A11yServiceController::openAccessibilitySettings,
            onOpenDeveloperSettings = {
                if (!PairingSettingsLauncher.openDeveloperSettings(context)) {
                    AppSnackbar.show(ImplRes.string.impl_privilege_manual_pairing_path)
                }
            },
        )
    }
}

/**
 * 高级权限页面骨架。
 * @param service 特权服务和 Root 检测状态
 * @param adbCommand 电脑端启动命令
 * @param onCopy 复制命令
 * @param onRefresh 重新检测 Root
 * @param onStart 通过 Root 开启
 * @param touchSubmission 当前连接最近一次宏触摸提交结果
 * @param onDisconnect 确认断开当前服务
 * @param onShizuku 请求授权并通过 Shizuku 启动
 * @param wirelessGroup 无线调试分组
 */
@Composable
private fun PrivilegeServiceScreen(
    service: PrivilegeUiState,
    adbCommand: String,
    onCopy: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onStart: () -> Unit = {},
    onShizuku: () -> Unit = {},
    onDisconnect: () -> Unit = {},
    touchSubmission: Boolean? = null,
    wirelessGroup: @Composable () -> Unit,
) {
    AppScaffold(
        titleText = stringResource(SystemRes.string.privilege_page_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        PrivilegeServiceContent(padding, service, adbCommand, onCopy, onRefresh, onStart, onShizuku, onDisconnect, touchSubmission, wirelessGroup)
    }
}

/**
 * 高级权限状态和三种开启方式共用单一滚动容器。
 * @param padding 页面安全区
 * @param service 特权服务状态
 * @param adbCommand 启动命令
 * @param onCopy 复制命令
 * @param onRefresh 检测 Root
 * @param onStart 启动特权服务
 * @param touchSubmission 当前连接最近一次宏触摸提交结果
 * @param onDisconnect 确认断开当前服务
 * @param onShizuku 请求授权并通过 Shizuku 启动
 * @param wirelessGroup 无线调试分组
 */
@Composable
private fun PrivilegeServiceContent(
    padding: PaddingValues,
    service: PrivilegeUiState,
    adbCommand: String,
    onCopy: () -> Unit,
    onRefresh: () -> Unit,
    onStart: () -> Unit,
    onShizuku: () -> Unit,
    onDisconnect: () -> Unit,
    touchSubmission: Boolean?,
    wirelessGroup: @Composable () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = padding) {
        animatedPageItem("status") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    if (service.privilegeConnected) {
                        item(key = "identity") {
                            PermissionListRow(
                                title = stringResource(ImplRes.string.impl_privilege_identity),
                                summary = when {
                                    service.shellExecution -> stringResource(ImplRes.string.impl_identity_shell_help)
                                    service.rootExecution -> stringResource(ImplRes.string.impl_identity_root_help)
                                    else -> stringResource(ImplRes.string.impl_identity_unknown_help)
                                },
                                value = service.privilegeSource.name,
                            )
                        }
                        item(key = "transport") {
                            PermissionListRow(
                                title = stringResource(ImplRes.string.impl_privilege_transport),
                                value = stringResource(
                                    when (service.transport) {
                                        PrivilegeTransport.SHIZUKU -> ImplRes.string.impl_privilege_transport_shizuku
                                        PrivilegeTransport.DIRECT_ROOT -> ImplRes.string.impl_privilege_transport_root
                                        PrivilegeTransport.WIRELESS -> ImplRes.string.impl_privilege_transport_wireless
                                        PrivilegeTransport.UNKNOWN -> ImplRes.string.impl_privilege_transport_unknown
                                    },
                                ),
                            )
                        }
                    }
                    item(key = "connection") {
                        PermissionListRow(
                            title = stringResource(ImplRes.string.impl_permission_status),
                            summary = stringResource(ImplRes.string.impl_privilege_secure_settings_notice),
                            value = stringResource(
                                when {
                                    service.disconnecting -> ImplRes.string.impl_service_disconnecting
                                    service.starting -> ImplRes.string.impl_privilege_starting
                                    !service.privilegeConnected && service.disconnectedByUser -> ImplRes.string.impl_service_stopped
                                    !service.privilegeConnected && service.connectionLost -> ImplRes.string.impl_service_lost
                                    service.privilegeConnected -> SystemRes.string.permission_center_privilege_on
                                    else -> SystemRes.string.permission_center_privilege_off
                                },
                            ),
                        )
                    }
                    item(key = "secureSettings") {
                        PermissionListRow(
                            title = stringResource(ImplRes.string.impl_secure_settings),
                            value = stringResource(
                                if (service.writeSecureSettingsGranted) ImplRes.string.impl_permission_status_available
                                else ImplRes.string.impl_permission_status_missing,
                            ),
                        )
                    }
                    if (service.privilegedExecution) {
                        item(key = "automation") {
                            PermissionListRow(
                                title = stringResource(ImplRes.string.impl_automation_channel),
                                value = stringResource(
                                    if (service.automationRunning) SystemRes.string.permission_center_privilege_on
                                    else ImplRes.string.impl_channel_idle,
                                ),
                            )
                        }
                        item(key = "macroTouch") {
                            PermissionListRow(
                                title = stringResource(ImplRes.string.impl_macro_touch),
                                value = stringResource(
                                    when (touchSubmission) {
                                        true -> ImplRes.string.impl_touch_accepted
                                        false -> ImplRes.string.impl_touch_failed
                                        null -> ImplRes.string.impl_touch_unused
                                    },
                                ),
                            )
                        }
                    }
                    if (service.privilegeConnected) {
                        item(key = "disconnect") {
                            PermissionListRow(
                                title = stringResource(ImplRes.string.impl_service_disconnect),
                                value = "",
                                enabled = !service.starting,
                                onClick = onDisconnect,
                            )
                        }
                    }
                }
            }
        }
        permissionSection(key = "shizuku", titleResId = ImplRes.string.impl_privilege_transport_shizuku) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PermissionListRow(
                    title = stringResource(ImplRes.string.impl_shizuku_service),
                    summary = stringResource(
                        when {
                            service.privilegeConnected && service.transport != PrivilegeTransport.SHIZUKU ->
                                ImplRes.string.impl_shizuku_other_connection
                            service.shizuku.installed && !service.shizuku.running ->
                                ImplRes.string.impl_shizuku_binder_help
                            else -> ImplRes.string.impl_shizuku_help
                        },
                    ),
                    value = stringResource(
                        when {
                            service.privilegeConnected && service.transport == PrivilegeTransport.SHIZUKU ->
                                SystemRes.string.permission_center_privilege_on
                            service.privilegeConnected -> ImplRes.string.impl_shizuku_inactive
                            !service.shizuku.installed && !service.shizuku.running -> ImplRes.string.impl_shizuku_absent
                            !service.shizuku.running -> ImplRes.string.impl_shizuku_stopped
                            !service.shizuku.authorized -> ImplRes.string.impl_shizuku_grant
                            !service.shizuku.ready -> ImplRes.string.impl_shizuku_update
                            else -> ImplRes.string.impl_shizuku_connect
                        },
                    ),
                    enabled = !service.starting && !service.privilegeConnected && service.shizuku.running,
                    onClick = onShizuku,
                )
            }
        }
        permissionSection(
            key = "wireless",
            titleResId = ImplRes.string.impl_privilege_wireless_heading,
            endWidget = {
                AppInfoTooltip(text = stringResource(ImplRes.string.impl_privilege_wireless_help), compact = true)
            },
            content = wirelessGroup,
        )
        // 外部启动命令和直接 Root 均可替换当前服务，切换前须显式断开。
        if (service.privilegeConnected) return@MiuixPageLazyColumn
        permissionSection(
            key = "adb",
            titleResId = SystemRes.string.privilege_tab_adb,
            endWidget = {
                AppInfoTooltip(text = stringResource(ImplRes.string.impl_privilege_adb_help), compact = true)
            },
        ) {
            PrivilegeAdbGroup(adbCommand, onCopy)
        }
        permissionSection(
            key = "root",
            titleResId = SystemRes.string.privilege_tab_root,
            endWidget = {
                val canRefresh = !service.rootProbing && !service.starting
                AppCategoryTextButton(
                    text = stringResource(
                        when {
                            service.rootProbing -> ImplRes.string.impl_privilege_checking
                            service.starting -> ImplRes.string.impl_privilege_starting
                            else -> ImplRes.string.impl_privilege_refresh
                        },
                    ),
                    color = if (canRefresh) AppColors.primary else AppColors.disabledOnSurface,
                ) {
                    if (canRefresh) onRefresh()
                }
            },
        ) {
            PrivilegeRootGroup(service, onStart)
        }
    }
}

/** 无线调试准备状态预览。 */
@ScreenPreview
@Preview(name = "中文", locale = "zh-rCN", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
private fun PrivilegeServicePreview() {
    AppTheme {
        PrivilegeServiceScreen(PrivilegeUiState(rootProbing = false), "adb shell /data/app/starter") {
            PrivilegeWirelessGroup()
        }
    }
}

/** 等待配对和检测 Root 的深色预览。 */
@ScreenPreviewDark
@Preview(name = "配对中", locale = "zh-rCN", widthDp = 360, heightDp = 1020, showBackground = true)
@Composable
private fun PrivilegeServiceDarkPreview() {
    AppTheme(darkTheme = true) {
        PrivilegeServiceScreen(PrivilegeUiState(rootProbing = true), "adb shell /data/app/starter") {
            PrivilegeWirelessGroup(pairingActive = true, accessibilityEnabled = true, notificationsEnabled = true)
        }
    }
}
