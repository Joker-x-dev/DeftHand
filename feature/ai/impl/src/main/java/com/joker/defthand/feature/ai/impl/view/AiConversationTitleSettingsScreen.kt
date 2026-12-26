package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettings
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.AiConversationTitleUiState
import com.joker.defthand.feature.ai.impl.model.AiConversationTitleModelOption
import com.joker.defthand.feature.ai.impl.viewmodel.AiConversationTitleSettingsViewModel
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 会话标题设置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiConversationTitleSettingsRoute(
    viewModel: AiConversationTitleSettingsViewModel = hiltViewModel(),
) {
    // 会话标题设置页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 标题设置本体。
    val settings by viewModel.settings.collectAsState()
    // 可选模型，首项为跟随当前模型。
    val modelOptions by viewModel.modelOptions.collectAsState()
    // 当前选中的模型下标。
    val selectedModelIndex by viewModel.selectedModelIndex.collectAsState()
    // 当前模型可选的思考强度，null 表示自动最低强度。
    val reasoningOptions by viewModel.reasoningOptions.collectAsState()
    // 当前选中的思考强度下标。
    val selectedReasoningIndex by viewModel.selectedReasoningIndex.collectAsState()

    AiConversationTitleSettingsScreen(
        uiState = uiState,
        settings = settings,
        modelOptions = modelOptions,
        selectedModelIndex = selectedModelIndex,
        reasoningOptions = reasoningOptions,
        selectedReasoningIndex = selectedReasoningIndex,
        onRetry = viewModel::onRetry,
        onEnabledChange = viewModel::onEnabledChange,
        onModelSelected = viewModel::onModelSelected,
        onReasoningSelected = viewModel::onReasoningSelected,
    )
}

/**
 * 会话标题设置页骨架。
 *
 * @param uiState 页面阶段
 * @param settings 标题设置
 * @param modelOptions 可选模型，首项为跟随当前模型
 * @param selectedModelIndex 当前模型下标
 * @param reasoningOptions 可选思考强度，null 表示自动最低强度
 * @param selectedReasoningIndex 当前思考强度下标
 * @param onRetry 读取失败后的重试回调
 * @param onEnabledChange 自动生成开关变化回调
 * @param onModelSelected 模型选择回调
 * @param onReasoningSelected 思考强度选择回调
 * @author Joker.X
 */
@Composable
internal fun AiConversationTitleSettingsScreen(
    uiState: AiConversationTitleUiState = AiConversationTitleUiState.Loading,
    settings: AiConversationTitleSettings = AiConversationTitleSettings(),
    modelOptions: List<AiConversationTitleModelOption> = emptyList(),
    selectedModelIndex: Int = 0,
    reasoningOptions: List<ReasoningEffort?> = listOf(null),
    selectedReasoningIndex: Int = 0,
    onRetry: () -> Unit = {},
    onEnabledChange: (Boolean) -> Unit = {},
    onModelSelected: (Int) -> Unit = {},
    onReasoningSelected: (Int) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_conversation_title_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            AiConversationTitleUiState.Loading -> PageLoading()
            AiConversationTitleUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiConversationTitleUiState.Success -> AiConversationTitleSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                modelOptions = modelOptions,
                selectedModelIndex = selectedModelIndex,
                reasoningOptions = reasoningOptions,
                selectedReasoningIndex = selectedReasoningIndex,
                onEnabledChange = onEnabledChange,
                onModelSelected = onModelSelected,
                onReasoningSelected = onReasoningSelected,
            )
        }
    }
}

/**
 * 会话标题设置页内容。
 *
 * 分组内依次是自动生成开关、生成模型与推理强度；模型不支持调整思考强度时，推理强度项置灰并说明原因。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 标题设置
 * @param modelOptions 可选模型，首项为跟随当前模型
 * @param selectedModelIndex 当前模型下标
 * @param reasoningOptions 可选思考强度，null 表示自动最低强度
 * @param selectedReasoningIndex 当前思考强度下标
 * @param onEnabledChange 自动生成开关变化回调
 * @param onModelSelected 模型选择回调
 * @param onReasoningSelected 思考强度选择回调
 * @author Joker.X
 */
@Composable
private fun AiConversationTitleSettingsContent(
    contentPadding: PaddingValues,
    settings: AiConversationTitleSettings,
    modelOptions: List<AiConversationTitleModelOption>,
    selectedModelIndex: Int,
    reasoningOptions: List<ReasoningEffort?>,
    selectedReasoningIndex: Int,
    onEnabledChange: (Boolean) -> Unit,
    onModelSelected: (Int) -> Unit,
    onReasoningSelected: (Int) -> Unit,
) {
    val followLabel = stringResource(AiImplRes.string.ai_conversation_title_model_follow)
    val modelLabels = modelOptions.map { option ->
        when {
            option.configId.isBlank() && option.modelName.isBlank() -> followLabel
            option.configId.isBlank() -> stringResource(
                AiImplRes.string.ai_conversation_title_model_follow_with,
                option.modelName,
            )

            else -> stringResource(
                AiImplRes.string.ai_conversation_title_model_option,
                option.providerName,
                option.modelName,
            )
        }
    }
    val effortLabels = reasoningOptions.map { effort ->
        when (effort) {
            null -> stringResource(AiImplRes.string.ai_conversation_title_reasoning_auto)
            ReasoningEffort.DEFAULT ->
                stringResource(AiImplRes.string.ai_conversation_title_reasoning_default)

            else -> effort.displayName
        }
    }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        animatedPageItem(key = "conversation-title-settings") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_conversation_title_section))
                AppCard {
                    AppListGroup {
                        item {
                            AppSwitchPreference(
                                title = stringResource(AiImplRes.string.ai_conversation_title_enabled),
                                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_message_circle) },
                                checked = settings.enabled,
                                onCheckedChange = onEnabledChange,
                            )
                        }
                        item {
                            AppDropdownPreference(
                                title = stringResource(AiImplRes.string.ai_conversation_title_model),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_brain) },
                                items = modelLabels,
                                selectedIndex = selectedModelIndex.coerceIn(
                                    0,
                                    (modelLabels.size - 1).coerceAtLeast(0),
                                ),
                                enabled = settings.enabled && modelLabels.isNotEmpty(),
                                onSelectedIndexChange = onModelSelected,
                            )
                        }
                        item {
                            if (reasoningOptions.size > 1) {
                                AppDropdownPreference(
                                    title = stringResource(AiImplRes.string.ai_conversation_title_reasoning),
                                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_bulb) },
                                    items = effortLabels,
                                    selectedIndex = selectedReasoningIndex.coerceIn(
                                        0,
                                        (effortLabels.size - 1).coerceAtLeast(0),
                                    ),
                                    enabled = settings.enabled,
                                    onSelectedIndexChange = onReasoningSelected,
                                )
                            } else {
                                // 模型未声明多档思考强度时，设置项置灰并说明原因。
                                AppBasicComponent(
                                    title = stringResource(AiImplRes.string.ai_conversation_title_reasoning),
                                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_bulb) },
                                    summary = stringResource(
                                        AiImplRes.string.ai_conversation_title_reasoning_unsupported,
                                    ),
                                    enabled = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 会话标题设置页浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiConversationTitleSettingsScreenPreview() {
    AppTheme {
        AiConversationTitleSettingsScreen(
            uiState = AiConversationTitleUiState.Success,
            settings = AiConversationTitleSettings(enabled = true),
            modelOptions = previewTitleModelOptions(),
            selectedModelIndex = 0,
            reasoningOptions = listOf(
                null,
                ReasoningEffort.OFF,
                ReasoningEffort.DEFAULT,
                ReasoningEffort.MEDIUM,
            ),
            selectedReasoningIndex = 0,
        )
    }
}

/**
 * 会话标题设置页深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiConversationTitleSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiConversationTitleSettingsScreen(
            uiState = AiConversationTitleUiState.Success,
            settings = AiConversationTitleSettings(
                enabled = true,
                providerConfigId = "preview-config",
                reasoningEffort = ReasoningEffort.HIGH.wireValue,
            ),
            modelOptions = previewTitleModelOptions(),
            selectedModelIndex = 1,
            reasoningOptions = listOf(null),
            selectedReasoningIndex = 0,
        )
    }
}

/**
 * 构造预览用模型选项。
 *
 * @return 跟随当前模型与一个已保存模型
 * @author Joker.X
 */
private fun previewTitleModelOptions(): List<AiConversationTitleModelOption> = listOf(
    AiConversationTitleModelOption(
        configId = "",
        providerName = "",
        modelName = "deepseek-chat",
        reasoningEfforts = listOf(
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT,
            ReasoningEffort.MEDIUM,
        ),
    ),
    AiConversationTitleModelOption(
        configId = "preview-config",
        providerName = "DeepSeek",
        modelName = "deepseek-chat",
        reasoningEfforts = emptyList(),
    ),
)
