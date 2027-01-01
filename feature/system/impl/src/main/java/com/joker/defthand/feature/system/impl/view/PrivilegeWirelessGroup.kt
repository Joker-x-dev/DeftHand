package com.joker.defthand.feature.system.impl.view

import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.automation.privilege.adb.AdbMdnsDiscovery
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes
import com.joker.defthand.feature.system.impl.component.PermissionListRow
import com.joker.defthand.feature.system.impl.pairing.PairingChannelHealth
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingStatus

/**
 * 无线调试准备与配对状态分组。
 *
 * 准备区依次展示通知权限、无障碍权限、一键开始配对与手动入口；
 * 配对行展示配对阶段、等待配对码提示和失败重试入口，配对码输入统一由通知栏承接。
 *
 * @param starting 特权服务是否正在启动
 * @param connected 特权服务是否已连接
 * @param pairingStatus 当前配对状态
 * @param pairingDiscovery 配对服务发现状态
 * @param pairingActive 配对会话是否进行中
 * @param pairingRepairing 是否处于重新配对流程
 * @param notificationsEnabled 通知权限是否已开启
 * @param accessibilityEnabled 无障碍通道是否可用
 * @param channelHealth 配对通知渠道健康度
 * @param onStartPairing 开始配对回调
 * @param onCancelPairing 取消当前会话
 * @param onRePair 重新配对回调
 * @param onRequestNotification 通知权限或通知渠道入口回调
 * @param onOpenAccessibilitySettings 打开无障碍设置回调
 * @param onOpenDeveloperSettings 打开无线调试设置回调
 * @author Joker.X
 */
@Composable
internal fun PrivilegeWirelessGroup(
    starting: Boolean = false,
    connected: Boolean = false,
    pairingStatus: WirelessPairingStatus = WirelessPairingStatus.NotPaired,
    pairingDiscovery: AdbMdnsDiscovery = AdbMdnsDiscovery.Idle,
    pairingActive: Boolean = false,
    pairingRepairing: Boolean = false,
    notificationsEnabled: Boolean = false,
    accessibilityEnabled: Boolean = false,
    channelHealth: PairingChannelHealth = PairingChannelHealth.Ready,
    onStartPairing: () -> Unit = {},
    onCancelPairing: () -> Unit = {},
    onRePair: () -> Unit = {},
    onRequestNotification: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenDeveloperSettings: () -> Unit = {},
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = "privilege-wireless-notify") {
                val title = stringResource(ImplRes.string.impl_permission_notifications)
                if (notificationsEnabled && channelHealth == PairingChannelHealth.Ready) {
                    PermissionListRow(
                        title = title,
                        value = stringResource(SystemRes.string.privilege_wireless_notify_enabled),
                        enabled = false,
                    )
                } else if (!notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionListRow(
                        title = title,
                        value = stringResource(SystemRes.string.privilege_wireless_notify_action_enable),
                        summary = stringResource(SystemRes.string.privilege_wireless_notify_summary),
                        onClick = onRequestNotification,
                    )
                } else {
                    AppArrowPreference(
                        title = title,
                        summary = stringResource(
                            when {
                                !notificationsEnabled -> SystemRes.string.privilege_wireless_notify_summary
                                channelHealth == PairingChannelHealth.Off ->
                                    SystemRes.string.privilege_wireless_notify_channel_off
                                else -> SystemRes.string.privilege_wireless_notify_channel_lowered
                            },
                        ),
                        onClick = onRequestNotification,
                    )
                }
            }
            item(key = "privilege-wireless-a11y") {
                val title = stringResource(ImplRes.string.impl_permission_accessibility)
                if (accessibilityEnabled) {
                    PermissionListRow(
                        title = title,
                        value = stringResource(SystemRes.string.privilege_wireless_a11y_enabled),
                        enabled = false,
                    )
                } else {
                    AppArrowPreference(
                        title = title,
                        summary = stringResource(SystemRes.string.privilege_wireless_a11y_summary),
                        onClick = onOpenAccessibilitySettings,
                    )
                }
            }
            // 失败后会话可能仍在等待输入，保留取消和重试入口。
            val failed = pairingStatus is WirelessPairingStatus.Failed
            val busy = !failed && (pairingActive || pairingStatus == WirelessPairingStatus.Pairing ||
                pairingStatus == WirelessPairingStatus.Connecting)
            item(key = "privilege-wireless-start") {
                AppStatusSwitchingPreference(
                    title = when {
                        failed || (busy && (pairingRepairing || pairingStatus != WirelessPairingStatus.NotPaired)) ->
                            pairingStatusTitle(pairingStatus, pairingRepairing)
                        busy -> stringResource(ImplRes.string.impl_permission_waiting)
                        else -> stringResource(ImplRes.string.impl_permission_pair)
                    },
                    summary = when {
                        busy || failed -> pairingStatusSummary(
                            pairingStatus,
                            pairingDiscovery,
                            pairingActive,
                            accessibilityEnabled,
                        )
                        starting -> stringResource(ImplRes.string.impl_privilege_wireless_service_starting)
                        else -> null
                    },
                    status = stringResource(
                        when {
                            failed -> SystemRes.string.privilege_wireless_status_retry
                            connected -> SystemRes.string.privilege_wireless_repair_action
                            else -> SystemRes.string.privilege_wireless_start_action_start
                        },
                    ),
                    switching = busy || starting,
                    onClick = when {
                        busy || starting -> null
                        failed && pairingActive -> onRePair
                        else -> onStartPairing
                    },
                )
            }
            animatedListItem(key = "privilege-wireless-cancel", expanded = pairingActive) {
                AppBasicComponent(
                    title = stringResource(SystemRes.string.privilege_wireless_start_action_cancel),
                    enabled = pairingActive,
                    onClick = { if (pairingActive) onCancelPairing() },
                )
            }
            item(key = "privilege-wireless-manual") {
                AppArrowPreference(
                    title = stringResource(SystemRes.string.privilege_wireless_manual_title),
                    summary = stringResource(SystemRes.string.privilege_wireless_manual_summary),
                    onClick = onOpenDeveloperSettings,
                )
            }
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
            stringResource(ImplRes.string.impl_privilege_code_found)
        accessibilityEnabled ->
            stringResource(SystemRes.string.privilege_wireless_status_waiting_auto)
        else ->
            stringResource(SystemRes.string.privilege_wireless_status_waiting_notify)
    }
    WirelessPairingStatus.Pairing -> null
    WirelessPairingStatus.Connecting -> stringResource(SystemRes.string.privilege_wireless_searching)
    WirelessPairingStatus.Running -> null
    is WirelessPairingStatus.Failed -> status.message.ifBlank {
        stringResource(ImplRes.string.impl_privilege_code_retry)
    }
}
