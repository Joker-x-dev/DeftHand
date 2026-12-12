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
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeWirelessViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 无线调试子标签路由入口。
 *
 * 负责补齐本地网络运行时权限后，再触发配对服务发现与连接。
 *
 * @param contentPadding 页面安全区边距
 * @param viewModel 无线调试子标签 ViewModel
 * @author Joker.X
 */
@Composable
fun PrivilegeWirelessTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: PrivilegeWirelessViewModel = hiltViewModel(),
) {
    // 特权服务是否正在启动。
    val starting by viewModel.starting.collectAsState()
    // 无线调试是否已在本会话完成配对。
    val adbPaired by viewModel.adbPaired.collectAsState()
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
    // 授权结果：仅当由点击触发时才继续连接流程，避免进入页面的预申请误触发配对。
    var pendingConnect by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        if (pendingConnect) {
            pendingConnect = false
            viewModel.onConnectWireless()
        }
    }
    // 进入页面时预先申请本地网络权限，避免用户打开系统配对弹层后才授权导致配对失败。
    LaunchedEffect(localNetworkPermission) {
        if (localNetworkPermission != null &&
            ContextCompat.checkSelfPermission(context, localNetworkPermission) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(localNetworkPermission)
        }
    }
    // 点击「配对并连接」：先补齐本地网络权限，再开始发现与配对。
    val requestConnect: () -> Unit = {
        val granted = localNetworkPermission == null ||
            ContextCompat.checkSelfPermission(context, localNetworkPermission) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.onConnectWireless()
        } else {
            pendingConnect = true
            permissionLauncher.launch(localNetworkPermission)
        }
    }

    PrivilegeWirelessTabScreen(
        contentPadding = contentPadding,
        starting = starting,
        adbPaired = adbPaired,
        onConnectWireless = requestConnect,
        onOpenDeveloperSettings = viewModel::onOpenDeveloperSettings,
    )
}

/**
 * 无线调试子标签界面。
 *
 * 三步开启流程：打开无线调试、获取配对码、回到妙手配对并连接；
 * 可操作步骤在右侧提供文本入口，避免重复按钮。
 *
 * @param contentPadding 页面安全区边距
 * @param starting 特权服务是否正在启动
 * @param adbPaired 无线调试是否已配对
 * @param onConnectWireless 配对并连接回调
 * @param onOpenDeveloperSettings 打开开发者选项回调
 * @author Joker.X
 */
@Composable
fun PrivilegeWirelessTabScreen(
    contentPadding: PaddingValues = PaddingValues(),
    starting: Boolean = false,
    adbPaired: Boolean = false,
    onConnectWireless: () -> Unit = {},
    onOpenDeveloperSettings: () -> Unit = {},
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "privilege-wireless-steps-title") {
            SectionHeading(titleResId = CoreRes.string.privilege_section_steps, topSpacing = 0.dp)
        }
        item(key = "privilege-wireless-steps") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    // 第一步：打开无线调试，右侧提供去设置入口。
                    item(key = "privilege-wireless-enable") {
                        AppArrowPreference(
                            title = "1  ${stringResource(SystemRes.string.privilege_wireless_step_enable_title)}",
                            summary = stringResource(SystemRes.string.privilege_wireless_step_enable_summary),
                            endActions = {
                                AppText(
                                    text = stringResource(SystemRes.string.privilege_wireless_action_settings),
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.primary,
                                )
                            },
                            onClick = onOpenDeveloperSettings,
                        )
                    }
                    item(key = "privilege-wireless-pair") {
                        AppBasicComponent(
                            title = "2  ${stringResource(SystemRes.string.privilege_wireless_step_pair_title)}",
                            summary = stringResource(SystemRes.string.privilege_wireless_step_pair_summary),
                        )
                    }
                    // 第三步：配对并连接，右侧提供去配对入口。
                    item(key = "privilege-wireless-connect") {
                        AppArrowPreference(
                            title = "3  ${stringResource(SystemRes.string.privilege_wireless_step_connect_title)}",
                            summary = stringResource(SystemRes.string.privilege_wireless_step_connect_summary),
                            enabled = !starting,
                            endActions = {
                                AppText(
                                    text = stringResource(SystemRes.string.privilege_wireless_action_pair),
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.primary,
                                )
                            },
                            onClick = onConnectWireless,
                        )
                    }
                }
            }
        }
        item(key = "privilege-wireless-status") {
            AppText(
                text = stringResource(
                    if (adbPaired) {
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
 * 无线调试子标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PrivilegeWirelessTabPreviewDark() {
    AppTheme(darkTheme = true) {
        PrivilegeWirelessTabScreen(adbPaired = true)
    }
}
