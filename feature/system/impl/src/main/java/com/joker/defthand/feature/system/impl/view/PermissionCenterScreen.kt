package com.joker.defthand.feature.system.impl.view

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.accessibility.A11yServiceController
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityLauncher
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.system.api.R as SystemRes
import com.joker.defthand.feature.system.impl.R as ImplRes
import com.joker.defthand.feature.system.impl.data.PermissionSettingsEntry
import com.joker.defthand.feature.system.impl.component.PermissionCapabilityRow
import com.joker.defthand.feature.system.impl.component.PermissionHealthRow
import com.joker.defthand.feature.system.impl.component.permissionSection
import com.joker.defthand.feature.system.impl.model.PermissionGroup
import com.joker.defthand.feature.system.impl.model.deniedRuntimeItem
import com.joker.defthand.feature.system.impl.model.PermissionHealthAction
import com.joker.defthand.feature.system.impl.model.PermissionHealthItem
import com.joker.defthand.feature.system.impl.model.action
import com.joker.defthand.feature.system.impl.preview.PermissionCenterPreviewParameterProvider
import com.joker.defthand.feature.system.impl.preview.PermissionCenterPreviewState
import com.joker.defthand.feature.system.impl.viewmodel.PermissionCenterViewModel

/**
 * 权限中心路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun PermissionCenterRoute(
    viewModel: PermissionCenterViewModel = hiltViewModel(),
) {
    // 三条执行通道的授权状态。
    val uiState by viewModel.uiState.collectAsState()
    // 应用列表读取是否已授权。
    val appListGranted by viewModel.appListGranted.collectAsState()
    // 悬浮窗是否已授权。
    val overlayGranted by viewModel.overlayGranted.collectAsState()
    // 通知是否已开启。
    val notifyGranted by viewModel.notifyGranted.collectAsState()
    // 补充八项权限的就绪状态。
    val healthItems by viewModel.healthItems.collectAsState()

    // 日历、位置与本地网络只能通过系统授权弹窗授予。
    val context = LocalContext.current
    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        deniedRuntimeItem(grants, Build.VERSION.SDK_INT)?.let { item ->
            PermissionSettingsEntry.offerAppSettings(context, item)
        }
    }

    // 权限项点击：运行时权限发起系统申请，特殊权限跳转对应系统设置页。
    val onHealthItemClick: (PermissionHealthItem) -> Unit = { item ->
        when (val action = item.action(Build.VERSION.SDK_INT)) {
            is PermissionHealthAction.RequestPermissions ->
                runtimePermissionLauncher.launch(action.permissions.toTypedArray())

            is PermissionHealthAction.OpenSettings -> viewModel.onOpenSettings(action.target)
            PermissionHealthAction.Idle -> Unit
        }
    }

    PermissionCenterScreen(
        uiState = uiState,
        appListGranted = appListGranted,
        overlayGranted = overlayGranted,
        notifyGranted = notifyGranted,
        healthItems = healthItems,
        onOpenPrivilege = viewModel::onOpenPrivilege,
        onHealthItemClick = onHealthItemClick,
    )
}

/**
 * 权限中心页面骨架。
 *
 * 「执行能力」承载 Agent 直接调用的系统能力，「辅助能力」承载悬浮窗、通知、
 * 后台运行与本地网络等运行条件；未授权的权限项点击后跳转系统设置或发起系统申请。
 *
 * @param uiState 全局执行通道状态
 * @param appListGranted 应用列表是否可用
 * @param overlayGranted 悬浮窗是否已授予
 * @param notifyGranted 通知是否已开启
 * @param healthItems 补充八项权限的就绪状态
 * @param onOpenPrivilege 开启高级权限入口回调
 * @param onHealthItemClick 权限项点击回调
 * @author Joker.X
 */
@Composable
fun PermissionCenterScreen(
    uiState: PrivilegeUiState = PrivilegeUiState(),
    appListGranted: Boolean = false,
    overlayGranted: Boolean = false,
    notifyGranted: Boolean = false,
    healthItems: List<PermissionHealthItem> = emptyList(),
    onOpenPrivilege: () -> Unit = {},
    onHealthItemClick: (PermissionHealthItem) -> Unit = {},
) {
    val context = LocalContext.current
    AppScaffold(
        titleText = stringResource(SystemRes.string.system_permission_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        PermissionCenterContent(
            contentPadding = paddingValues,
            uiState = uiState,
            appListGranted = appListGranted,
            overlayGranted = overlayGranted,
            notifyGranted = notifyGranted,
            healthItems = healthItems,
            onOpenAppList = { CapabilityLauncher.launch(context, Capability.APP_LIST) },
            onOpenA11y = {
                // 持有写入安全设置时静默开启，否则展示引导弹层去系统设置。
                if (A11yServiceController.isWriteSecureSettingsGranted()) {
                    CapabilityLauncher.launch(context, Capability.A11Y)
                } else {
                    AppBottomSheetState.showContent(content = { A11yGuideSheet() })
                }
            },
            onOpenPrivilege = onOpenPrivilege,
            onOpenOverlay = { CapabilityLauncher.launch(context, Capability.OVERLAY) },
            onOpenNotify = { CapabilityLauncher.launch(context, Capability.NOTIFY) },
            onHealthItemClick = onHealthItemClick,
        )
    }
}

/**
 * 权限中心页面内容。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 全局执行通道状态
 * @param appListGranted 应用列表是否可用
 * @param overlayGranted 悬浮窗是否已授予
 * @param notifyGranted 通知是否已开启
 * @param healthItems 补充八项权限的就绪状态
 * @param onOpenAppList 应用列表入口回调
 * @param onOpenA11y 辅助点击入口回调
 * @param onOpenPrivilege 高级权限入口回调
 * @param onOpenOverlay 悬浮窗入口回调
 * @param onOpenNotify 通知入口回调
 * @param onHealthItemClick 权限项点击回调
 * @author Joker.X
 */
@Composable
private fun PermissionCenterContent(
    contentPadding: PaddingValues,
    uiState: PrivilegeUiState,
    appListGranted: Boolean,
    overlayGranted: Boolean,
    notifyGranted: Boolean,
    healthItems: List<PermissionHealthItem>,
    onOpenAppList: () -> Unit,
    onOpenA11y: () -> Unit,
    onOpenPrivilege: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenNotify: () -> Unit,
    onHealthItemClick: (PermissionHealthItem) -> Unit,
) {
    // 执行能力：无障碍、高级权限、应用列表与五项执行类补充权限。
    val executionItems = healthItems.filter { item -> item.id.group == PermissionGroup.EXECUTION }
    // 辅助能力：悬浮窗、通知与后台运行、本地网络两项补充权限。
    val auxiliaryItems = healthItems.filter { item -> item.id.group == PermissionGroup.AUXILIARY }

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        permissionSection("permission-exec", SystemRes.string.permission_center_section_exec) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "permission-exec-a11y") {
                        PermissionCapabilityRow(
                            iconRes = CoreRes.drawable.ic_tabler_accessible,
                            nameResId = CoreRes.string.capability_a11y_name,
                            summaryResId = ImplRes.string.impl_permission_a11y_summary,
                            granted = uiState.a11yRunning,
                            onTextResId = SystemRes.string.permission_center_a11y_on,
                            offTextResId = SystemRes.string.permission_center_a11y_off,
                            onClick = onOpenA11y,
                        )
                    }
                    item(key = "permission-exec-privilege") {
                        PermissionCapabilityRow(
                            iconRes = CoreRes.drawable.ic_tabler_shield,
                            nameResId = CoreRes.string.capability_privilege_name,
                            summaryResId = ImplRes.string.impl_permission_privilege_summary,
                            granted = uiState.privilegedExecution,
                            connectedDetail = stringResource(ImplRes.string.impl_privilege_identity_detail, uiState.privilegeSource.name),
                            onTextResId = SystemRes.string.permission_center_privilege_on,
                            offTextResId = SystemRes.string.permission_center_privilege_off,
                            containerTransform = true,
                            onClick = onOpenPrivilege,
                        )
                    }
                    item(key = "permission-exec-app-list") {
                        PermissionCapabilityRow(
                            iconRes = CoreRes.drawable.ic_tabler_apps,
                            nameResId = CoreRes.string.capability_app_list_name,
                            summaryResId = ImplRes.string.impl_permission_app_list_summary,
                            granted = appListGranted,
                            onTextResId = SystemRes.string.permission_center_app_list_on,
                            offTextResId = SystemRes.string.permission_center_app_list_off,
                            onClick = onOpenAppList,
                        )
                    }
                    executionItems.forEach { healthItem ->
                        item(key = healthItem.id) {
                            PermissionHealthRow(item = healthItem, onClick = { onHealthItemClick(healthItem) })
                        }
                    }
                }
            }
        }
        permissionSection("permission-assist", SystemRes.string.permission_center_section_assist) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "permission-assist-overlay") {
                        PermissionCapabilityRow(
                            iconRes = CoreRes.drawable.ic_tabler_picture_in_picture,
                            nameResId = CoreRes.string.capability_overlay_name,
                            summaryResId = ImplRes.string.impl_permission_overlay_summary,
                            granted = overlayGranted,
                            onTextResId = SystemRes.string.permission_center_overlay_on,
                            offTextResId = SystemRes.string.permission_center_overlay_off,
                            onClick = onOpenOverlay,
                        )
                    }
                    item(key = "permission-assist-notify") {
                        PermissionCapabilityRow(
                            iconRes = CoreRes.drawable.ic_tabler_bell,
                            nameResId = CoreRes.string.capability_notify_name,
                            summaryResId = ImplRes.string.impl_permission_notify_summary,
                            granted = notifyGranted,
                            onTextResId = SystemRes.string.permission_center_notify_on,
                            offTextResId = SystemRes.string.permission_center_notify_off,
                            onClick = onOpenNotify,
                        )
                    }
                    auxiliaryItems.forEach { healthItem ->
                        item(key = healthItem.id) {
                            PermissionHealthRow(item = healthItem, onClick = { onHealthItemClick(healthItem) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * 开启辅助点击引导弹层。
 *
 * 仅提供「去系统设置」，不放置取消按钮；点击后关闭弹层并打开系统无障碍设置。
 *
 * @author Joker.X
 */
@Composable
private fun A11yGuideSheet() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalMedium),
    ) {
        AppBasicComponent(
            title = stringResource(SystemRes.string.permission_center_a11y_guide_title),
            summary = stringResource(SystemRes.string.permission_center_a11y_guide_summary),
        )
        AppCard {
            AppListGroup {
                item(key = "settings") {
                    A11yGuideStep(number = 1, textResId = SystemRes.string.permission_center_a11y_guide_step1)
                }
                item(key = "service") {
                    A11yGuideStep(number = 2, textResId = SystemRes.string.permission_center_a11y_guide_step2)
                }
                item(key = "return") {
                    A11yGuideStep(number = 3, textResId = SystemRes.string.permission_center_a11y_guide_step3)
                }
            }
        }
        Spacer(modifier = Modifier.height(SpaceVerticalMedium))
        AppButton(
            text = stringResource(SystemRes.string.permission_center_a11y_action_go),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                AppBottomSheetState.hide()
                A11yServiceController.openAccessibilitySettings()
            },
            style = AppButtonStyle.OUTLINED,
        )
    }
}

/**
 * 引导步骤行。
 *
 * @param number 步骤序号
 * @param textResId 步骤文案资源 ID
 * @author Joker.X
 */
@Composable
private fun A11yGuideStep(number: Int, textResId: Int) {
    AppBasicComponent(
        title = stringResource(textResId),
        startAction = { AppText(number.toString(), level = AppTextLevel.SECONDARY) },
    )
}

/**
 * 权限中心页面浅色预览。
 *
 * @param state 执行通道状态与权限检测结果的组合
 * @author Joker.X
 */
@ScreenPreview
@Preview(name = "中文", locale = "zh-rCN", widthDp = 360, heightDp = 1320, showBackground = true)
@Composable
private fun PermissionCenterPreview(
    // 覆盖全部就绪、全部未授权与部分授权三种权限组合。
    @PreviewParameter(PermissionCenterPreviewParameterProvider::class) state: PermissionCenterPreviewState,
) {
    AppTheme {
        PermissionCenterScreen(
            uiState = state.privilege,
            appListGranted = state.snapshot.appListGranted,
            overlayGranted = state.snapshot.overlayGranted,
            notifyGranted = state.snapshot.notifyGranted,
            healthItems = state.snapshot.healthItems(),
        )
    }
}

/**
 * 权限中心页面深色预览。
 *
 * @param state 执行通道状态与权限检测结果的组合
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PermissionCenterPreviewDark(
    // 覆盖全部就绪、全部未授权与部分授权三种权限组合。
    @PreviewParameter(PermissionCenterPreviewParameterProvider::class) state: PermissionCenterPreviewState,
) {
    AppTheme(darkTheme = true) {
        PermissionCenterScreen(
            uiState = state.privilege,
            appListGranted = state.snapshot.appListGranted,
            overlayGranted = state.snapshot.overlayGranted,
            notifyGranted = state.snapshot.notifyGranted,
            healthItems = state.snapshot.healthItems(),
        )
    }
}
