package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.impl.editor.component.RuleEditorSheetContent
import com.joker.defthand.feature.rule.impl.preview.RuleSnapshotSettingsUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotSettingsUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSnapshotSettingsViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 快照设置页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSnapshotSettingsRoute(
    viewModel: RuleSnapshotSettingsViewModel = hiltViewModel(),
) {
    // 快照开关状态。
    val uiState by viewModel.uiState.collectAsState()
    // 截屏快照配置弹层与草稿。
    val configVisible by viewModel.configVisible.collectAsState()
    val configApp by viewModel.configApp.collectAsState()
    val configSelector by viewModel.configSelector.collectAsState()

    RuleSnapshotSettingsScreen(
        uiState = uiState,
        configVisible = configVisible,
        configApp = configApp,
        configSelector = configSelector,
        onToggleVolumeTrigger = viewModel::onToggleVolumeTrigger,
        onToggleScreenshotTrigger = viewModel::onToggleScreenshotTrigger,
        onToggleHideStatusBar = viewModel::onToggleHideStatusBar,
        onToggleSaveToast = viewModel::onToggleSaveToast,
        onToggleAutoExport = viewModel::onToggleAutoExport,
        onOpenConfig = viewModel::onOpenConfig,
        onConfigAppChange = viewModel::onConfigAppChange,
        onConfigSelectorChange = viewModel::onConfigSelectorChange,
        onConfirmConfig = viewModel::onConfirmConfig,
        onDismissConfig = viewModel::onDismissConfig,
    )
}

/**
 * 快照设置页面骨架
 *
 * @param uiState 页面状态
 * @param configVisible 截屏快照配置弹层是否展示
 * @param configApp 配置草稿中的目标应用包名
 * @param configSelector 配置草稿中的特征事件选择器
 * @param onToggleVolumeTrigger 音量快照开关回调
 * @param onToggleScreenshotTrigger 截屏快照开关回调
 * @param onToggleHideStatusBar 隐藏状态栏开关回调
 * @param onToggleSaveToast 保存提示开关回调
 * @param onToggleAutoExport 自动保存至下载开关回调
 * @param onOpenConfig 打开截屏快照配置回调
 * @param onConfigAppChange 目标应用输入回调
 * @param onConfigSelectorChange 特征事件选择器输入回调
 * @param onConfirmConfig 保存配置回调
 * @param onDismissConfig 关闭配置弹层回调
 * @author Joker.X
 */
@Composable
fun RuleSnapshotSettingsScreen(
    uiState: RuleSnapshotSettingsUiState = RuleSnapshotSettingsUiState(),
    configVisible: Boolean = false,
    configApp: String = "",
    configSelector: String = "",
    onToggleVolumeTrigger: () -> Unit = {},
    onToggleScreenshotTrigger: () -> Unit = {},
    onToggleHideStatusBar: () -> Unit = {},
    onToggleSaveToast: () -> Unit = {},
    onToggleAutoExport: () -> Unit = {},
    onOpenConfig: () -> Unit = {},
    onConfigAppChange: (String) -> Unit = {},
    onConfigSelectorChange: (String) -> Unit = {},
    onConfirmConfig: () -> Unit = {},
    onDismissConfig: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_settings_snapshot_settings),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleSnapshotSettingsContent(
            contentPadding = paddingValues,
            uiState = uiState,
            onToggleVolumeTrigger = onToggleVolumeTrigger,
            onToggleScreenshotTrigger = onToggleScreenshotTrigger,
            onToggleHideStatusBar = onToggleHideStatusBar,
            onToggleSaveToast = onToggleSaveToast,
            onToggleAutoExport = onToggleAutoExport,
            onOpenConfig = onOpenConfig,
        )
    }

    SnapshotConfigSheet(
        visible = configVisible,
        appId = configApp,
        selector = configSelector,
        onAppIdChange = onConfigAppChange,
        onSelectorChange = onConfigSelectorChange,
        onConfirm = onConfirmConfig,
        onDismissRequest = onDismissConfig,
    )
}

/**
 * 快照设置页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onToggleVolumeTrigger 音量快照开关回调
 * @param onToggleScreenshotTrigger 截屏快照开关回调
 * @param onToggleHideStatusBar 隐藏状态栏开关回调
 * @param onToggleSaveToast 保存提示开关回调
 * @param onToggleAutoExport 自动保存至下载开关回调
 * @param onOpenConfig 打开截屏快照配置回调
 * @author Joker.X
 */
@Composable
private fun RuleSnapshotSettingsContent(
    contentPadding: PaddingValues,
    uiState: RuleSnapshotSettingsUiState,
    onToggleVolumeTrigger: () -> Unit,
    onToggleScreenshotTrigger: () -> Unit,
    onToggleHideStatusBar: () -> Unit,
    onToggleSaveToast: () -> Unit,
    onToggleAutoExport: () -> Unit,
    onOpenConfig: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 每个区块拆成「区块标题」与「设置卡片」两个 item，由列表统一提供区块间距
        item(key = "snapshot-methods-title") {
            SectionHeading(
                titleResId = RuleRes.string.rule_snapshot_capture_methods,
                topSpacing = 0.dp,
            )
        }
        item(key = "snapshot-methods-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item(key = "snapshot-volume-trigger") {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_snapshot_volume),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_volume) },
                            summary = stringResource(RuleRes.string.rule_snapshot_volume_summary),
                            checked = uiState.volumeTrigger,
                            onCheckedChange = { onToggleVolumeTrigger() },
                        )
                    }
                    item(key = "snapshot-screenshot-trigger") {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_snapshot_screenshot),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_camera_plus) },
                            summary = stringResource(RuleRes.string.rule_snapshot_screenshot_summary),
                            checked = uiState.screenshotTrigger,
                            onCheckedChange = { onToggleScreenshotTrigger() },
                        )
                    }
                    item(key = "snapshot-config") {
                        AppArrowPreference(
                            title = stringResource(RuleRes.string.rule_snapshot_config_title),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_camera) },
                            summary = if (uiState.targetAppId.isBlank()) {
                                stringResource(RuleRes.string.rule_snapshot_config_required)
                            } else {
                                stringResource(
                                    RuleRes.string.rule_snapshot_config_summary,
                                    uiState.targetAppId,
                                    uiState.eventSelector,
                                )
                            },
                            onClick = onOpenConfig,
                        )
                    }
                    item(key = "snapshot-save-toast") {
                        AppSwitchPreference(
                            title = stringResource(RuleRes.string.rule_snapshot_toast),
                            startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_bell) },
                            checked = uiState.saveToast,
                            onCheckedChange = { onToggleSaveToast() },
                        )
                    }
                }
            }
        }
        item(key = "snapshot-processing-title") {
            SectionHeading(titleResId = RuleRes.string.rule_snapshot_screenshot_processing)
        }
        item(key = "snapshot-processing-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = stringResource(RuleRes.string.rule_snapshot_hide_status_bar),
                    startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_layout_navbar) },
                    checked = uiState.hideStatusBar,
                    onCheckedChange = { onToggleHideStatusBar() },
                )
            }
        }
        item(key = "snapshot-export-title") {
            SectionHeading(titleResId = RuleRes.string.rule_snapshot_export)
        }
        item(key = "snapshot-export-card") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = stringResource(RuleRes.string.rule_snapshot_auto_export),
                    startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_download) },
                    checked = uiState.autoExport,
                    onCheckedChange = { onToggleAutoExport() },
                )
            }
        }
    }
}

/**
 * 截屏快照触发配置弹层的表单草稿。
 *
 * 弹层内容由全局宿主持有，标题栏动作与内容不在同一组合位置，因此草稿放在共享状态里：
 * 内容写入并同步页面状态，确认动作读取页面状态。
 *
 * @author Joker.X
 */
private class SnapshotConfigSheetForm {
    /** 目标应用包名。 */
    var appId by mutableStateOf("")

    /** 特征事件选择器。 */
    var selector by mutableStateOf("")
}

/**
 * 截屏快照触发配置弹层。
 *
 * 目标应用与特征事件选择器由两张卡片式输入框承载，直接落在弹层背景上；标题栏左侧关闭、
 * 右侧确认，与规则编辑弹层一致。
 *
 * @param visible 弹层是否展示
 * @param appId 打开时的目标应用包名
 * @param selector 打开时的特征事件选择器
 * @param onAppIdChange 目标应用输入回调
 * @param onSelectorChange 特征事件选择器输入回调
 * @param onConfirm 保存回调
 * @param onDismissRequest 关闭回调
 * @author Joker.X
 */
@Composable
private fun SnapshotConfigSheet(
    visible: Boolean,
    appId: String,
    selector: String,
    onAppIdChange: (String) -> Unit,
    onSelectorChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val form = remember { SnapshotConfigSheetForm() }
    // 只为本页打开的弹层收尾，避免进入页面时把其它弹层一起关掉。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) {
            if (shown) {
                AppBottomSheetState.hide()
                shown = false
            }
            return@LaunchedEffect
        }
        // 每次打开都以页面当前配置为草稿初值，关闭后重新打开不保留上一次未保存的修改。
        form.appId = appId
        form.selector = selector
        shown = true
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(RuleRes.string.rule_snapshot_config_title),
            onDismissRequest = onDismissRequest,
            options = AppSheetOptions(
                // 内容自带左右边距，弹层不再叠加外框留白
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
                startAction = {
                    AppIconButton(
                        onClick = {
                            AppBottomSheetState.hide()
                            onDismissRequest()
                        },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(CoreRes.string.rule_editor_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        // 校验结果由页面状态决定：缺字段时保持弹层打开并给出提示。
                        onClick = onConfirm,
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(RuleRes.string.rule_editor_confirm),
                        )
                    }
                },
            ),
            content = {
                SnapshotConfigSheetContent(
                    form = form,
                    onAppIdChange = onAppIdChange,
                    onSelectorChange = onSelectorChange,
                )
            },
        )
    }
}

/**
 * 截屏快照触发配置弹层内容。
 *
 * @param form 表单草稿
 * @param onAppIdChange 目标应用输入回调
 * @param onSelectorChange 特征事件选择器输入回调
 * @author Joker.X
 */
@Composable
private fun SnapshotConfigSheetContent(
    form: SnapshotConfigSheetForm,
    onAppIdChange: (String) -> Unit,
    onSelectorChange: (String) -> Unit,
) {
    RuleEditorSheetContent {
        item {
            AppInputView(
                value = form.appId,
                onValueChange = { value ->
                    form.appId = value
                    onAppIdChange(value)
                },
                title = stringResource(RuleRes.string.rule_snapshot_config_app_hint),
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = form.selector,
                onValueChange = { value ->
                    form.selector = value
                    onSelectorChange(value)
                },
                title = stringResource(RuleRes.string.rule_snapshot_config_selector_hint),
                showClearButton = true,
            )
        }
    }
}

/**
 * 快照设置页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSnapshotSettingsPreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSnapshotSettingsUiStatePreviewParameterProvider::class) uiState: RuleSnapshotSettingsUiState,
) {
    AppTheme {
        RuleSnapshotSettingsScreen(uiState = uiState)
    }
}

/**
 * 快照设置页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSnapshotSettingsPreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleSnapshotSettingsUiStatePreviewParameterProvider::class) uiState: RuleSnapshotSettingsUiState,
) {
    AppTheme(darkTheme = true) {
        RuleSnapshotSettingsScreen(uiState = uiState)
    }
}
