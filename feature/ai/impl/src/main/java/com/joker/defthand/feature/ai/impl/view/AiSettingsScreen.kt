package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.contract.AiSettingsContract
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.component.AiModelPickerPopup
import com.joker.defthand.feature.ai.impl.contract.AiSettingsContractAdapter
import com.joker.defthand.feature.ai.impl.preview.AiSettingsPreviewContract
import com.joker.defthand.feature.ai.impl.viewmodel.AiSettingsViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelTuneSheetViewModel

/**
 * AI 设置页路由入口。
 *
 * 构造页面契约、收集当前模型，并把端侧性能调节入口接到弹层 ViewModel。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSettingsRoute(
    viewModel: AiSettingsViewModel = hiltViewModel(),
) {
    // 页面契约：把 ViewModel 收窄为页面实际读取的状态与动作。
    val contract = remember(viewModel) { AiSettingsContractAdapter(viewModel) }
    // 当前选中的模型：端侧时提供性能调节入口。
    val currentModel by contract.currentModel.collectAsStateWithLifecycle()
    // 性能调节弹层与模型页共用同一个 ViewModel 与全局底部弹层宿主。
    val tuneSheetViewModel: LocalModelTuneSheetViewModel = hiltViewModel()
    AiSettingsScreen(
        contract = contract,
        onTuneCurrentModel = { currentModel.localModel?.let(tuneSheetViewModel::onOpenSheet) },
    )
}

/**
 * AI 设置页骨架。
 *
 * 设置项按使用场景分为模型管理、对话行为、语音、工具与权限、自动化配置、显示与提示六组，
 * 每组一个带图标的标题与一张卡片；模型切换与端侧性能调节直接从顶部模型管理进入。
 *
 * @param contract 页面契约
 * @param onTuneCurrentModel 打开当前端侧模型的性能调节
 * @author Joker.X
 */
@Composable
internal fun AiSettingsScreen(
    contract: AiSettingsContract,
    onTuneCurrentModel: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(CoreRes.string.ai_settings),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        AiSettingsContent(
            contract = contract,
            contentPadding = paddingValues,
            onTuneCurrentModel = onTuneCurrentModel,
        )
    }
}

/**
 * AI 设置页内容。
 *
 * 分组顺序按设置的使用频率排列：对话行为与语音承担日常调整，工具与权限决定可用能力，
 * 显示与提示和任务执行只在特定运行方式下需要改动。
 *
 * @param contract 页面契约
 * @param contentPadding 页面安全区边距
 * @param onTuneCurrentModel 打开当前端侧模型的性能调节
 * @author Joker.X
 */
@Composable
private fun AiSettingsContent(
    contract: AiSettingsContract,
    contentPadding: PaddingValues,
    onTuneCurrentModel: () -> Unit,
) {
    // 当前选中的模型：端侧模型额外展示性能调节入口。
    val currentModel by contract.currentModel.collectAsStateWithLifecycle()
    // AI 设置状态：识别模式、完成校验与小窗开关。
    val settings by contract.settings.collectAsStateWithLifecycle()
    // 当前模型是否支持图片识别。
    val visionSupported by contract.visionSupported.collectAsStateWithLifecycle()
    // 新建供应商配置的深度思考默认值。
    val thinkingDefault by contract.thinkingDefault.collectAsStateWithLifecycle()
    // 新建供应商配置的自动压缩默认值。
    val autoCompactionDefault by contract.autoCompactionDefault.collectAsStateWithLifecycle()
    // 推荐回复开关：关闭后不再生成推荐也不展示入口。
    val replySuggestionEnabled by contract.replySuggestionEnabled.collectAsStateWithLifecycle()
    // 每次工具执行后是否保存操作截图。
    val recordScreenshots by contract.recordScreenshots.collectAsStateWithLifecycle()
    // 悬浮球开关：控制任意界面是否显示悬浮球。
    val floatingBallEnabled by contract.floatingBallEnabled.collectAsStateWithLifecycle()
    // 精简工具模式与本地模型强制状态。
    val compactMode by contract.compactMode.collectAsStateWithLifecycle()
    val compactModeForced by contract.compactModeForced.collectAsStateWithLifecycle()
    // 已安装的端侧模型，供切换弹层使用。
    val localModels by contract.localModels.collectAsStateWithLifecycle()
    // 已启用的云端供应商配置，供切换弹层使用。
    val providerConfigs by contract.providerConfigs.collectAsStateWithLifecycle()
    // 当前选中的供应商配置标识。
    val selectedProviderConfigId by contract.selectedProviderConfigId.collectAsStateWithLifecycle()

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        animatedPageItem(key = "settings-card-model") {
            // 模型切换弹层与对话页共用同一组模型数据；展开状态归属本条目。
            var modelPickerExpanded by remember { mutableStateOf(false) }
            val unconfigured = stringResource(AiRes.string.ai_model_unconfigured)
            AiSettingsModelCard(
                current = currentModel,
                onManage = { AiNavigator.toModels() },
                onTune = onTuneCurrentModel,
                onSwitch = { modelPickerExpanded = true },
                picker = {
                    AiModelPickerPopup(
                        expanded = modelPickerExpanded,
                        onExpandedChange = { expanded -> modelPickerExpanded = expanded },
                        settings = settings,
                        localModels = localModels,
                        providerConfigs = providerConfigs,
                        selectedConfigId = selectedProviderConfigId,
                        unconfiguredText = unconfigured,
                        alignment = AppPopupAlignment.TOP_END,
                        // 当前行本身就是模型管理入口，弹层不再重复展示「管理模型」。
                        showManageEntry = false,
                        onSelectLocalModel = contract::onSelectLocalModel,
                        onSelectProviderConfig = contract::onSelectProviderConfig,
                    )
                },
            )
        }
        animatedPageItem(key = "settings-card-conversation") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_conversation))
                AiSettingsConversationCard(
                    replySuggestionEnabled = replySuggestionEnabled,
                    thinkingDefault = thinkingDefault,
                    autoCompactionDefault = autoCompactionDefault,
                    onReplySuggestionEnabledChange = contract::onReplySuggestionEnabledChange,
                    onThinkingDefaultChange = contract::onThinkingDefaultChange,
                    onAutoCompactionDefaultChange = contract::onAutoCompactionDefaultChange,
                )
            }
        }
        animatedPageItem(key = "settings-card-voice") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_voice))
                AiSettingsVoiceCard()
            }
        }
        animatedPageItem(key = "settings-card-tools") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_tools))
                AiSettingsToolsCard(
                    compactMode = compactMode,
                    compactModeForced = compactModeForced,
                    onCompactModeChange = contract::onCompactModeChange,
                )
            }
        }
        animatedPageItem(key = "settings-card-extensions") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_extensions))
                AiSettingsExtensionsCard()
            }
        }
        animatedPageItem(key = "settings-card-execution") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_execution))
                AiSettingsAutomationCard(
                    settings = settings,
                    visionSupported = visionSupported,
                    recordScreenshots = recordScreenshots,
                    pipEnabled = settings.pipEnabled,
                    pipOperable = settings.pipOperable,
                    onPipEnabledChange = contract::onPipEnabledChange,
                    onPipOperableChange = contract::onPipOperableChange,
                    onRecognitionModeChange = contract::onRecognitionModeChange,
                    onTaskVerifyEnabledChange = contract::onTaskVerifyEnabledChange,
                    onRecordScreenshotsChange = contract::onRecordScreenshotsChange,
                )
            }
        }
        animatedPageItem(key = "settings-card-display") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiRes.string.ai_settings_group_display))
                AiSettingsDisplayCard(
                    floatingBallEnabled = floatingBallEnabled,
                    onFloatingBallEnabledChange = contract::onFloatingBallEnabledChange,
                    onIslandSettingsClick = contract::onIslandSettingsClick,
                )
            }
        }
    }
}

/**
 * AI 设置页浅色预览。
 *
 * 覆盖五组设置与云端模型支持图片识别的状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSettingsScreenPreview() {
    AppTheme {
        AiSettingsScreen(
            contract = AiSettingsPreviewContract(
                settings = AiSettingsUiState(pipEnabled = true),
                visionSupported = true,
                thinkingDefault = true,
                autoCompactionDefault = false,
            ),
        )
    }
}

/**
 * AI 设置页深色预览。
 *
 * 覆盖端侧模型（不展示页面识别方式）与小窗已开启的状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSettingsScreen(
            contract = AiSettingsPreviewContract(
                settings = AiSettingsUiState(
                    useLocalModel = true,
                    pipEnabled = true,
                    pipOperable = true,
                ),
                visionSupported = false,
                thinkingDefault = false,
                autoCompactionDefault = true,
            ),
        )
    }
}
