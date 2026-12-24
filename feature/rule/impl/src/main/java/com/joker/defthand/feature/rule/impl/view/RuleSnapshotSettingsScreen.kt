package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormCardSection
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.feature.rule.api.selector.SelectorDiagnostics
import com.joker.defthand.feature.rule.impl.preview.RuleSnapshotSettingsUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.state.RuleSnapshotSettingsUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSnapshotSettingsViewModel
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
 * @param onConfirmConfig 保存配置回调，参数为目标应用包名与特征事件选择器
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
    onConfirmConfig: (appId: String, selector: String) -> Unit = { _, _ -> },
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
        // 每个设置分组作为一个页面条目，分组标题与卡片在同一动画容器内紧邻。
        animatedPageItem(key = "snapshot-methods") {
            AppFormCardSection(
                title = stringResource(RuleRes.string.rule_snapshot_capture_methods),
            ) {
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
        animatedPageItem(key = "snapshot-processing") {
            AppFormCardSection(
                title = stringResource(RuleRes.string.rule_snapshot_screenshot_processing),
            ) {
                item(key = "snapshot-hide-status-bar") {
                    AppSwitchPreference(
                        title = stringResource(RuleRes.string.rule_snapshot_hide_status_bar),
                        startAction = { AppPreferenceIcon(RuleRes.drawable.ic_tabler_layout_navbar) },
                        checked = uiState.hideStatusBar,
                        onCheckedChange = { onToggleHideStatusBar() },
                    )
                }
            }
        }
        animatedPageItem(key = "snapshot-export") {
            AppFormCardSection(
                title = stringResource(RuleRes.string.rule_snapshot_export),
            ) {
                item(key = "snapshot-auto-export") {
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
}

/**
 * 截屏快照触发配置弹层的不可变草稿。
 *
 * @param appId 目标应用包名
 * @param selector 特征事件选择器
 * @author Joker.X
 */
internal data class SnapshotConfigDraft(
    val appId: String,
    val selector: String,
)

/**
 * 截屏快照触发配置弹层字段错误。
 *
 * @author Joker.X
 */
internal enum class SnapshotConfigError {
    /** 缺少目标应用包名。 */
    APP_REQUIRED,

    /** 缺少特征事件选择器。 */
    SELECTOR_REQUIRED,

    /** 特征事件选择器无法解析。 */
    SELECTOR_INVALID,
}

/**
 * 截屏快照触发配置弹层。
 *
 * 每次打开以页面当前配置为草稿初值，确认通过子表单校验后才回填页面并保存。
 *
 * @param visible 弹层是否展示
 * @param appId 打开时的目标应用包名
 * @param selector 打开时的特征事件选择器
 * @param onConfirm 保存回调，参数为目标应用包名与特征事件选择器
 * @param onDismissRequest 关闭回调
 * @author Joker.X
 */
@Composable
private fun SnapshotConfigSheet(
    visible: Boolean,
    appId: String,
    selector: String,
    onConfirm: (appId: String, selector: String) -> Unit,
    onDismissRequest: () -> Unit,
) {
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
        shown = true
        showAppFormBottomSheet(
            title = AppBottomSheetState.resolveString(RuleRes.string.rule_snapshot_config_title),
            initial = SnapshotConfigDraft(appId = appId, selector = selector),
            validator = { draft -> validateSnapshotConfig(draft) },
            errorIndex = { error ->
                when (error) {
                    SnapshotConfigError.APP_REQUIRED -> 0
                    SnapshotConfigError.SELECTOR_REQUIRED,
                    SnapshotConfigError.SELECTOR_INVALID,
                    -> 1
                }
            },
            onDismissRequest = onDismissRequest,
            onConfirm = { draft -> onConfirm(draft.appId.trim(), draft.selector.trim()) },
        ) { draft, errors, edit ->
            snapshotConfigInputs(draft = draft, errors = errors, edit = edit)
        }
    }
}

/**
 * 校验截屏快照触发配置草稿。
 *
 * @param draft 表单草稿
 * @return 字段错误集合，顺序即首错顺序
 * @author Joker.X
 */
internal fun validateSnapshotConfig(draft: SnapshotConfigDraft): Map<SnapshotConfigError, Unit> =
    buildMap {
        val appId = draft.appId.trim()
        val selector = draft.selector.trim()
        if (appId.isEmpty()) put(SnapshotConfigError.APP_REQUIRED, Unit)
        if (selector.isEmpty()) {
            put(SnapshotConfigError.SELECTOR_REQUIRED, Unit)
        } else if (SelectorDiagnostics.diagnose(selector) != null) {
            put(SnapshotConfigError.SELECTOR_INVALID, Unit)
        }
    }

/**
 * 截屏快照触发配置弹层输入项，错误直接显示在对应输入框下方。
 *
 * @param draft 表单草稿
 * @param errors 字段错误
 * @param edit 修改草稿
 * @author Joker.X
 */
private fun LazyListScope.snapshotConfigInputs(
    draft: SnapshotConfigDraft,
    errors: Map<SnapshotConfigError, Unit>,
    edit: (SnapshotConfigDraft) -> Unit,
) {
    item(key = "snapshot-app") {
        AppInputView(
            value = draft.appId,
            onValueChange = { value -> edit(draft.copy(appId = value)) },
            title = stringResource(RuleRes.string.rule_snapshot_config_app_hint),
            showClearButton = true,
            errorMessage = if (errors.containsKey(SnapshotConfigError.APP_REQUIRED)) {
                stringResource(RuleRes.string.rule_snapshot_config_app_required)
            } else {
                ""
            },
        )
    }
    item(key = "snapshot-selector") {
        AppInputView(
            value = draft.selector,
            onValueChange = { value -> edit(draft.copy(selector = value)) },
            title = stringResource(RuleRes.string.rule_snapshot_config_selector_hint),
            showClearButton = true,
            errorMessage = when {
                errors.containsKey(SnapshotConfigError.SELECTOR_REQUIRED) ->
                    stringResource(RuleRes.string.rule_snapshot_config_selector_required)
                errors.containsKey(SnapshotConfigError.SELECTOR_INVALID) ->
                    stringResource(RuleRes.string.rule_snapshot_config_selector_invalid)
                else -> ""
            },
        )
    }
}

/**
 * 截屏快照触发配置弹层浅色 + 深色预览，覆盖必填与选择器格式错误展示。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SnapshotConfigSheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            snapshotConfigInputs(
                draft = SnapshotConfigDraft(appId = "", selector = "["),
                errors = mapOf(
                    SnapshotConfigError.APP_REQUIRED to Unit,
                    SnapshotConfigError.SELECTOR_INVALID to Unit,
                ),
                edit = {},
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
