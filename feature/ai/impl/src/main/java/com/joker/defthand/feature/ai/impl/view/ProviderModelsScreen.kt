package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.designsystem.component.AppLazyColumn
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.state.ProviderModelsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderModelsViewModel

/**
 * 供应商模型管理页面路由入口。
 *
 * @param navKey 路由参数，携带供应商连接标识
 * @param viewModel 模型管理页 ViewModel
 */
@Composable
internal fun ProviderModelsRoute(
    navKey: AiRoutes.ProviderModels,
    viewModel: ProviderModelsViewModel = hiltViewModel<ProviderModelsViewModel, ProviderModelsViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 页面阶段。
    val uiState by viewModel.uiState.collectAsState()
    // 当前供应商连接配置。
    val provider by viewModel.provider.collectAsState()
    // 搜索关键词。
    val query by viewModel.query.collectAsState()
    // 过滤后的模型列表。
    val visibleModels by viewModel.visibleModels.collectAsState()
    // 远端目录拉取状态。
    val isPulling by viewModel.isPulling.collectAsState()
    // 页面提示。
    val notice by viewModel.notice.collectAsState()
    // 待导入候选。
    val importCandidates by viewModel.importCandidates.collectAsState()
    // 已勾选的导入候选。
    val selectedIds by viewModel.selectedModelIds.collectAsState()
    // 导入面板搜索关键词。
    val importQuery by viewModel.importQuery.collectAsState()

    // 拉取结果到达后打开多选导入面板，面板内通过最新状态槽读取搜索、勾选与候选变化。
    val importCandidatesState = rememberUpdatedState(importCandidates.orEmpty())
    val importQueryState = rememberUpdatedState(importQuery)
    val selectedIdsState = rememberUpdatedState(selectedIds)
    val importVisible = importCandidates != null
    LaunchedEffect(importVisible) {
        if (!importVisible) return@LaunchedEffect
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(AiImplRes.string.ai_provider_models_import_title),
            content = {
                RemoteModelImportContent(
                    candidates = importCandidatesState.value,
                    query = importQueryState.value,
                    selectedIds = selectedIdsState.value,
                    onQueryChange = viewModel::onImportQueryChange,
                    onToggleCandidate = viewModel::onToggleImportCandidate,
                    onToggleAll = viewModel::onToggleImportAll,
                    onConfirm = viewModel::onConfirmImport,
                )
            },
            onDismissRequest = viewModel::onDismissImport,
        )
    }
    ProviderModelsScreen(
        uiState = uiState,
        configId = navKey.configId,
        provider = provider,
        query = query,
        models = visibleModels,
        isPulling = isPulling,
        notice = notice,
        onQueryChange = viewModel::onQueryChange,
        onPullModels = viewModel::onPullModels,
        onImportCatalog = viewModel::onImportCatalog,
        onToggleEnabled = viewModel::onToggleEnabled,
        onSelectModel = viewModel::onSelectModel,
        onDeleteModel = viewModel::onDeleteModel,
    )
}

/**
 * 供应商模型管理页骨架。
 *
 * @param uiState 页面阶段
 * @param configId 供应商连接标识
 * @param provider 当前供应商连接
 * @param query 搜索关键词
 * @param models 过滤后的模型
 * @param isPulling 远端目录拉取状态
 * @param notice 页面提示
 * @param onQueryChange 搜索关键词变化
 * @param onPullModels 拉取远端模型
 * @param onImportCatalog 导入官方预设
 * @param onToggleEnabled 切换启用
 * @param onSelectModel 设为当前模型
 * @param onDeleteModel 删除模型
 */
@Composable
internal fun ProviderModelsScreen(
    uiState: ProviderModelsUiState = ProviderModelsUiState.Loading,
    configId: String = "",
    provider: AiProviderConfig? = null,
    query: String = "",
    models: List<ProviderModel> = emptyList(),
    isPulling: Boolean = false,
    notice: String? = null,
    onQueryChange: (String) -> Unit = {},
    onPullModels: () -> Unit = {},
    onImportCatalog: () -> Unit = {},
    onToggleEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onSelectModel: (String) -> Unit = {},
    onDeleteModel: (ProviderModel) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_provider_models_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ProviderModelsUiState.Loading -> PageLoading()
            ProviderModelsUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_provider_load_failed,
                subtitle = null,
                onRetryClick = { navigateBack() },
            )
            ProviderModelsUiState.Success -> if (provider != null) {
                ProviderModelsContent(
                    contentPadding = paddingValues,
                    configId = configId,
                    provider = provider,
                    query = query,
                    models = models,
                    isPulling = isPulling,
                    notice = notice,
                    onQueryChange = onQueryChange,
                    onPullModels = onPullModels,
                    onImportCatalog = onImportCatalog,
                    onToggleEnabled = onToggleEnabled,
                    onSelectModel = onSelectModel,
                    onDeleteModel = onDeleteModel,
                )
            }
        }
    }
}

/**
 * 供应商模型管理内容。
 *
 * @param contentPadding 页面内边距
 * @param configId 连接标识
 * @param provider 当前连接
 * @param query 搜索关键词
 * @param models 过滤后的模型
 * @param isPulling 拉取状态
 * @param notice 页面提示
 * @param onQueryChange 搜索关键词变化
 * @param onPullModels 拉取远端模型
 * @param onImportCatalog 导入官方预设
 * @param onToggleEnabled 切换启用
 * @param onSelectModel 设为当前模型
 * @param onDeleteModel 删除模型
 */
@Composable
private fun ProviderModelsContent(
    contentPadding: PaddingValues,
    configId: String,
    provider: AiProviderConfig,
    query: String,
    models: List<ProviderModel>,
    isPulling: Boolean,
    notice: String?,
    onQueryChange: (String) -> Unit,
    onPullModels: () -> Unit,
    onImportCatalog: () -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onSelectModel: (String) -> Unit,
    onDeleteModel: (ProviderModel) -> Unit,
) {
    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        horizontalPadding = SpaceHorizontalMedium,
        bottomSafeArea = false,
    ) {
        item {
            AppTextField(
                value = query,
                onValueChange = onQueryChange,
                label = stringResource(AiImplRes.string.ai_provider_models_search),
                showClearButton = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            AppText(
                text = provider.providerName + " · " + apiProtocolLabel(provider.effectiveProtocolFor(null)),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
            )
        }
        notice?.let { message ->
            item {
                AppText(
                    text = message,
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
        }
        if (provider.models.isEmpty()) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_models_empty),
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
        } else if (models.isEmpty()) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_models_no_match),
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
        }
        items(models, key = { it.modelKey }) { model ->
            ModelRow(
                model = model,
                isCurrent = model.modelKey == provider.selectedModelKey,
                onToggleEnabled = { enabled -> onToggleEnabled(model.modelKey, enabled) },
                onSelect = { onSelectModel(model.modelKey) },
                onEdit = { AiNavigator.toProviderModelEdit(configId = configId, modelKey = model.modelKey) },
                onDelete = { onDeleteModel(model) },
            )
        }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppBasicComponent(
                            title = stringResource(
                                if (isPulling) AiImplRes.string.ai_provider_models_pulling else AiImplRes.string.ai_provider_models_pull,
                            ),
                            enabled = !isPulling,
                            onClick = onPullModels,
                        )
                    }
                    item {
                        AppBasicComponent(
                            title = stringResource(AiImplRes.string.ai_provider_models_import_catalog),
                            onClick = onImportCatalog,
                        )
                    }
                    item {
                        AppBasicComponent(
                            title = stringResource(AiImplRes.string.ai_provider_models_add_manual),
                            titleColor = AppColors.primary,
                            onClick = { AiNavigator.toProviderModelEdit(configId = configId) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 单个模型条目行。
 *
 * @param model 模型
 * @param isCurrent 是否为当前模型
 * @param onToggleEnabled 切换启用
 * @param onSelect 设为当前模型
 * @param onEdit 编辑模型
 * @param onDelete 删除模型
 */
@Composable
private fun ModelRow(
    model: ProviderModel,
    isCurrent: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val title = model.displayName.ifBlank { model.modelId }
    val visionLabel = stringResource(AiImplRes.string.ai_provider_models_summary_vision)
    val textLabel = stringResource(AiImplRes.string.ai_provider_models_summary_text)
    val toolsLabel = stringResource(AiImplRes.string.ai_provider_models_summary_tools)
    val noToolsLabel = stringResource(AiImplRes.string.ai_provider_models_summary_no_tools)
    val reasoningLabel = stringResource(AiImplRes.string.ai_provider_models_summary_reasoning)
    val noReasoningLabel = stringResource(AiImplRes.string.ai_provider_models_summary_no_reasoning)
    val summary = buildList {
        add(model.modelId)
        add(if (model.supportsVision) visionLabel else textLabel)
        add(if (model.supportsTools) toolsLabel else noToolsLabel)
        add(if (model.effectiveReasoning == true) reasoningLabel else noReasoningLabel)
        model.effectiveContextWindow?.let { add(stringResource(AiImplRes.string.ai_provider_models_summary_context, it)) }
    }.joinToString(" · ")
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item {
                AppSwitchPreference(
                    title = title,
                    summary = summary,
                    checked = model.enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }
            if (isCurrent) {
                item {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_provider_models_current, model.modelId),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.primary,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                    )
                }
            }
            item {
                AppRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall, Alignment.End),
                ) {
                    if (!isCurrent) {
                        AppTextButton(
                            text = stringResource(AiImplRes.string.ai_provider_models_select),
                            onClick = onSelect,
                            tone = com.joker.defthand.core.ui.component.button.AppTextButtonTone.PRIMARY,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AppTextButton(text = stringResource(AiImplRes.string.ai_provider_models_edit), onClick = onEdit)
                    AppTextButton(text = stringResource(AiImplRes.string.ai_provider_models_delete), onClick = onDelete)
                }
            }
        }
    }
}

/**
 * 远端模型多选导入面板内容。
 *
 * @param candidates 待导入候选
 * @param query 搜索关键词
 * @param selectedIds 已选模型标识集合
 * @param onQueryChange 搜索关键词变化
 * @param onToggleCandidate 切换单个候选勾选
 * @param onToggleAll 全选或取消全选可见候选
 * @param onConfirm 确认导入
 */
@Composable
internal fun RemoteModelImportContent(
    candidates: List<ProviderModel>,
    query: String,
    selectedIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onToggleCandidate: (String) -> Unit,
    onToggleAll: (Set<String>) -> Unit,
    onConfirm: () -> Unit,
) {
    val visible = remember(candidates, query) {
        val keyword = query.trim().lowercase()
        if (keyword.isEmpty()) candidates else candidates.filter {
            it.modelId.lowercase().contains(keyword) || it.displayName.lowercase().contains(keyword)
        }
    }
    val visibleIds = visible.mapTo(mutableSetOf()) { it.modelId }
    val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }
    AppLazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = sheetBottomSpace() + SpaceVerticalMedium),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        item {
            AppTextField(
                value = query,
                onValueChange = onQueryChange,
                label = stringResource(AiImplRes.string.ai_provider_models_search),
                showClearButton = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium),
            )
        }
        item {
            AppRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            ) {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_models_selected, selectedIds.size),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_provider_models_select_all),
                    onClick = { onToggleAll(visibleIds) },
                )
            }
        }
        items(visible, key = { it.modelId }) { candidate ->
            AppBasicComponent(
                title = candidate.displayName.ifBlank { candidate.modelId },
                summary = candidate.modelId + " · " + candidate.contextWindow?.let { "ctx " + it }.orEmpty(),
                endActions = {
                    AppChip(
                        selected = candidate.modelId in selectedIds,
                        onClick = { onToggleCandidate(candidate.modelId) },
                        label = if (candidate.modelId in selectedIds) "✓" else "",
                    )
                },
                onClick = { onToggleCandidate(candidate.modelId) },
            )
        }
        item {
            AppColumn(modifier = Modifier.fillMaxWidth().padding(SpacePaddingLarge)) {
                AppButton(
                    text = if (selectedIds.isEmpty()) {
                        stringResource(AiImplRes.string.ai_provider_models_import_pick)
                    } else {
                        stringResource(AiImplRes.string.ai_provider_models_import_confirm, selectedIds.size)
                    },
                    onClick = onConfirm,
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    style = AppButtonStyle.FILLED,
                )
            }
        }
    }
}

/**
 * 模型管理页预览参数提供者。
 */
internal class ProviderModelsPreviewParameterProvider : PreviewParameterProvider<Pair<AiProviderConfig, List<ProviderModel>>> {
    /** 覆盖有模型与已筛选为空两种状态。 */
    override val values: Sequence<Pair<AiProviderConfig, List<ProviderModel>>>
        get() = sequenceOf(
            previewProviderConfigWithModels() to previewProviderModels,
            previewProviderConfigWithModels() to emptyList(),
        )
}

/** 构造预览用带模型连接。 */
internal fun previewProviderConfigWithModels(): AiProviderConfig = AiProviderConfig(
    configId = "preview-connection",
    providerId = "builtin-openai",
    providerName = "OpenAI",
    providerType = "openai_compatible",
    providerSourceType = "openai",
    baseUrl = "https://api.openai.com/v1",
    openAiEndpointMode = "responses",
    models = previewProviderModels,
    selectedModelKey = "model-a",
    model = "gpt-6.1-sol",
)

/** 预览用模型列表。 */
internal val previewProviderModels: List<ProviderModel> = listOf(
    ProviderModel(modelKey = "model-a", modelId = "gpt-6.1-sol", displayName = "GPT-6.1 Sol", contextWindow = 1_050_000, toolCall = true, reasoning = true, supportsTemperature = null),
    ProviderModel(modelKey = "model-b", modelId = "gpt-6-luna", displayName = "GPT-6 Luna", contextWindow = 1_050_000, toolCall = true, reasoning = true, enabled = false),
)

/**
 * 模型管理页浅色预览。
 *
 * @param data 预览用连接与模型
 */
@ScreenPreview
@Composable
private fun ProviderModelsScreenPreview(
    @PreviewParameter(ProviderModelsPreviewParameterProvider::class) data: Pair<AiProviderConfig, List<ProviderModel>>,
) {
    AppTheme {
        ProviderModelsScreen(
            uiState = ProviderModelsUiState.Success,
            configId = "preview-connection",
            provider = data.first,
            models = data.second,
        )
    }
}

/**
 * 模型管理页深色预览。
 *
 * @param data 预览用连接与模型
 */
@ScreenPreviewDark
@Composable
private fun ProviderModelsScreenPreviewDark(
    @PreviewParameter(ProviderModelsPreviewParameterProvider::class) data: Pair<AiProviderConfig, List<ProviderModel>>,
) {
    AppTheme(darkTheme = true) {
        ProviderModelsScreen(
            uiState = ProviderModelsUiState.Success,
            configId = "preview-connection",
            provider = data.first,
            models = data.second,
        )
    }
}

/**
 * 远端模型导入面板浅色预览。
 */
@ComponentPreview
@Composable
private fun RemoteModelImportContentPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            RemoteModelImportContent(
                candidates = previewProviderModels,
                query = "",
                selectedIds = setOf("gpt-6.1-sol"),
                onQueryChange = {},
                onToggleCandidate = {},
                onToggleAll = {},
                onConfirm = {},
            )
        }
    }
}

/**
 * 远端模型导入面板深色预览。
 */
@ComponentPreviewDark
@Composable
private fun RemoteModelImportContentPreviewDark() {
    AppTheme(darkTheme = true) {
        AppColumn(padding = SpacePaddingLarge) {
            RemoteModelImportContent(
                candidates = previewProviderModels,
                query = "",
                selectedIds = emptySet(),
                onQueryChange = {},
                onToggleCandidate = {},
                onToggleAll = {},
                onConfirm = {},
            )
        }
    }
}
