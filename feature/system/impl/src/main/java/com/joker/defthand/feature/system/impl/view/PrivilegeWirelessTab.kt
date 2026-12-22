package com.joker.defthand.feature.system.impl.view

import android.Manifest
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.adb.AdbMdnsDiscovery
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityLauncher
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.impl.pairing.PairingChannelHealth
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingStatus
import com.joker.defthand.feature.system.impl.pairing.setup.PairingSettingsLauncher
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeWirelessViewModel
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 无线调试子标签路由入口。
 *
 * 负责补齐本地网络运行时权限、发起通知权限申请，并收集配对会话与能力状态；
 * 用户点击开始配对后由 ViewModel 触发自动引导或回退手动流程。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel 无线调试子标签 ViewModel
 * @author Joker.X
 */
@Composable
internal fun PrivilegeWirelessTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: PrivilegeWirelessViewModel = hiltViewModel(),
) {
    // 特权服务是否正在启动。
    val starting by viewModel.starting.collectAsState()
    // 无线调试是否已连接。
    val connected by viewModel.connected.collectAsState()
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
    // 本地网络运行时权限：Android 17 用 ACCESS_LOCAL_NETWORK，Android 16 用 NEARBY_WIFI_DEVICES；
    // 未授予时系统会拦截 NSD 发现并弹出「选择要连接的设备」弹层。
    val localNetworkPermission = remember {
        when {
            Build.VERSION.SDK_INT >= 37 -> "android.permission.ACCESS_LOCAL_NETWORK"
            Build.VERSION.SDK_INT >= 36 -> Manifest.permission.NEARBY_WIFI_DEVICES
            else -> null
        }
    }
    // 授权结果：仅当由开始配对触发时才继续流程，避免进入页面的预申请误触发配对。
    var pendingStart by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        if (pendingStart) {
            pendingStart = false
            viewModel.onStartPairing()
        }
    }
    // 进入页面时预先申请本地网络权限，避免用户进入配对弹窗后才授权导致配对失败。
    LaunchedEffect(localNetworkPermission) {
        if (localNetworkPermission != null &&
            ContextCompat.checkSelfPermission(context, localNetworkPermission) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(localNetworkPermission)
        }
    }
    // 通知权限变化后刷新渠道健康度。
    LaunchedEffect(notificationsEnabled) {
        viewModel.refreshChannelHealth()
    }
    // 返回页面时重新读取渠道健康度，覆盖用户在系统通知设置中的调整。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshChannelHealth()
    }
    // 开始或取消配对：进行中直接取消，否则补齐本地网络权限后启动自动引导。
    val togglePairing: () -> Unit = {
        if (pairingActive) {
            viewModel.onCancelPairing()
        } else {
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
    }
    // 通知入口：未授权时发起动态申请，已授权但渠道异常时跳系统通知设置。
    val requestNotification: () -> Unit = {
        if (notificationsEnabled) {
            PairingSettingsLauncher.openNotificationSettings(context)
        } else {
            CapabilityLauncher.launch(context, Capability.NOTIFY)
        }
    }

    PrivilegeWirelessTabScreen(
        contentPadding = contentPadding,
        starting = starting,
        connected = connected,
        pairingStatus = pairingStatus,
        pairingDiscovery = pairingDiscovery,
        pairingActive = pairingActive,
        pairingRepairing = pairingRepairing,
        notificationsEnabled = notificationsEnabled,
        accessibilityEnabled = accessibilityEnabled,
        channelHealth = channelHealth,
        onTogglePairing = togglePairing,
        onRePair = viewModel::onRePair,
        onRequestNotification = requestNotification,
        onOpenAccessibilitySettings = A11yServiceController::openAccessibilitySettings,
        onOpenDeveloperSettings = { PairingSettingsLauncher.openDeveloperSettings(context) },
    )
}

/**
 * 无线调试子标签界面。
 *
 * 准备区依次展示通知权限、无障碍权限、一键开始配对与手动入口；
 * 状态区展示配对阶段、等待配对码提示和失败重试入口，配对码输入统一由通知栏承接。
 *
 * @param contentPadding 页面安全区边距
 * @param starting 特权服务是否正在启动
 * @param connected 无线调试是否已连接
 * @param pairingStatus 当前配对状态
 * @param pairingDiscovery 配对服务发现状态
 * @param pairingActive 配对会话是否进行中
 * @param pairingRepairing 是否处于重新配对流程
 * @param notificationsEnabled 通知权限是否已开启
 * @param accessibilityEnabled 无障碍通道是否可用
 * @param channelHealth 配对通知渠道健康度
 * @param onTogglePairing 开始或取消配对回调
 * @param onRePair 重新配对回调
 * @param onRequestNotification 通知权限或通知渠道入口回调
 * @param onOpenAccessibilitySettings 打开无障碍设置回调
 * @param onOpenDeveloperSettings 打开无线调试设置回调
 * @author Joker.X
 */
@Composable
internal fun PrivilegeWirelessTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    starting: Boolean = false,
    connected: Boolean = false,
    pairingStatus: WirelessPairingStatus = WirelessPairingStatus.NotPaired,
    pairingDiscovery: AdbMdnsDiscovery = AdbMdnsDiscovery.Idle,
    pairingActive: Boolean = false,
    pairingRepairing: Boolean = false,
    notificationsEnabled: Boolean = false,
    accessibilityEnabled: Boolean = false,
    channelHealth: PairingChannelHealth = PairingChannelHealth.Ready,
    onTogglePairing: () -> Unit = {},
    onRePair: () -> Unit = {},
    onRequestNotification: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenDeveloperSettings: () -> Unit = {},
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "privilege-wireless-setup-title") {
            SectionHeading(titleResId = SystemRes.string.privilege_wireless_section_setup, topSpacing = 0.dp)
        }
        item(key = "privilege-wireless-setup") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    // 通知权限：未开启时一键申请；已开启但渠道异常时引导去系统通知设置。
                    item(key = "privilege-wireless-notify") {
                        if (notificationsEnabled && channelHealth == PairingChannelHealth.Ready) {
                            AppBasicComponent(
                                title = stringResource(SystemRes.string.privilege_wireless_notify_title),
                                summary = stringResource(SystemRes.string.privilege_wireless_notify_enabled),
                                endActions = {
                                    AppText(
                                        text = stringResource(SystemRes.string.privilege_wireless_notify_enabled),
                                        level = AppTextLevel.SECONDARY,
                                        color = AppColors.primary,
                                    )
                                },
                            )
                        } else {
                            AppArrowPreference(
                                title = stringResource(SystemRes.string.privilege_wireless_notify_title),
                                summary = when {
                                    !notificationsEnabled ->
                                        stringResource(SystemRes.string.privilege_wireless_notify_summary)
                                    channelHealth == PairingChannelHealth.Off ->
                                        stringResource(SystemRes.string.privilege_wireless_notify_channel_off)
                                    else ->
                                        stringResource(SystemRes.string.privilege_wireless_notify_channel_lowered)
                                },
                                endActions = {
                                    AppText(
                                        text = stringResource(
                                            if (notificationsEnabled) {
                                                SystemRes.string.privilege_wireless_notify_action_open_settings
                                            } else {
                                                SystemRes.string.privilege_wireless_notify_action_enable
                                            },
                                        ),
                                        level = AppTextLevel.SECONDARY,
                                        color = AppColors.primary,
                                    )
                                },
                                onClick = onRequestNotification,
                            )
                        }
                    }
                    // 无障碍权限：开启后自动导航并读取配对码，未开启时引导去系统设置。
                    item(key = "privilege-wireless-a11y") {
                        if (accessibilityEnabled) {
                            AppBasicComponent(
                                title = stringResource(SystemRes.string.privilege_wireless_a11y_title),
                                summary = stringResource(SystemRes.string.privilege_wireless_a11y_enabled),
                                endActions = {
                                    AppText(
                                        text = stringResource(SystemRes.string.privilege_wireless_a11y_enabled),
                                        level = AppTextLevel.SECONDARY,
                                        color = AppColors.primary,
                                    )
                                },
                            )
                        } else {
                            AppArrowPreference(
                                title = stringResource(SystemRes.string.privilege_wireless_a11y_title),
                                summary = stringResource(SystemRes.string.privilege_wireless_a11y_summary),
                                endActions = {
                                    AppText(
                                        text = stringResource(SystemRes.string.privilege_wireless_a11y_action_enable),
                                        level = AppTextLevel.SECONDARY,
                                        color = AppColors.primary,
                                    )
                                },
                                onClick = onOpenAccessibilitySettings,
                            )
                        }
                    }
                    // 一键开始配对：进行中显示取消，结束后恢复开始。
                    item(key = "privilege-wireless-start") {
                        AppArrowPreference(
                            title = stringResource(
                                if (connected) {
                                    SystemRes.string.privilege_wireless_repair_title
                                } else {
                                    SystemRes.string.privilege_wireless_start_title
                                },
                            ),
                            summary = stringResource(
                                if (connected) {
                                    SystemRes.string.privilege_wireless_repair_connected_summary
                                } else {
                                    SystemRes.string.privilege_wireless_start_summary
                                },
                            ),
                            enabled = !starting,
                            endActions = {
                                AppText(
                                    text = stringResource(
                                        if (pairingActive) {
                                            SystemRes.string.privilege_wireless_start_action_cancel
                                        } else if (connected) {
                                            SystemRes.string.privilege_wireless_repair_action
                                        } else {
                                            SystemRes.string.privilege_wireless_start_action_start
                                        },
                                    ),
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.primary,
                                )
                            },
                            onClick = onTogglePairing,
                        )
                    }
                    // 手动入口：无法自动引导或用户希望自行操作时打开无线调试页面。
                    item(key = "privilege-wireless-manual") {
                        AppArrowPreference(
                            title = stringResource(SystemRes.string.privilege_wireless_manual_title),
                            summary = stringResource(SystemRes.string.privilege_wireless_manual_summary),
                            endActions = {
                                AppText(
                                    text = stringResource(SystemRes.string.privilege_wireless_manual_action_settings),
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.primary,
                                )
                            },
                            onClick = onOpenDeveloperSettings,
                        )
                    }
                }
            }
        }
        item(key = "privilege-wireless-status-title") {
            SectionHeading(titleResId = SystemRes.string.privilege_wireless_section_status)
        }
        item(key = "privilege-wireless-status") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "privilege-wireless-status-row") {
                        AppBasicComponent(
                            title = pairingStatusTitle(pairingStatus, pairingRepairing),
                            summary = pairingStatusSummary(
                                status = pairingStatus,
                                discovery = pairingDiscovery,
                                pairingActive = pairingActive,
                                accessibilityEnabled = accessibilityEnabled,
                            ),
                        )
                    }
                    // 配对失败时提供重试入口，重新执行自动引导并等待新的配对码。
                    if (pairingStatus is WirelessPairingStatus.Failed) {
                        item(key = "privilege-wireless-retry") {
                            AppArrowPreference(
                                title = stringResource(SystemRes.string.privilege_wireless_repair_title),
                                summary = pairingStatus.message.ifBlank {
                                    stringResource(SystemRes.string.privilege_wireless_repair_summary)
                                },
                                endActions = {
                                    AppText(
                                        text = stringResource(SystemRes.string.privilege_wireless_status_retry),
                                        level = AppTextLevel.SECONDARY,
                                        color = AppColors.primary,
                                    )
                                },
                                onClick = onRePair,
                            )
                        }
                    }
                }
            }
        }
        item(key = "privilege-wireless-connection") {
            AppText(
                text = stringResource(
                    if (connected) {
                        SystemRes.string.privilege_wireless_paired
                    } else {
                        SystemRes.string.privilege_wireless_unpaired
                    },
                ),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 生成配对状态标题。
 *
 * @param status 当前配对状态
 * @param repairing 是否处于重新配对流程
 * @return 状态标题文案
 */
@Composable
private fun pairingStatusTitle(status: WirelessPairingStatus, repairing: Boolean): String = when (status) {
    WirelessPairingStatus.NotPaired -> stringResource(
        if (repairing) {
            SystemRes.string.privilege_wireless_repair_title
        } else {
            SystemRes.string.privilege_wireless_status_not_paired
        },
    )
    WirelessPairingStatus.Pairing -> stringResource(SystemRes.string.privilege_wireless_status_pairing)
    WirelessPairingStatus.Connecting -> stringResource(SystemRes.string.privilege_wireless_status_connecting)
    WirelessPairingStatus.Running -> stringResource(SystemRes.string.privilege_wireless_status_running)
    is WirelessPairingStatus.Failed -> stringResource(SystemRes.string.privilege_wireless_status_failed)
}

/**
 * 生成配对状态摘要。
 *
 * @param status 当前配对状态
 * @param discovery 配对服务发现状态
 * @param pairingActive 配对会话是否进行中
 * @param accessibilityEnabled 无障碍通道是否可用
 * @return 状态摘要文案，无内容时为 null
 */
@Composable
private fun pairingStatusSummary(
    status: WirelessPairingStatus,
    discovery: AdbMdnsDiscovery,
    pairingActive: Boolean,
    accessibilityEnabled: Boolean,
): String? = when (status) {
    WirelessPairingStatus.NotPaired -> when {
        !pairingActive -> null
        discovery is AdbMdnsDiscovery.Found ->
            stringResource(SystemRes.string.notify_window_found)
        accessibilityEnabled ->
            stringResource(SystemRes.string.privilege_wireless_status_waiting_auto)
        else ->
            stringResource(SystemRes.string.privilege_wireless_status_waiting_notify)
    }
    WirelessPairingStatus.Pairing -> stringResource(SystemRes.string.notify_working_title)
    WirelessPairingStatus.Connecting -> stringResource(SystemRes.string.privilege_wireless_searching)
    WirelessPairingStatus.Running -> stringResource(SystemRes.string.privilege_wireless_connected)
    is WirelessPairingStatus.Failed -> status.message.ifBlank {
        stringResource(SystemRes.string.notify_retry_text)
    }
}

/**
 * 无线调试子标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun PrivilegeWirelessTabPreview() {
    AppTheme {
        PrivilegeWirelessTabScreen()
    }
}

/**
 * 无线调试子标签等待配对码预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun PrivilegeWirelessTabWaitingPreview() {
    AppTheme {
        PrivilegeWirelessTabScreen(
            pairingActive = true,
            notificationsEnabled = true,
            accessibilityEnabled = true,
        )
    }
}

/**
 * 无线调试子标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PrivilegeWirelessTabPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivilegeWirelessTabScreen(
            connected = true,
            pairingStatus = WirelessPairingStatus.Running,
            notificationsEnabled = true,
            accessibilityEnabled = true,
        )
    }
}
