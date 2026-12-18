package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTablet
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentModelOption
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.SubagentSettingsViewModel
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 子智能体设置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 */
@Composable
internal fun SubagentSettingsRoute(
    viewModel: SubagentSettingsViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 当前持久化的子智能体设置。
    val settings by viewModel.settings.collectAsState()
    // 可选独立模型。
    val modelOptions by viewModel.modelOptions.collectAsState()
    // 主对话当前模型展示名。
    val primaryModelName by viewModel.primaryModelName.collectAsState()
    // 当前生效模型的思考强度选项。
    val reasoningOptions by viewModel.reasoningOptions.collectAsState()

    SubagentSettingsScreen(
        uiState = uiState,
        settings = settings,
        modelOptions = modelOptions,
        primaryModelName = primaryModelName,
        reasoningOptions = reasoningOptions,
        onRetry = viewModel::onRetry,
        onEnabledChange = viewModel::onEnabledChange,
        onModelSelected = viewModel::onModelSelected,
        onReasoningSelected = viewModel::onReasoningSelected,
        onMaxConcurrentSelected = viewModel::onMaxConcurrentSelected,
        onMaxStepsSelected = viewModel::onMaxStepsSelected,
    )
}

/**
 * 子智能体设置页骨架。
 *
 * 页面只有「通用与模型」「并发与步数上限」两组；关闭启用开关后除开关本身外的选择项全部禁用。
 * 未选择独立模型时展示跟随主模型及其名称；已选模型不存在于当前可选列表时回落为跟随主模型。
 *
 * @param uiState 页面阶段
 * @param settings 子智能体设置
 * @param modelOptions 可选独立模型
 * @param primaryModelName 主对话当前模型展示名，可为 null
 * @param reasoningOptions 思考强度选项，首项 null 表示跟随模型默认
 * @param onRetry 读取失败重试回调
 * @param onEnabledChange 启用开关回调
 * @param onModelSelected 模型选择回调，空字符串表示跟随主模型
 * @param onReasoningSelected 思考强度选择回调
 * @param onMaxConcurrentSelected 最大并行数量选择回调
 * @param onMaxStepsSelected 单次步数上限选择回调
 */
@Composable
internal fun SubagentSettingsScreen(
    uiState: SubagentSettingsUiState = SubagentSettingsUiState.Loading,
    settings: SubagentSettings = SubagentSettings(),
    modelOptions: List<SubagentModelOption> = emptyList(),
    primaryModelName: String? = null,
    reasoningOptions: List<ReasoningEffort?> = listOf(null),
    onRetry: () -> Unit = {},
    onEnabledChange: (Boolean) -> Unit = {},
    onModelSelected: (String) -> Unit = {},
    onReasoningSelected: (ReasoningEffort?) -> Unit = {},
    onMaxConcurrentSelected: (Int) -> Unit = {},
    onMaxStepsSelected: (Int) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_subagent_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            SubagentSettingsUiState.Loading -> PageLoading()
            SubagentSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            SubagentSettingsUiState.Success -> SubagentSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                modelOptions = modelOptions,
                primaryModelName = primaryModelName,
                reasoningOptions = reasoningOptions,
                onEnabledChange = onEnabledChange,
                onModelSelected = onModelSelected,
                onReasoningSelected = onReasoningSelected,
                onMaxConcurrentSelected = onMaxConcurrentSelected,
                onMaxStepsSelected = onMaxStepsSelected,
            )
        }
    }
}

/**
 * 子智能体设置页内容。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 子智能体设置
 * @param modelOptions 可选独立模型
 * @param primaryModelName 主对话当前模型展示名
 * @param reasoningOptions 思考强度选项
 * @param onEnabledChange 启用开关回调
 * @param onModelSelected 模型选择回调
 * @param onReasoningSelected 思考强度选择回调
 * @param onMaxConcurrentSelected 最大并行数量选择回调
 * @param onMaxStepsSelected 单次步数上限选择回调
 */
@Composable
private fun SubagentSettingsContent(
    contentPadding: PaddingValues,
    settings: SubagentSettings,
    modelOptions: List<SubagentModelOption>,
    primaryModelName: String?,
    reasoningOptions: List<ReasoningEffort?>,
    onEnabledChange: (Boolean) -> Unit,
    onModelSelected: (String) -> Unit,
    onReasoningSelected: (ReasoningEffort?) -> Unit,
    onMaxConcurrentSelected: (Int) -> Unit,
    onMaxStepsSelected: (Int) -> Unit,
) {
    val followLabel = if (primaryModelName.isNullOrBlank()) {
        stringResource(AiImplRes.string.ai_subagent_settings_follow_primary)
    } else {
        stringResource(AiImplRes.string.ai_subagent_settings_follow_primary_named, primaryModelName)
    }
    val modelLabels = listOf(followLabel) + modelOptions.map { option ->
        stringResource(AiImplRes.string.ai_subagent_settings_model_option, option.providerName, option.modelName)
    }
    val selectedModelIndex = settings.modelId
        ?.let { id -> modelOptions.indexOfFirst { option -> option.id == id } }
        ?.takeIf { index -> index >= 0 }
        ?.plus(1)
        ?: 0
    val selectedModelSummary = modelOptions.getOrNull(selectedModelIndex - 1)
        ?.let { option ->
            stringResource(AiImplRes.string.ai_subagent_settings_model_option, option.providerName, option.modelName)
        }
        ?: if (primaryModelName.isNullOrBlank()) {
            stringResource(AiImplRes.string.ai_subagent_settings_follow_primary_hint)
        } else {
            stringResource(AiImplRes.string.ai_subagent_settings_model_current, primaryModelName)
        }
    val effortLabels = reasoningOptions.map { effort ->
        when (effort) {
            null -> stringResource(AiImplRes.string.ai_subagent_settings_reasoning_follow_default)
            ReasoningEffort.DEFAULT -> stringResource(AiImplRes.string.ai_subagent_settings_reasoning_auto)
            else -> effort.displayName
        }
    }
    val selectedEffortIndex = reasoningOptions.indexOf(settings.resolvedReasoningEffort)
        .takeIf { index -> index >= 0 } ?: 0
    val concurrentOptions = (SubagentSettings.CONCURRENT_CHOICES + settings.effectiveMaxConcurrent)
        .distinct()
        .sorted()
    val concurrentLabels = concurrentOptions.map { count ->
        stringResource(AiImplRes.string.ai_subagent_settings_max_concurrent_item, count)
    }
    val selectedConcurrentIndex = concurrentOptions.indexOf(settings.effectiveMaxConcurrent).coerceAtLeast(0)
    val maxStepsOptions = (SubagentSettings.MAX_STEPS_CHOICES + settings.effectiveMaxSteps)
        .distinct()
        .sorted()
    val maxStepsLabels = maxStepsOptions.map { steps ->
        stringResource(AiImplRes.string.ai_subagent_settings_max_steps_item, steps)
    }
    val selectedMaxStepsIndex = maxStepsOptions.indexOf(settings.effectiveMaxSteps).coerceAtLeast(0)

    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "subagent-general-heading") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_subagent_settings_group_general,
                topSpacing = 0.dp,
            )
        }
        item(key = "subagent-general-card") {
            AppCard {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_subagent_settings_enable),
                            startAction = {
                                AppPreferenceIcon(AiImplRes.drawable.ic_tabler_ai_agent)
                            },
                            checked = settings.enabled,
                            onCheckedChange = onEnabledChange,
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_subagent_settings_model),
                            summary = selectedModelSummary,
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_cpu_2) },
                            items = modelLabels,
                            selectedIndex = selectedModelIndex.coerceIn(
                                0,
                                (modelLabels.size - 1).coerceAtLeast(0),
                            ),
                            // 当前选择的完整模型名已由摘要表达，行尾不再重复显示长选项文本。
                            showValue = false,
                            enabled = settings.enabled,
                            onSelectedIndexChange = { index ->
                                onModelSelected(modelOptions.getOrNull(index - 1)?.id.orEmpty())
                            },
                        )
                    }
                    if (reasoningOptions.size > 1) {
                        item {
                            AppDropdownPreference(
                                title = stringResource(AiImplRes.string.ai_subagent_settings_reasoning),
                                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_bulb) },
                                items = effortLabels,
                                selectedIndex = selectedEffortIndex.coerceIn(
                                    0,
                                    (effortLabels.size - 1).coerceAtLeast(0),
                                ),
                                enabled = settings.enabled,
                                onSelectedIndexChange = { index ->
                                    onReasoningSelected(reasoningOptions.getOrNull(index))
                                },
                            )
                        }
                    }
                }
            }
        }
        item(key = "subagent-limits-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_subagent_settings_group_limits)
        }
        item(key = "subagent-limits-card") {
            AppCard {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_subagent_settings_max_concurrent),
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_users) },
                            items = concurrentLabels,
                            selectedIndex = selectedConcurrentIndex,
                            enabled = settings.enabled,
                            onSelectedIndexChange = { index ->
                                onMaxConcurrentSelected(
                                    concurrentOptions.getOrNull(index) ?: SubagentSettings.DEFAULT_MAX_CONCURRENT,
                                )
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_subagent_settings_max_steps),
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_hourglass) },
                            items = maxStepsLabels,
                            selectedIndex = selectedMaxStepsIndex,
                            enabled = settings.enabled,
                            onSelectedIndexChange = { index ->
                                onMaxStepsSelected(
                                    maxStepsOptions.getOrNull(index) ?: SubagentSettings.DEFAULT_MAX_STEPS,
                                )
                            },
                        )
                    }
                }
            }
        }
        item(key = "subagent-footer-hint") {
            AppText(
                text = stringResource(AiImplRes.string.ai_subagent_settings_footer_hint),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpaceHorizontalXLarge, vertical = SpaceVerticalMedium),
            )
        }
    }
}

/**
 * 子智能体设置页浅色手机与平板预览。
 */
@ScreenPreviewPhoneAndTablet
@Composable
private fun SubagentSettingsScreenPreview() {
    AppTheme {
        SubagentSettingsScreen(
            uiState = SubagentSettingsUiState.Success,
            settings = SubagentSettings(enabled = true),
            modelOptions = previewSubagentModelOptions(),
            primaryModelName = "deepseek-chat",
            reasoningOptions = previewSubagentReasoningOptions(),
        )
    }
}

/**
 * 子智能体设置页深色预览，选中独立模型与高强度思考。
 */
@ScreenPreviewDark
@Composable
private fun SubagentSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        SubagentSettingsScreen(
            uiState = SubagentSettingsUiState.Success,
            settings = SubagentSettings(
                enabled = true,
                modelId = "preview-fast",
                reasoningEffort = ReasoningEffort.HIGH.wireValue,
                maxConcurrent = 6,
                maxSteps = 48,
            ),
            modelOptions = previewSubagentModelOptions(),
            primaryModelName = "deepseek-chat",
            reasoningOptions = previewSubagentReasoningOptions(),
        )
    }
}

/**
 * 子智能体设置页关闭状态预览，所有依赖选择项置灰。
 */
@ScreenPreview
@Composable
private fun SubagentSettingsScreenDisabledPreview() {
    AppTheme {
        SubagentSettingsScreen(
            uiState = SubagentSettingsUiState.Success,
            settings = SubagentSettings(enabled = false, modelId = "preview-fast"),
            modelOptions = previewSubagentModelOptions(),
            primaryModelName = null,
            reasoningOptions = previewSubagentReasoningOptions(),
        )
    }
}

/**
 * 子智能体设置页读取失败预览。
 */
@ScreenPreview
@Composable
private fun SubagentSettingsScreenErrorPreview() {
    AppTheme {
        SubagentSettingsScreen(uiState = SubagentSettingsUiState.Error)
    }
}

/**
 * 子智能体设置页读取中预览。
 */
@ScreenPreview
@Composable
private fun SubagentSettingsScreenLoadingPreview() {
    AppTheme {
        SubagentSettingsScreen(uiState = SubagentSettingsUiState.Loading)
    }
}

/**
 * 构造预览用可选模型。
 *
 * @return 云端与端侧各一个模型
 */
private fun previewSubagentModelOptions(): List<SubagentModelOption> = listOf(
    SubagentModelOption(
        id = "preview-fast",
        providerName = "DeepSeek",
        modelName = "deepseek-chat",
        reasoningEfforts = previewSubagentReasoningOptions().filterNotNull(),
    ),
    SubagentModelOption(
        id = "local:preview-local",
        providerName = "本地模型",
        modelName = "Qwen3 4B",
        reasoningEfforts = emptyList(),
    ),
)

/**
 * 构造预览用思考强度选项。
 *
 * @return 默认项与可选强度
 */
private fun previewSubagentReasoningOptions(): List<ReasoningEffort?> = listOf(
    null,
    ReasoningEffort.OFF,
    ReasoningEffort.DEFAULT,
    ReasoningEffort.LOW,
    ReasoningEffort.MEDIUM,
    ReasoningEffort.HIGH,
)
