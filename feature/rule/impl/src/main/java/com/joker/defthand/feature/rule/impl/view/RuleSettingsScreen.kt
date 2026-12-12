package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.accessibility.A11yChannel
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.rule.api.model.RuleSettingsEditField
import com.joker.defthand.feature.rule.impl.state.RuleSettingsUiState
import com.joker.defthand.feature.rule.impl.preview.RuleSettingsUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSettingsViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则设置页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSettingsRoute(
    viewModel: RuleSettingsViewModel = hiltViewModel(),
) {
    // 设置项状态与提示文案编辑状态。
    val uiState by viewModel.uiState.collectAsState()
    val editingField by viewModel.editingField.collectAsState()
    val fieldDraft by viewModel.fieldDraft.collectAsState()

    RuleSettingsScreen(
        uiState = uiState,
        editingField = editingField,
        fieldDraft = fieldDraft,
        onSelectAutomatorMode = viewModel::onSelectAutomatorMode,
        onToggleActionToast = viewModel::onToggleActionToast,
        onStartEditField = viewModel::onStartEditField,
        onFieldDraftChange = viewModel::onFieldDraftChange,
        onConfirmEditField = viewModel::onConfirmEditField,
        onCancelEditField = viewModel::onCancelEditField,
        onToggleStatusNotification = viewModel::onToggleStatusNotification,
        onOpenScopeApps = viewModel::onOpenScopeApps,
        onToggleBlockA11y = viewModel::onToggleBlockA11y,
        onToggleBlockA11yFollowMatch = viewModel::onToggleBlockA11yFollowMatch,
        onOpenBlockA11yApps = viewModel::onOpenBlockA11yApps,
        onOpenSnapshot = viewModel::onOpenSnapshot,
        onOpenSnapshotSettings = viewModel::onOpenSnapshotSettings,
        onToggleSnapshotButton = viewModel::onToggleSnapshotButton,
        onToggleActivityService = viewModel::onToggleActivityService,
        onToggleEventService = viewModel::onToggleEventService,
        onToggleTrackService = viewModel::onToggleTrackService,
        onOpenNodeInspector = viewModel::onOpenNodeInspector,
        onOpenDisableApps = viewModel::onOpenDisableApps,
        onOpenDisablePages = viewModel::onOpenDisablePages,
        onOpenActivityLogs = viewModel::onOpenActivityLogs,
        onOpenTriggerLogs = viewModel::onOpenTriggerLogs,
        onOpenA11yEventLogs = viewModel::onOpenA11yEventLogs,
    )
}

/**
 * 规则设置页面骨架
 *
 * @param uiState 页面状态
 * @param editingField 当前正在编辑的字段，为空时没有弹窗
 * @param fieldDraft 当前字段草稿
 * @param onSelectAutomatorMode 执行通道切换回调
 * @param onToggleActionToast 触发提示开关回调
 * @param onStartEditField 进入字段编辑回调
 * @param onFieldDraftChange 字段草稿变化回调
 * @param onConfirmEditField 字段确认回调
 * @param onCancelEditField 字段取消回调
 * @param onToggleStatusNotification 常驻通知开关回调
 * @param onToggleSnapshotButton 快照按钮开关回调
 * @param onToggleActivityService 界面服务开关回调
 * @param onToggleEventService 事件服务开关回调
 * @param onToggleTrackService 悬浮窗追踪开关回调
 * @param onOpenScopeApps 局部无障碍白名单入口回调
 * @param onToggleBlockA11y 局部关闭开关回调
 * @param onToggleBlockA11yFollowMatch 屏蔽列表跟随开关回调
 * @param onOpenBlockA11yApps 屏蔽无障碍列表入口回调
 * @param onOpenSnapshot 快照记录入口回调
 * @param onOpenSnapshotSettings 快照设置入口回调
 * @param onOpenNodeInspector 节点检查入口回调
 * @param onOpenDisableApps 按应用禁用入口回调
 * @param onOpenDisablePages 按页面禁用入口回调
 * @param onOpenActivityLogs 界面日志入口回调
 * @param onOpenTriggerLogs 触发记录入口回调
 * @param onOpenA11yEventLogs 无障碍事件日志入口回调
 * @author Joker.X
 */
@Composable
fun RuleSettingsScreen(
    uiState: RuleSettingsUiState = RuleSettingsUiState(),
    editingField: RuleSettingsEditField? = null,
    fieldDraft: String = "",
    onSelectAutomatorMode: (A11yChannel) -> Unit = {},
    onToggleActionToast: () -> Unit = {},
    onStartEditField: (RuleSettingsEditField) -> Unit = {},
    onFieldDraftChange: (String) -> Unit = {},
    onConfirmEditField: () -> Unit = {},
    onCancelEditField: () -> Unit = {},
    onToggleStatusNotification: () -> Unit = {},
    onToggleSnapshotButton: () -> Unit = {},
    onToggleActivityService: () -> Unit = {},
    onToggleEventService: () -> Unit = {},
    onToggleTrackService: () -> Unit = {},
    onOpenScopeApps: () -> Unit = {},
    onToggleBlockA11y: () -> Unit = {},
    onToggleBlockA11yFollowMatch: () -> Unit = {},
    onOpenBlockA11yApps: () -> Unit = {},
    onOpenSnapshot: () -> Unit = {},
    onOpenSnapshotSettings: () -> Unit = {},
    onOpenNodeInspector: () -> Unit = {},
    onOpenDisableApps: () -> Unit = {},
    onOpenDisablePages: () -> Unit = {},
    onOpenActivityLogs: () -> Unit = {},
    onOpenTriggerLogs: () -> Unit = {},
    onOpenA11yEventLogs: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(CoreRes.string.rule_settings_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleSettingsContent(
            contentPadding = paddingValues,
            uiState = uiState,
            onSelectAutomatorMode = onSelectAutomatorMode,
            onToggleActionToast = onToggleActionToast,
            onStartEditField = onStartEditField,
            onToggleStatusNotification = onToggleStatusNotification,
            onToggleSnapshotButton = onToggleSnapshotButton,
            onToggleActivityService = onToggleActivityService,
            onToggleEventService = onToggleEventService,
            onToggleTrackService = onToggleTrackService,
            onOpenScopeApps = onOpenScopeApps,
            onToggleBlockA11y = onToggleBlockA11y,
            onToggleBlockA11yFollowMatch = onToggleBlockA11yFollowMatch,
            onOpenBlockA11yApps = onOpenBlockA11yApps,
            onOpenSnapshot = onOpenSnapshot,
            onOpenSnapshotSettings = onOpenSnapshotSettings,
            onOpenNodeInspector = onOpenNodeInspector,
            onOpenDisableApps = onOpenDisableApps,
            onOpenDisablePages = onOpenDisablePages,
            onOpenActivityLogs = onOpenActivityLogs,
            onOpenTriggerLogs = onOpenTriggerLogs,
            onOpenA11yEventLogs = onOpenA11yEventLogs,
        )
    }

    // 输入框走统一输入对话框，面板材质与按钮顺序由 core/ui 封装。
    AppInputDialog(
        show = editingField != null,
        value = fieldDraft,
        onValueChange = onFieldDraftChange,
        onDismissRequest = onCancelEditField,
        title = editingField?.let { stringResource(it.titleResId) },
        label = editingField?.let { stringResource(it.hintResId) }.orEmpty(),
        onConfirm = { onConfirmEditField() },
        onCancel = onCancelEditField,
    )
}

/**
 * 规则设置页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onSelectAutomatorMode 执行通道切换回调
 * @param onToggleActionToast 触发提示开关回调
 * @param onStartEditField 进入字段编辑回调
 * @param onToggleStatusNotification 常驻通知开关回调
 * @param onToggleSnapshotButton 快照按钮开关回调
 * @param onToggleActivityService 界面服务开关回调
 * @param onToggleEventService 事件服务开关回调
 * @param onToggleTrackService 悬浮窗追踪开关回调
 * @param onOpenScopeApps 局部无障碍白名单入口回调
 * @param onToggleBlockA11y 局部关闭开关回调
 * @param onToggleBlockA11yFollowMatch 屏蔽列表跟随开关回调
 * @param onOpenBlockA11yApps 屏蔽无障碍列表入口回调
 * @param onOpenSnapshot 快照审查入口回调
 * @param onOpenNodeInspector 节点检查入口回调
 * @param onOpenDisableApps 按应用禁用入口回调
 * @param onOpenDisablePages 按页面禁用入口回调
 * @param onOpenActivityLogs 界面日志入口回调
 * @param onOpenTriggerLogs 触发记录入口回调
 * @param onOpenA11yEventLogs 无障碍事件日志入口回调
 * @author Joker.X
 */
@Composable
private fun RuleSettingsContent(
    contentPadding: PaddingValues,
    uiState: RuleSettingsUiState,
    onSelectAutomatorMode: (A11yChannel) -> Unit,
    onToggleActionToast: () -> Unit,
    onStartEditField: (RuleSettingsEditField) -> Unit,
    onToggleStatusNotification: () -> Unit,
    onToggleSnapshotButton: () -> Unit,
    onToggleActivityService: () -> Unit,
    onToggleEventService: () -> Unit,
    onToggleTrackService: () -> Unit,
    onOpenScopeApps: () -> Unit,
    onToggleBlockA11y: () -> Unit,
    onToggleBlockA11yFollowMatch: () -> Unit,
    onOpenBlockA11yApps: () -> Unit,
    onOpenSnapshot: () -> Unit,
    onOpenSnapshotSettings: () -> Unit,
    onOpenNodeInspector: () -> Unit,
    onOpenDisableApps: () -> Unit,
    onOpenDisablePages: () -> Unit,
    onOpenActivityLogs: () -> Unit,
    onOpenTriggerLogs: () -> Unit,
    onOpenA11yEventLogs: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 每个区块拆成「区块标题」与「设置卡片」两个 item，由列表统一提供区块间距
        item(key = "settings-work-mode-title") {
            SectionHeading(
                titleResId = RuleRes.string.rule_settings_group_work_mode,
                topSpacing = 0.dp,
            )
        }
        item(key = "settings-work-mode-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppDropdownPreference(
                    title = stringResource(RuleRes.string.rule_work_mode_title),
                    startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_route) },
                    itemIcons = A11yChannel.all.map {
                        if (it == A11yChannel.AutomationMode) {
                            RuleRes.drawable.ic_tabler_bolt
                        } else {
                            RuleRes.drawable.ic_tabler_accessible
                        }
                    },
                    summary = stringResource(
                        if (A11yChannel.findByValue(uiState.automatorMode) ==
                            A11yChannel.AutomationMode
                        ) {
                            RuleRes.string.rule_work_mode_automation_summary
                        } else {
                            RuleRes.string.rule_work_mode_accessibility_summary
                        },
                    ),
                    // 选项顺序与执行通道集合一致，序号即下标。
                    items = A11yChannel.all.map {
                        stringResource(
                            if (it == A11yChannel.AutomationMode) {
                                RuleRes.string.rule_work_mode_automation
                            } else {
                                RuleRes.string.rule_work_mode_accessibility
                            },
                        )
                    },
                    selectedIndex = A11yChannel.all.indexOf(
                        A11yChannel.findByValue(uiState.automatorMode),
                    ).coerceAtLeast(0),
                    onSelectedIndexChange = { index ->
                        A11yChannel.all.getOrNull(index)?.let(onSelectAutomatorMode)
                    },
                )
            }
        }
        item(key = "settings-toast-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_toast)
        }
        item(key = "settings-toast-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_settings_toast_enabled),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_bell) },
                            checked = uiState.actionToastEnabled,
                            onCheckedChange = { onToggleActionToast() },
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_toast_text),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_message) },
                            summary = stringResource(RuleRes.string.rule_settings_toast_text_summary),
                            endActions = { SettingsValueText(value = uiState.actionToastText) },
                            onClick = { onStartEditField(RuleSettingsEditField.ToastText) },
                        )
                    }
                }
            }
        }
        item(key = "settings-notification-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_notif)
        }
        item(key = "settings-notification-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item(key = "settings-status-notification") {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_settings_status_notif),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_bell_ringing) },
                            summary = stringResource(RuleRes.string.rule_settings_status_notif_summary),
                            checked = uiState.statusNotification,
                            onCheckedChange = { onToggleStatusNotification() },
                        )
                    }
                    // 通知文案行常驻声明，展开分组承担出现与收起动画，收起时不绘制行间分隔线。
                    item(key = "settings-notif-title", showDivider = uiState.statusNotification) {
                        AppExpandableGroupContent(expanded = uiState.statusNotification) {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_settings_notif_title),
                                startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_heading) },
                                summary = stringResource(RuleRes.string.rule_settings_notif_title_summary),
                                endActions = { SettingsValueText(value = uiState.notifTitle) },
                                onClick = { onStartEditField(RuleSettingsEditField.NotifTitle) },
                            )
                        }
                    }
                    item(key = "settings-notif-text", showDivider = uiState.statusNotification) {
                        AppExpandableGroupContent(expanded = uiState.statusNotification) {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_settings_notif_text),
                                startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_align_left) },
                                summary = stringResource(RuleRes.string.rule_settings_notif_text_summary),
                                endActions = { SettingsValueText(value = uiState.notifText) },
                                onClick = { onStartEditField(RuleSettingsEditField.NotifText) },
                            )
                        }
                    }
                }
            }
        }
        item(key = "settings-scope-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_access)
        }
        item(key = "settings-scope-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_disable_apps),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_apps_off) },
                            summary = stringResource(RuleRes.string.rule_settings_disable_apps_summary),
                            endActions = { SettingsValueText(value = uiState.blockMatchCount.toString()) },
                            onClick = onOpenDisableApps,
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_disable_pages),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_layout_off) },
                            summary = stringResource(RuleRes.string.rule_settings_disable_pages_summary),
                            endActions = { SettingsValueText(value = uiState.disabledPageCount.toString()) },
                            onClick = onOpenDisablePages,
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_scope_apps),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_list_check) },
                            summary = stringResource(RuleRes.string.rule_settings_scope_apps_summary),
                            endActions = {
                                SettingsValueText(
                                    value = if (uiState.scopeAppCount > 0) {
                                        stringResource(
                                            RuleRes.string.rule_settings_scope_apps_count,
                                            uiState.scopeAppCount,
                                        )
                                    } else {
                                        stringResource(RuleRes.string.rule_settings_scope_apps_none)
                                    }
                                )
                            },
                            onClick = onOpenScopeApps,
                        )
                    }
                }
            }
        }
        item(key = "settings-partial-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_partial)
        }
        item(key = "settings-partial-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item(key = "settings-block-a11y") {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_settings_block_a11y),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_shield_off) },
                            // 开关切换不改变摘要文案与换行，避免行高变化导致设置项上下跳动
                            summary = stringResource(RuleRes.string.rule_settings_block_a11y_summary),
                            checked = uiState.enableBlockA11y,
                            onCheckedChange = { onToggleBlockA11y() },
                        )
                    }
                    // 跟随开关与白名单行常驻声明，展开分组承担出现与收起动画，收起时不绘制行间分隔线。
                    item(key = "settings-block-a11y-follow", showDivider = uiState.enableBlockA11y) {
                        AppExpandableGroupContent(expanded = uiState.enableBlockA11y) {
                            AppSwitchPreference(
                                title = stringResource(RuleRes.string.rule_settings_block_follow),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_link) },
                                summary = stringResource(RuleRes.string.rule_settings_block_follow_summary),
                                checked = uiState.blockA11yFollowMatch,
                                onCheckedChange = { onToggleBlockA11yFollowMatch() },
                            )
                        }
                    }
                    item(key = "settings-block-a11y-apps", showDivider = uiState.enableBlockA11y) {
                        AppExpandableGroupContent(expanded = uiState.enableBlockA11y) {
                            AppArrowPreference(
                                title = stringResource(RuleRes.string.rule_block_a11y_apps_title),
                                startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_list_details) },
                                summary = stringResource(RuleRes.string.rule_settings_block_a11y_list_summary),
                                endActions = {
                                    SettingsValueText(
                                        value = if (uiState.blockA11yFollowMatch) {
                                            stringResource(RuleRes.string.rule_settings_block_follow_value)
                                        } else {
                                            uiState.blockA11yCount.toString()
                                        },
                                    )
                                },
                                onClick = onOpenBlockA11yApps,
                            )
                        }
                    }
                }
            }
        }
        item(key = "settings-snapshot-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_snapshot)
        }
        item(key = "settings-snapshot-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_snapshot),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_camera) },
                            summary = stringResource(RuleRes.string.rule_settings_snapshot_summary),
                            onClick = onOpenSnapshot,
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_snapshot_button),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_picture_in_picture) },
                            summary = stringResource(RuleRes.string.rule_snapshot_button_summary),
                            checked = uiState.snapshotButton,
                            onCheckedChange = { onToggleSnapshotButton() },
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_snapshot_settings),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_adjustments) },
                            onClick = onOpenSnapshotSettings,
                        )
                    }
                }
            }
        }
        item(key = "settings-logs-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_logs)
        }
        item(key = "settings-logs-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_activity_log),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_logs) },
                            onClick = onOpenActivityLogs,
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_trigger_log),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_history) },
                            onClick = onOpenTriggerLogs,
                        )
                    }
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_a11y_event_log_title),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_accessible) },
                            onClick = onOpenA11yEventLogs,
                        )
                    }
                }
            }
        }
        item(key = "settings-debug-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_live)
        }
        item(key = "settings-debug-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_activity_service),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_layout) },
                            summary = stringResource(RuleRes.string.rule_activity_service_summary),
                            checked = uiState.activityService,
                            onCheckedChange = { onToggleActivityService() },
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_event_service),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_bolt) },
                            summary = stringResource(RuleRes.string.rule_event_service_summary),
                            checked = uiState.eventService,
                            onCheckedChange = { onToggleEventService() },
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_track_overlay),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_app_window) },
                            summary = stringResource(RuleRes.string.rule_track_overlay_summary),
                            checked = uiState.trackService,
                            onCheckedChange = { onToggleTrackService() },
                        )
                    }
                }
            }
        }
        item(key = "settings-tools-title") {
            SectionHeading(titleResId = RuleRes.string.rule_settings_group_tools)
        }
        item(key = "settings-tools-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_settings_node_inspector),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_hierarchy) },
                            summary = stringResource(RuleRes.string.rule_settings_node_inspector_summary),
                            onClick = onOpenNodeInspector,
                        )
                    }
                }
            }
        }
    }
}
/**
 * 规则设置页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSettingsPreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSettingsUiStatePreviewParameterProvider::class) uiState: RuleSettingsUiState,
) {
    AppTheme {
        RuleSettingsScreen(uiState = uiState)
    }
}

/**
 * 规则设置页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSettingsPreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSettingsUiStatePreviewParameterProvider::class) uiState: RuleSettingsUiState,
) {
    AppTheme(darkTheme = true) {
        RuleSettingsScreen(uiState = uiState)
    }
}

/**
 * 设置行取值文本。
 *
 * 说明放在 `ArrowPreference` 的 summary，当前取值统一放在右侧，保证设置类页面字段行一致。
 *
 * @param value 取值文本
 * @param emphasize 是否强调展示，用于需要用户注意的异常取值
 * @author Joker.X
 */
@Composable
private fun SettingsValueText(value: String, emphasize: Boolean = false) {
    AppText(
        text = value,
        level = AppTextLevel.SECONDARY,
        color = if (emphasize) AppColors.error else AppColors.onSurfaceVariantSummary,
    )
}