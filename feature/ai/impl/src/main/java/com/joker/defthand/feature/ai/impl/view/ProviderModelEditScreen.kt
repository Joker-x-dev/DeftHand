package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.ProviderModelEditUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderModelDraft
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderModelEditViewModel

/**
 * 模型编辑页路由入口。
 *
 * @param navKey 路由参数
 * @param viewModel 模型编辑页 ViewModel
 */
@Composable
internal fun ProviderModelEditRoute(
    navKey: AiRoutes.ProviderModelEdit,
    viewModel: ProviderModelEditViewModel = hiltViewModel<ProviderModelEditViewModel, ProviderModelEditViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 页面阶段。
    val uiState by viewModel.uiState.collectAsState()
    // 模型草稿。
    val draft by viewModel.draft.collectAsState()
    // 字段错误。
    val errors by viewModel.errors.collectAsState()
    // 是否允许协议与地址覆写。
    val supportsProtocolOverride by viewModel.supportsProtocolOverride.collectAsState()
    // 保存进行中标记。
    val isSaving by viewModel.isSaving.collectAsState()

    ProviderModelEditScreen(
        uiState = uiState,
        draft = draft,
        errors = errors,
        isNew = viewModel.isNewModel,
        supportsProtocolOverride = supportsProtocolOverride,
        isSaving = isSaving,
        onModelIdChange = viewModel::onModelIdChange,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onContextWindowOverrideChange = viewModel::onContextWindowOverrideChange,
        onMaxOutputTokensOverrideChange = viewModel::onMaxOutputTokensOverrideChange,
        onReasoningOverrideChange = viewModel::onReasoningOverrideChange,
        onSupportsReasoningChange = viewModel::onSupportsReasoningChange,
        onToggleReasoningEffort = viewModel::onToggleReasoningEffort,
        onReasoningDefaultChange = viewModel::onReasoningDefaultChange,
        onReasoningMandatoryChange = viewModel::onReasoningMandatoryChange,
        onReasoningCanDisableChange = viewModel::onReasoningCanDisableChange,
        onReasoningBudgetChange = viewModel::onReasoningBudgetChange,
        onMaxBudgetTokensChange = viewModel::onMaxBudgetTokensChange,
        onSupportsToolsChange = viewModel::onSupportsToolsChange,
        onSupportsVisionChange = viewModel::onSupportsVisionChange,
        onSupportsTemperatureChange = viewModel::onSupportsTemperatureChange,
        onSupportsStructuredOutputChange = viewModel::onSupportsStructuredOutputChange,
        onProtocolOverrideChange = viewModel::onProtocolOverrideChange,
        onBaseUrlOverrideChange = viewModel::onBaseUrlOverrideChange,
        onSave = viewModel::onSave,
    )
}

/**
 * 模型编辑页骨架。
 *
 * @param uiState 页面阶段
 * @param draft 模型草稿
 * @param errors 字段错误
 * @param isNew 是否新增
 * @param supportsProtocolOverride 是否允许协议与地址覆写
 * @param isSaving 保存进行中
 * @param onModelIdChange 模型标识变化
 * @param onDisplayNameChange 显示名变化
 * @param onContextWindowOverrideChange 上下文窗口覆写变化
 * @param onMaxOutputTokensOverrideChange 最大输出覆写变化
 * @param onReasoningOverrideChange 思考开关覆写变化
 * @param onSupportsReasoningChange 思考能力变化
 * @param onToggleReasoningEffort 切换支持的思考强度
 * @param onReasoningDefaultChange 默认强度变化
 * @param onReasoningMandatoryChange 强制思考变化
 * @param onReasoningCanDisableChange 可关闭思考变化
 * @param onReasoningBudgetChange 预算能力变化
 * @param onMaxBudgetTokensChange 预算上限变化
 * @param onSupportsToolsChange 工具调用能力变化
 * @param onSupportsVisionChange 图片输入能力变化
 * @param onSupportsTemperatureChange temperature 支持能力变化
 * @param onSupportsStructuredOutputChange 结构化输出能力变化
 * @param onProtocolOverrideChange 协议覆写变化
 * @param onBaseUrlOverrideChange 地址覆写变化
 * @param onSave 保存
 */
@Composable
internal fun ProviderModelEditScreen(
    uiState: ProviderModelEditUiState = ProviderModelEditUiState.Loading,
    draft: ProviderModelDraft = ProviderModelDraft.empty(),
    errors: Map<String, String> = emptyMap(),
    isNew: Boolean = true,
    supportsProtocolOverride: Boolean = false,
    isSaving: Boolean = false,
    onModelIdChange: (String) -> Unit = {},
    onDisplayNameChange: (String) -> Unit = {},
    onContextWindowOverrideChange: (String) -> Unit = {},
    onMaxOutputTokensOverrideChange: (String) -> Unit = {},
    onReasoningOverrideChange: (Boolean?) -> Unit = {},
    onSupportsReasoningChange: (Boolean) -> Unit = {},
    onToggleReasoningEffort: (ReasoningEffort) -> Unit = {},
    onReasoningDefaultChange: (ReasoningEffort) -> Unit = {},
    onReasoningMandatoryChange: (Boolean) -> Unit = {},
    onReasoningCanDisableChange: (Boolean) -> Unit = {},
    onReasoningBudgetChange: (Boolean) -> Unit = {},
    onMaxBudgetTokensChange: (String) -> Unit = {},
    onSupportsToolsChange: (Boolean) -> Unit = {},
    onSupportsVisionChange: (Boolean) -> Unit = {},
    onSupportsTemperatureChange: (Boolean?) -> Unit = {},
    onSupportsStructuredOutputChange: (Boolean?) -> Unit = {},
    onProtocolOverrideChange: (String) -> Unit = {},
    onBaseUrlOverrideChange: (String) -> Unit = {},
    onSave: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(
            if (isNew) AiImplRes.string.ai_provider_model_edit_title_new else AiImplRes.string.ai_provider_model_edit_title_edit,
        ),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ProviderModelEditUiState.Loading -> PageLoading()
            ProviderModelEditUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_provider_load_failed,
                subtitle = null,
                onRetryClick = { navigateBack() },
            )
            ProviderModelEditUiState.Success -> ProviderModelEditContent(
                contentPadding = paddingValues,
                draft = draft,
                errors = errors,
                isNew = isNew,
                supportsProtocolOverride = supportsProtocolOverride,
                isSaving = isSaving,
                onModelIdChange = onModelIdChange,
                onDisplayNameChange = onDisplayNameChange,
                onContextWindowOverrideChange = onContextWindowOverrideChange,
                onMaxOutputTokensOverrideChange = onMaxOutputTokensOverrideChange,
                onReasoningOverrideChange = onReasoningOverrideChange,
                onSupportsReasoningChange = onSupportsReasoningChange,
                onToggleReasoningEffort = onToggleReasoningEffort,
                onReasoningDefaultChange = onReasoningDefaultChange,
                onReasoningMandatoryChange = onReasoningMandatoryChange,
                onReasoningCanDisableChange = onReasoningCanDisableChange,
                onReasoningBudgetChange = onReasoningBudgetChange,
                onMaxBudgetTokensChange = onMaxBudgetTokensChange,
                onSupportsToolsChange = onSupportsToolsChange,
                onSupportsVisionChange = onSupportsVisionChange,
                onSupportsTemperatureChange = onSupportsTemperatureChange,
                onSupportsStructuredOutputChange = onSupportsStructuredOutputChange,
                onProtocolOverrideChange = onProtocolOverrideChange,
                onBaseUrlOverrideChange = onBaseUrlOverrideChange,
                onSave = onSave,
            )
        }
    }
}

/**
 * 模型编辑内容。
 *
 * 参数与回调同 [ProviderModelEditScreen]。
 */
@Composable
private fun ProviderModelEditContent(
    contentPadding: PaddingValues,
    draft: ProviderModelDraft,
    errors: Map<String, String>,
    isNew: Boolean,
    supportsProtocolOverride: Boolean,
    isSaving: Boolean,
    onModelIdChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onContextWindowOverrideChange: (String) -> Unit,
    onMaxOutputTokensOverrideChange: (String) -> Unit,
    onReasoningOverrideChange: (Boolean?) -> Unit,
    onSupportsReasoningChange: (Boolean) -> Unit,
    onToggleReasoningEffort: (ReasoningEffort) -> Unit,
    onReasoningDefaultChange: (ReasoningEffort) -> Unit,
    onReasoningMandatoryChange: (Boolean) -> Unit,
    onReasoningCanDisableChange: (Boolean) -> Unit,
    onReasoningBudgetChange: (Boolean) -> Unit,
    onMaxBudgetTokensChange: (String) -> Unit,
    onSupportsToolsChange: (Boolean) -> Unit,
    onSupportsVisionChange: (Boolean) -> Unit,
    onSupportsTemperatureChange: (Boolean?) -> Unit,
    onSupportsStructuredOutputChange: (Boolean?) -> Unit,
    onProtocolOverrideChange: (String) -> Unit,
    onBaseUrlOverrideChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    // 模型协议覆写选项：可覆写协议列出继承节点与全部协议。
    val protocolOptions = listOf("") + ApiProtocol.MODEL_OVERRIDABLE.map { it.wireId }
    val protocolLabels = protocolOptions.map { wire ->
        if (wire.isEmpty()) stringResource(AiImplRes.string.ai_provider_models_protocol_inherit) else apiProtocolLabel(ApiProtocol.fromWire(wire)!!)
    }
    // 思考覆写三态：继承、强制开启、强制关闭。
    val overrideStates = listOf<Boolean?>(null, true, false)
    val overrideLabels = listOf(
        stringResource(AiImplRes.string.ai_provider_models_reasoning_inherit),
        stringResource(AiImplRes.string.ai_provider_models_reasoning_on),
        stringResource(AiImplRes.string.ai_provider_models_reasoning_off),
    )
    // 支持的思考强度候选项，不含 OFF 与 DEFAULT。
    val effortOptions = listOf(ReasoningEffort.MINIMAL, ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH, ReasoningEffort.MAX)
    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        horizontalPadding = SpaceHorizontalMedium,
        bottomSafeArea = false,
    ) {
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_models_custom_model_name, topSpacing = 0.dp)
        }
        item {
            AppInputView(
                value = draft.modelId,
                onValueChange = onModelIdChange,
                title = stringResource(AiImplRes.string.ai_provider_models_model_id),
                showClearButton = true,
                errorMessage = errors["modelId"].orEmpty(),
            )
        }
        item {
            AppInputView(
                value = draft.displayName,
                onValueChange = onDisplayNameChange,
                title = stringResource(AiImplRes.string.ai_provider_models_display_name),
                showClearButton = true,
            )
        }
        item {
            AppInputView(
                value = draft.contextWindowOverride,
                onValueChange = onContextWindowOverrideChange,
                title = stringResource(AiImplRes.string.ai_provider_models_context_window),
                errorMessage = errors["contextWindowOverride"].orEmpty(),
            )
        }
        item {
            AppInputView(
                value = draft.maxOutputTokensOverride,
                onValueChange = onMaxOutputTokensOverrideChange,
                title = stringResource(AiImplRes.string.ai_provider_models_max_output),
                errorMessage = errors["maxOutputTokensOverride"].orEmpty(),
            )
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_models_capabilities)
        }
        item {
            AppSwitchPreference(
                title = stringResource(AiImplRes.string.ai_provider_support_vision),
                checked = draft.supportsVision,
                onCheckedChange = onSupportsVisionChange,
            )
        }
        item {
            AppSwitchPreference(
                title = stringResource(AiImplRes.string.ai_provider_models_supports_tools),
                checked = draft.supportsTools,
                onCheckedChange = onSupportsToolsChange,
            )
        }
        item {
            AppSwitchPreference(
                title = stringResource(AiImplRes.string.ai_provider_models_supports_reasoning),
                checked = draft.supportsReasoning,
                onCheckedChange = onSupportsReasoningChange,
            )
        }
        item {
            AppCard {
                AppDropdownPreference(
                    title = stringResource(AiImplRes.string.ai_provider_models_reasoning),
                    items = overrideLabels,
                    selectedIndex = overrideStates.indexOf(draft.reasoningOverride).coerceAtLeast(0),
                    onSelectedIndexChange = { index -> overrideStates.getOrNull(index)?.let(onReasoningOverrideChange) },
                )
            }
        }
        if (draft.supportsReasoning) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_models_supported_efforts),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
            item {
                AppChipGroup(modifier = Modifier.padding(horizontal = SpaceHorizontalMedium)) {
                    effortOptions.forEach { effort ->
                        AppChip(
                            selected = effort in draft.reasoningEfforts,
                            onClick = { onToggleReasoningEffort(effort) },
                            label = effort.displayName,
                        )
                    }
                }
            }
            item {
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_effort_default_label),
                        items = listOf(ReasoningEffort.DEFAULT.displayName) + effortOptions.map { it.displayName },
                        selectedIndex = (listOf(ReasoningEffort.DEFAULT) + effortOptions).indexOf(draft.reasoningDefault).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            (listOf(ReasoningEffort.DEFAULT) + effortOptions).getOrNull(index)?.let(onReasoningDefaultChange)
                        },
                    )
                }
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_models_mandatory),
                    checked = draft.reasoningMandatory,
                    onCheckedChange = onReasoningMandatoryChange,
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_models_can_disable),
                    checked = draft.reasoningCanDisable && !draft.reasoningMandatory,
                    enabled = !draft.reasoningMandatory,
                    onCheckedChange = onReasoningCanDisableChange,
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_models_supports_budget),
                    checked = draft.reasoningSupportsBudget,
                    onCheckedChange = onReasoningBudgetChange,
                )
            }
            if (draft.reasoningSupportsBudget) {
                item {
                    AppInputView(
                        value = draft.maxBudgetTokens,
                        onValueChange = onMaxBudgetTokensChange,
                        title = stringResource(AiImplRes.string.ai_provider_models_max_budget),
                        errorMessage = errors["maxBudgetTokens"].orEmpty(),
                    )
                }
            }
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_models_request_overrides)
        }
        item {
            if (supportsProtocolOverride) {
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_models_protocol_override),
                        items = protocolLabels,
                        selectedIndex = protocolOptions.indexOf(draft.apiProtocolOverride).coerceAtLeast(0),
                        onSelectedIndexChange = { index -> protocolOptions.getOrNull(index)?.let(onProtocolOverrideChange) },
                    )
                }
            } else {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_models_protocol_unsupported),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
        }
        if (supportsProtocolOverride) {
            item {
                AppInputView(
                    value = draft.baseUrlOverride,
                    onValueChange = onBaseUrlOverrideChange,
                    title = stringResource(AiImplRes.string.ai_provider_models_base_url_override),
                    errorMessage = errors["baseUrlOverride"].orEmpty(),
                )
            }
        }
        item {
            AppButton(
                text = stringResource(
                    when {
                        isSaving -> AiImplRes.string.ai_provider_saving
                        isNew -> AiImplRes.string.ai_provider_models_add
                        else -> AiRes.string.ai_action_save
                    },
                ),
                onClick = onSave,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
                style = AppButtonStyle.FILLED,
            )
        }
    }
}

/**
 * 模型编辑页预览场景。
 *
 * @property draft 预览草稿
 * @property supportsProtocolOverride 是否允许协议与地址覆写
 */
internal data class ModelEditPreviewScenario(
    val draft: ProviderModelDraft,
    val supportsProtocolOverride: Boolean,
)

/**
 * 模型编辑页预览参数提供者。
 */
internal class ProviderModelEditPreviewParameterProvider : PreviewParameterProvider<ModelEditPreviewScenario> {
    /** 覆盖可覆写连接与不支持覆写的 Gemini 连接。 */
    override val values: Sequence<ModelEditPreviewScenario>
        get() = sequenceOf(
            ModelEditPreviewScenario(
                draft = ProviderModelDraft.empty().copy(
                    modelId = "gpt-6.1-sol",
                    displayName = "GPT-6.1 Sol",
                    supportsReasoning = true,
                    reasoningEfforts = setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
                    reasoningMandatory = true,
                ),
                supportsProtocolOverride = true,
            ),
            ModelEditPreviewScenario(
                draft = ProviderModelDraft.empty().copy(
                    modelId = "gemini-4-neon",
                    displayName = "Gemini 4 Neon",
                    supportsReasoning = true,
                ),
                supportsProtocolOverride = false,
            ),
        )
}

/**
 * 模型编辑页浅色预览。
 *
 * @param scenario 预览场景
 */
@ScreenPreview
@Composable
private fun ProviderModelEditScreenPreview(
    @PreviewParameter(ProviderModelEditPreviewParameterProvider::class) scenario: ModelEditPreviewScenario,
) {
    AppTheme {
        ProviderModelEditScreen(
            uiState = ProviderModelEditUiState.Success,
            draft = scenario.draft,
            isNew = false,
            supportsProtocolOverride = scenario.supportsProtocolOverride,
        )
    }
}

/**
 * 模型编辑页深色预览。
 *
 * @param scenario 预览场景
 */
@ScreenPreviewDark
@Composable
private fun ProviderModelEditScreenPreviewDark(
    @PreviewParameter(ProviderModelEditPreviewParameterProvider::class) scenario: ModelEditPreviewScenario,
) {
    AppTheme(darkTheme = true) {
        ProviderModelEditScreen(
            uiState = ProviderModelEditUiState.Success,
            draft = scenario.draft,
            isNew = false,
            supportsProtocolOverride = scenario.supportsProtocolOverride,
        )
    }
}
