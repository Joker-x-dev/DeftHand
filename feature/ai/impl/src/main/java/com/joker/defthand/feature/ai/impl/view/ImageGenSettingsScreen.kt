package com.joker.defthand.feature.ai.impl.view

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormAsyncAction
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.DoubaoImageConfig
import com.joker.defthand.feature.ai.api.datastore.GeminiImageConfig
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.datastore.OpenAiImageConfig
import com.joker.defthand.feature.ai.api.datastore.QwenImageConfig
import com.joker.defthand.feature.ai.api.datastore.SiliconFlowImageConfig
import com.joker.defthand.feature.ai.api.datastore.XaiImageConfig
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelPresets
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.repository.LinkedImageProviderOption
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.component.GeneratedImageTile
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsFeedback
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ImageGenField
import com.joker.defthand.feature.ai.impl.viewmodel.ImageGenGallerySummary
import com.joker.defthand.feature.ai.impl.viewmodel.ImageGenSettingsViewModel
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import java.util.Locale

/**
 * AI 生图设置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ImageGenSettingsRoute(
    viewModel: ImageGenSettingsViewModel = hiltViewModel(),
) {
    // 设置页阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 设置与凭据来自同一次编辑快照。
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    // 提交后按字段展示全部错误。
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    // 试画任务单独占用草稿。
    val testing by viewModel.actionRunning.collectAsStateWithLifecycle()
    // 保存与试画反馈。
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    // 保存是否进行中。
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 是否存在未保存修改。
    val dirty by viewModel.isDirty.collectAsStateWithLifecycle()
    // 当前等待确认的重置或放弃操作。
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    // 各渠道可关联的已有服务商。
    val linkedProviders by viewModel.linkedProviders.collectAsStateWithLifecycle()
    // 本地图库容量摘要。
    val gallerySummary by viewModel.gallerySummary.collectAsStateWithLifecycle()
    // 离开页面时终止进行中的试画；空闲状态下取消为无副作用操作。
    DisposableEffect(viewModel) {
        onDispose { viewModel.cancelFormAction() }
    }
    ImageGenSettingsScreen(
        uiState = uiState,
        settings = draft.settings,
        credentials = draft.credentials,
        errors = errors,
        feedback = feedback.copy(testing = testing),
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        linkedProviders = linkedProviders,
        gallerySummary = gallerySummary,
        onRetry = viewModel::onRetry,
        onEditSettings = viewModel::editSettings,
        onEditApiKey = viewModel::editApiKey,
        onSelectBackend = viewModel::selectBackend,
        onSelectLinkedProvider = viewModel::selectLinkedProvider,
        onSelectModel = viewModel::selectModel,
        onSelectAspectRatio = viewModel::selectAspectRatio,
        onSelectResolution = viewModel::selectResolution,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = viewModel::save,
        onCancelTest = viewModel::cancelFormAction,
        onTest = viewModel::testGenerate,
        onRefreshGallery = viewModel::refreshGallerySummary,
    )
}

/**
 * AI 生图设置页骨架。
 *
 * @param uiState 页面阶段
 * @param settings 草稿生图设置
 * @param credentials 草稿独立凭据
 * @param feedback 试画进行中与预览
 * @param saving 保存是否进行中
 * @param dirty 是否存在未保存修改
 * @param confirmation 当前等待确认的重置或放弃操作
 * @param linkedProviders 各渠道可关联已有服务商
 * @param gallerySummary 本地图库容量摘要
 * @param onRetry 读取失败后的重试回调
 * @param onEditSettings 设置变更回调
 * @param onEditApiKey 独立 API Key 变更回调
 * @param onSelectBackend 切换渠道回调
 * @param onSelectLinkedProvider 切换密钥来源回调
 * @param onSelectModel 选择模型回调
 * @param onSelectAspectRatio 选择默认宽高比回调
 * @param onSelectResolution 选择默认清晰度回调
 * @param onBackRequest 返回请求
 * @param onResetRequest 重置请求
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置表单
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 提交并返回首个错误字段
 * @param errors 当前字段错误资源
 * @param onCancelTest 取消试画
 * @param onTest 试画测试回调
 * @param onRefreshGallery 刷新图库摘要回调
 * @author Joker.X
 */
@Composable
internal fun ImageGenSettingsScreen(
    uiState: ImageGenSettingsUiState = ImageGenSettingsUiState.Loading,
    settings: ImageGenSettings = ImageGenSettings(),
    credentials: ImageGenCredentials = ImageGenCredentials(),
    feedback: ImageGenSettingsFeedback = ImageGenSettingsFeedback(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    linkedProviders: Map<ImageGenBackend, List<LinkedImageProviderOption>> = emptyMap(),
    gallerySummary: ImageGenGallerySummary = ImageGenGallerySummary(),
    onRetry: () -> Unit = {},
    onEditSettings: ((ImageGenSettings) -> ImageGenSettings) -> Unit = {},
    onEditApiKey: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectBackend: (ImageGenBackend) -> Unit = {},
    onSelectLinkedProvider: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectModel: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectAspectRatio: (ImageGenAspectRatio) -> Unit = {},
    onSelectResolution: (ImageGenResolution) -> Unit = {},
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    errors: Map<ImageGenField, Int> = emptyMap(),
    onCancelTest: () -> Unit = {},
    onSave: () -> ImageGenField? = { null },
    onTest: () -> Unit = {},
    onRefreshGallery: () -> Unit = {},
) {
    val title = stringResource(ImplRes.string.imagegen_settings_title)
    when (uiState) {
        ImageGenSettingsUiState.Loading -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        ImageGenSettingsUiState.Error -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { EmptyError(onRetryClick = onRetry) }

        ImageGenSettingsUiState.Success -> {
            val rows = imageGenSettingsContent(
                errors = errors,
                onCancelTest = onCancelTest,
                settings = settings,
                credentials = credentials,
                feedback = feedback,
                saving = saving,
                linkedProviders = linkedProviders,
                gallerySummary = gallerySummary,
                onEditSettings = onEditSettings,
                onEditApiKey = onEditApiKey,
                onSelectBackend = onSelectBackend,
                onSelectLinkedProvider = onSelectLinkedProvider,
                onSelectModel = onSelectModel,
                onSelectAspectRatio = onSelectAspectRatio,
                onSelectResolution = onSelectResolution,
                onTest = onTest,
                onRefreshGallery = onRefreshGallery,
            )
            AppFormScaffold(
                title = title,
                saving = saving,
                actionRunning = feedback.testing,
                dirty = dirty,
                confirmation = confirmation,
                onBackRequest = onBackRequest,
                onSave = {
                    onSave()?.let { field ->
                        val key = when (field) {
                            ImageGenField.Model -> "model"
                            ImageGenField.Endpoint -> if ("linked" in rows) "linked" else "endpoint"
                            ImageGenField.Key -> if ("linked" in rows) "linked" else "api-key"
                        }
                        rows.keys.indexOf(key)
                    }
                },
                onResetRequest = onResetRequest,
                onConfirmDiscard = onConfirmDiscard,
                onConfirmReset = onConfirmReset,
                onDismissConfirmation = onDismissConfirmation,
            ) {
                rows.forEach { (key, render) -> animatedPageItem(key) { render() } }
            }
        }
    }
}

/**
 * AI 生图设置页内容区，按分区展示开关、服务来源、接入参数、默认偏好、试画与图库入口。
 *
 * 连接参数使用带常驻字段标题的卡片式输入框；关联已有服务商时，密钥与接口地址以只读摘要展示，
 * 独立配置时展示可编辑的接口地址、API Key 与渠道扩展参数。
 *
 * @param settings 草稿生图设置
 * @param credentials 草稿独立凭据
 * @param feedback 试画进行中与预览
 * @param saving 保存是否进行中
 * @param linkedProviders 各渠道可关联已有服务商
 * @param gallerySummary 本地图库容量摘要
 * @param onEditSettings 设置变更回调
 * @param onEditApiKey 独立 API Key 变更回调
 * @param onSelectBackend 切换渠道回调
 * @param onSelectLinkedProvider 切换密钥来源回调
 * @param onSelectModel 选择模型回调
 * @param onSelectAspectRatio 选择默认宽高比回调
 * @param onSelectResolution 选择默认清晰度回调
 * @param errors 当前字段错误资源
 * @param onCancelTest 取消试画
 * @param onTest 试画测试回调
 * @param onRefreshGallery 刷新图库摘要回调
 * @return 按展示顺序排列的可见条目，定位和渲染共用稳定键
 * @author Joker.X
 */
@Composable
private fun imageGenSettingsContent(
    errors: Map<ImageGenField, Int>,
    onCancelTest: () -> Unit,
    settings: ImageGenSettings,
    credentials: ImageGenCredentials,
    feedback: ImageGenSettingsFeedback,
    saving: Boolean,
    linkedProviders: Map<ImageGenBackend, List<LinkedImageProviderOption>>,
    gallerySummary: ImageGenGallerySummary,
    onEditSettings: ((ImageGenSettings) -> ImageGenSettings) -> Unit,
    onEditApiKey: (ImageGenBackend, String) -> Unit,
    onSelectBackend: (ImageGenBackend) -> Unit,
    onSelectLinkedProvider: (ImageGenBackend, String) -> Unit,
    onSelectModel: (ImageGenBackend, String) -> Unit,
    onSelectAspectRatio: (ImageGenAspectRatio) -> Unit,
    onSelectResolution: (ImageGenResolution) -> Unit,
    onTest: () -> Unit,
    onRefreshGallery: () -> Unit,
): Map<String, @Composable () -> Unit> {
    val backend = settings.backend
    val presets = ImageGenModelPresets.forBackend(backend)
    val currentModel = settings.model(backend)
    val options = linkedProviders[backend].orEmpty()
    val currentLinkId = settings.linkedProviderId(backend)
    val currentApiKey = credentials.value(backend)
    // 自动匹配优先复用已配置 API Key 的匹配服务商；独立 Key 优先于关联来源。
    val resolvedLink = options.firstOrNull { option ->
        option.hasApiKey && currentApiKey.isBlank() &&
            ((currentLinkId.isEmpty() && backend != ImageGenBackend.DOUBAO) || option.id == currentLinkId) && currentLinkId != ImageGenSettings.STANDALONE_LINK_ID
    }
    val usingLinkedProvider = resolvedLink != null && resolvedLink.hasApiKey && currentApiKey.isBlank()
    // 显式选择的服务商即使未配置 Key 也属于关联来源，界面保留只读来源摘要与缺失提示。
    val explicitLinkedOption = currentLinkId
        .takeIf { it.isNotEmpty() && it != ImageGenSettings.STANDALONE_LINK_ID && currentApiKey.isBlank() }
        ?.let { id -> options.firstOrNull { option -> option.id == id } }
    val linkedCredentialOption = if (usingLinkedProvider) resolvedLink else explicitLinkedOption
    val linkedKeyMissing = linkedCredentialOption != null && !linkedCredentialOption.hasApiKey
    val effectiveBaseUrl = when {
        usingLinkedProvider -> resolvedLink.baseUrl
        backend == ImageGenBackend.OPENAI_COMPATIBLE -> settings.openAi.baseUrl
        else -> ""
    }
    val capability = remember(backend, currentModel, effectiveBaseUrl) {
        ImageGenModelCapability.resolve(backend, currentModel, effectiveBaseUrl)
    }
    val effectiveResolution = capability.clampResolution(settings.defaultResolution)
    val resolutionLabels = if (capability.resolutionIsQualityTier) {
        capability.supportedResolutions.map { resolution ->
            if (resolution == ImageGenResolution.R_1K) stringResource(ImplRes.string.imagegen_quality_standard_auto)
            else stringResource(ImplRes.string.imagegen_quality_high)
        }
    } else {
        capability.supportedResolutions.map { resolution -> resolutionLabel(resolution) }
    }
    val linkChoiceIds = buildList {
        if (backend != ImageGenBackend.DOUBAO) add("")
        options.forEach { option -> add(option.id) }
        add(ImageGenSettings.STANDALONE_LINK_ID)
    }
    val linkChoiceLabels = buildList {
        if (backend != ImageGenBackend.DOUBAO) add(stringResource(ImplRes.string.imagegen_link_auto_match))
        options.forEach { option -> add(option.name) }
        add(stringResource(ImplRes.string.imagegen_link_standalone))
    }
    val linkChoiceSummaries = buildList {
        if (backend != ImageGenBackend.DOUBAO) add(stringResource(ImplRes.string.imagegen_source_auto_match_summary))
        options.forEach { option ->
            add(
                stringResource(
                    if (option.hasApiKey) ImplRes.string.imagegen_source_provider_summary
                    else ImplRes.string.imagegen_source_provider_no_key_summary,
                ),
            )
        }
        add(stringResource(ImplRes.string.imagegen_source_standalone_summary))
    }
    // 独立 Key 在运行时优先；不属于当前可选项的关联标识按独立配置展示。
    val effectiveLinkId = if (currentApiKey.isNotBlank()) ImageGenSettings.STANDALONE_LINK_ID else currentLinkId
    val selectedLinkIndex = linkChoiceIds.indexOf(effectiveLinkId).let { index ->
        if (index >= 0) index else linkChoiceIds.indexOf(ImageGenSettings.STANDALONE_LINK_ID).coerceAtLeast(0)
    }
    val standaloneSourceLabel = stringResource(ImplRes.string.imagegen_link_standalone)
    val selectedLinkLabel = linkChoiceLabels.getOrElse(selectedLinkIndex) { standaloneSourceLabel }
    val credentialSourceSummary = when {
        usingLinkedProvider && currentLinkId.isEmpty() && backend != ImageGenBackend.DOUBAO ->
            stringResource(ImplRes.string.imagegen_source_auto_match_current, resolvedLink.name)
        else -> currentValueText(selectedLinkLabel)
    }
    val autoMatchMissed = backend != ImageGenBackend.DOUBAO && currentLinkId.isEmpty() &&
        currentApiKey.isBlank() && resolvedLink == null
    val standaloneOverridesLink = currentApiKey.isNotBlank() &&
        currentLinkId.isNotEmpty() && currentLinkId != ImageGenSettings.STANDALONE_LINK_ID
    val sourceNoteRes = when {
        linkedKeyMissing -> ImplRes.string.imagegen_source_provider_missing_key
        autoMatchMissed -> ImplRes.string.imagegen_source_auto_match_none
        standaloneOverridesLink -> ImplRes.string.imagegen_source_linked_key_override
        else -> null
    }
    val selectedPreset = presets.firstOrNull { it.id == currentModel.trim() }
    val notSetLabel = stringResource(ImplRes.string.imagegen_value_not_set)
    val selectedPresetSummary = selectedPreset?.let {
        stringResource(ImplRes.string.imagegen_preset_option, it.label, it.id)
    } ?: stringResource(
        ImplRes.string.imagegen_preset_custom_current,
        currentModel.trim().ifEmpty { notSetLabel },
    )
    val enabled = !saving && !feedback.testing
    return buildMap<String, @Composable () -> Unit> {
        put("enable-title") {
            SectionHeading(
                titleResId = ImplRes.string.imagegen_section_general,
                topSpacing = 0.dp,
            )
        }
        put("enable") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = stringResource(ImplRes.string.imagegen_enable_title),
                    summary = stringResource(ImplRes.string.imagegen_enable_summary),
                    checked = settings.enabled,
                    enabled = enabled,
                    onCheckedChange = { checked -> onEditSettings { it.copy(enabled = checked) } },
                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                )
            }
        }
        put("service-title") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_service)
        }
        put("service") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_provider_channel),
                            summary = currentValueText(backendLabel(backend)),
                            startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_server) },
                            enabled = enabled,
                            items = ImageGenBackend.entries.map { backendLabel(it) },
                            selectedIndex = ImageGenBackend.entries.indexOf(backend).coerceAtLeast(0),
                            // 长渠道名称由摘要换行展示，行尾不重复显示完整取值。
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                ImageGenBackend.entries.getOrNull(index)?.let(onSelectBackend)
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = formFieldTitle(
                                stringResource(ImplRes.string.imagegen_credential_source),
                                settings.enabled && linkedCredentialOption != null,
                            ),
                            summary = credentialSourceSummary,
                            startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_key) },
                            enabled = enabled,
                            items = linkChoiceLabels,
                            itemSummaries = linkChoiceSummaries,
                            selectedIndex = selectedLinkIndex,
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                val id = linkChoiceIds.getOrElse(index) { ImageGenSettings.STANDALONE_LINK_ID }
                                onSelectLinkedProvider(backend, id)
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_model_presets),
                            summary = currentValueText(selectedPresetSummary),
                            startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_cpu_2) },
                            enabled = enabled,
                            items = presets.map { preset ->
                                stringResource(ImplRes.string.imagegen_preset_option, preset.label, preset.id)
                            } + stringResource(ImplRes.string.imagegen_preset_custom_model),
                            selectedIndex = presets.indexOfFirst { it.id == currentModel.trim() }
                                .let { if (it >= 0) it else presets.size },
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                presets.getOrNull(index)?.let { preset -> onSelectModel(backend, preset.id) }
                            },
                        )
                    }
                }
            }
        }
        if (sourceNoteRes != null) {
            put("source-note") {
                AppText(
                    text = stringResource(sourceNoteRes),
                    level = AppTextLevel.CAPTION,
                    color = if (sourceNoteRes == ImplRes.string.imagegen_source_linked_key_override) {
                        AppColors.onSurfaceSecondary
                    } else {
                        AppColors.error
                    },
                    modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                )
            }
        }
        if (capability.deprecationNotice != null) {
            put("deprecation") {
                AppText(
                    text = stringResource(ImplRes.string.imagegen_notice_model_retired),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                )
            }
        }
        put("connection-title") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_connection)
        }
        put("model") {
            AppInputView(
                value = currentModel,
                errorMessage = errors[ImageGenField.Model]?.let { stringResource(it) }.orEmpty(),
                onValueChange = { value -> onSelectModel(backend, value) },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
                title = stringResource(
                    if (backend == ImageGenBackend.DOUBAO) ImplRes.string.imagegen_field_model_or_endpoint_id
                    else ImplRes.string.imagegen_field_model_id,
                ),
                label = stringResource(ImplRes.string.imagegen_field_model_placeholder),
                showClearButton = true,
            )
        }
        if (linkedCredentialOption != null) {
            put("linked") {
                val linked = linkedCredentialOption
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        item {
                            AppBasicComponent(
                                title = stringResource(ImplRes.string.imagegen_field_api_key),
                                summary = errors[ImageGenField.Key]?.let { stringResource(it) } ?: if (linkedKeyMissing) {
                                    stringResource(ImplRes.string.imagegen_linked_key_missing, linked.name)
                                } else {
                                    stringResource(ImplRes.string.imagegen_linked_key_configured, linked.name)
                                },
                                summaryColor = if (linkedKeyMissing) AppColors.error else null,
                                startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_key) },
                            )
                        }
                        item {
                            AppBasicComponent(
                                title = stringResource(ImplRes.string.imagegen_field_base_url),
                                summary = errors[ImageGenField.Endpoint]?.let { stringResource(it) } ?: linkedEndpointDisplay(
                                    backend = backend,
                                    configuredBaseUrl = linked.baseUrl,
                                    qwenRegion = settings.qwen.region,
                                ),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_link) },
                            )
                        }
                    }
                }
            }
        } else {
            if (backend == ImageGenBackend.GEMINI) {
                put("platform") {
                    val modes = listOf(ImageGenGeminiEndpoint.AI_STUDIO, ImageGenGeminiEndpoint.VERTEX_AI)
                    val currentMode = ImageGenGeminiEndpoint.normalize(settings.gemini.endpointMode)
                    val currentModeIndex = modes.indexOf(currentMode).coerceAtLeast(0)
                    val modeLabels = listOf(
                        stringResource(ImplRes.string.imagegen_gemini_endpoint_ai_studio),
                        stringResource(ImplRes.string.imagegen_gemini_endpoint_vertex),
                    )
                    val modeSummaries = listOf(
                        stringResource(ImplRes.string.imagegen_gemini_endpoint_ai_studio_summary),
                        stringResource(ImplRes.string.imagegen_gemini_endpoint_vertex_summary),
                    )
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_gemini_platform),
                            summary = currentValueText(modeLabels.getOrElse(currentModeIndex) { modeLabels.first() }),
                            startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_world) },
                            enabled = enabled,
                            items = modeLabels,
                            itemSummaries = modeSummaries,
                            selectedIndex = currentModeIndex,
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                val mode = modes.getOrElse(index) { ImageGenGeminiEndpoint.AI_STUDIO }
                                onEditSettings { it.copy(gemini = it.gemini.copy(endpointMode = mode)) }
                            },
                        )
                    }
                }
            }
            if (backend == ImageGenBackend.QWEN) {
                put("region") {
                    val regions = listOf(AiSpeechRegion.BEIJING, AiSpeechRegion.SINGAPORE)
                    val currentRegionIndex = regions.indexOf(settings.qwen.region).coerceAtLeast(0)
                    val regionLabels = listOf(
                        stringResource(ImplRes.string.imagegen_qwen_region_beijing),
                        stringResource(ImplRes.string.imagegen_qwen_region_singapore),
                    )
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_qwen_region),
                            summary = currentValueText(regionLabels.getOrElse(currentRegionIndex) { regionLabels.first() }),
                            startAction = { AppPreferenceIcon(ImplRes.drawable.ic_tabler_world) },
                            enabled = enabled,
                            items = regionLabels,
                            selectedIndex = currentRegionIndex,
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                val region = regions.getOrElse(index) { AiSpeechRegion.BEIJING }
                                onEditSettings { it.copy(qwen = it.qwen.copy(region = region)) }
                            },
                        )
                    }
                }
            }
            put("endpoint") {
                val baseUrlValue: String
                val baseUrlHintRes: Int
                val onBaseUrlChange: (String) -> Unit
                when (backend) {
                    ImageGenBackend.GEMINI -> {
                        baseUrlValue = settings.gemini.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_gemini
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(gemini = it.gemini.copy(baseUrl = value)) }
                        }
                    }

                    ImageGenBackend.OPENAI_COMPATIBLE -> {
                        baseUrlValue = settings.openAi.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_openai
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(openAi = it.openAi.copy(baseUrl = value)) }
                        }
                    }

                    ImageGenBackend.XAI -> {
                        baseUrlValue = settings.xai.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_xai
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(xai = it.xai.copy(baseUrl = value)) }
                        }
                    }

                    ImageGenBackend.DOUBAO -> {
                        baseUrlValue = settings.doubao.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_doubao
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(doubao = it.doubao.copy(baseUrl = value)) }
                        }
                    }

                    ImageGenBackend.QWEN -> {
                        baseUrlValue = settings.qwen.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_qwen
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(qwen = it.qwen.copy(baseUrl = value)) }
                        }
                    }

                    ImageGenBackend.SILICONFLOW -> {
                        baseUrlValue = settings.siliconFlow.baseUrl
                        baseUrlHintRes = ImplRes.string.imagegen_field_base_url_hint_siliconflow
                        onBaseUrlChange = { value ->
                            onEditSettings { it.copy(siliconFlow = it.siliconFlow.copy(baseUrl = value)) }
                        }
                    }
                }
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                    AppInputView(
                        value = baseUrlValue,
                        errorMessage = errors[ImageGenField.Endpoint]?.let { stringResource(it) }.orEmpty(),
                        onValueChange = onBaseUrlChange,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = enabled,
                        title = stringResource(ImplRes.string.imagegen_field_base_url),
                        label = stringResource(ImplRes.string.imagegen_field_base_url_placeholder),
                        showClearButton = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    AppText(
                        text = stringResource(baseUrlHintRes),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceSecondary,
                        modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                    )
                }
            }
            if (
                backend == ImageGenBackend.GEMINI &&
                ImageGenGeminiEndpoint.normalize(settings.gemini.endpointMode) == ImageGenGeminiEndpoint.VERTEX_AI
            ) {
                put("project") {
                    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                        AppInputView(
                            value = settings.gemini.vertexProject,
                            onValueChange = { value ->
                                onEditSettings { it.copy(gemini = it.gemini.copy(vertexProject = value)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = enabled,
                            title = stringResource(ImplRes.string.imagegen_field_vertex_project),
                            label = stringResource(ImplRes.string.imagegen_field_optional_placeholder),
                            showClearButton = true,
                        )
                        AppText(
                            text = stringResource(ImplRes.string.imagegen_field_vertex_project_hint),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceSecondary,
                            modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                        )
                    }
                }
                put("location") {
                    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                        AppInputView(
                            value = settings.gemini.vertexLocation,
                            onValueChange = { value ->
                                onEditSettings { it.copy(gemini = it.gemini.copy(vertexLocation = value)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = enabled,
                            title = stringResource(ImplRes.string.imagegen_field_vertex_location),
                            label = stringResource(ImplRes.string.imagegen_field_optional_placeholder),
                            showClearButton = true,
                        )
                        AppText(
                            text = stringResource(ImplRes.string.imagegen_field_vertex_location_hint),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceSecondary,
                            modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                        )
                    }
                }
            }
            put("api-key") {
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                    AppInputView(
                        value = currentApiKey,
                        errorMessage = errors[ImageGenField.Key]?.let { stringResource(it) }.orEmpty(),
                        required = settings.enabled,
                        onValueChange = { value -> onEditApiKey(backend, value) },
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(ImplRes.string.imagegen_field_api_key),
                        label = stringResource(ImplRes.string.imagegen_field_api_key_hint),
                        enabled = enabled,
                        showClearButton = true,
                        showPasswordToggle = true,
                        // 独立密钥默认以圆点遮蔽，通过卡片内置按钮切换明文。
                        initialPasswordVisible = false,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    AppText(
                        text = stringResource(
                            if (currentApiKey.isBlank()) ImplRes.string.imagegen_key_missing
                            else ImplRes.string.imagegen_key_configured,
                        ),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceSecondary,
                        modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                    )
                }
            }
            if (backend == ImageGenBackend.OPENAI_COMPATIBLE) {
                put("quality") {
                    val currentQuality = normalizeImageGenOpenAiQuality(settings.openAi.quality)
                    val qualityLabels = imageGenOpenAiQualityOptions.map { quality -> imageGenOpenAiQualityLabel(quality) }
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_field_openai_quality),
                            summary = currentValueText(imageGenOpenAiQualityLabel(currentQuality)),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                            enabled = enabled,
                            items = qualityLabels,
                            selectedIndex = imageGenOpenAiQualityOptions.indexOf(currentQuality).coerceAtLeast(0),
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                imageGenOpenAiQualityOptions.getOrNull(index)?.let { quality ->
                                    onEditSettings { it.copy(openAi = it.openAi.copy(quality = quality)) }
                                }
                            },
                        )
                    }
                }
            }
        }
        put("defaults-title") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_defaults)
        }
        put("defaults") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_default_aspect_ratio),
                            summary = currentValueText(ratioLabel(settings.defaultAspectRatio)),
                            startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_photo) },
                            enabled = enabled,
                            items = ImageGenAspectRatio.entries.map { ratioLabel(it) },
                            selectedIndex = ImageGenAspectRatio.entries.indexOf(settings.defaultAspectRatio).coerceAtLeast(0),
                            showValue = false,
                            onSelectedIndexChange = { index ->
                                ImageGenAspectRatio.entries.getOrNull(index)?.let(onSelectAspectRatio)
                            },
                        )
                    }
                    item {
                        val resolutionTitleRes = if (capability.resolutionIsQualityTier) {
                            ImplRes.string.imagegen_default_quality_tier
                        } else {
                            ImplRes.string.imagegen_default_resolution
                        }
                        val resolutionTitle = stringResource(resolutionTitleRes)
                        if (capability.supportedResolutions.size > 1) {
                            val effectiveIndex = capability.supportedResolutions.indexOf(effectiveResolution).coerceAtLeast(0)
                            AppDropdownPreference(
                                title = resolutionTitle,
                                summary = currentValueText(
                                    resolutionLabels.getOrElse(effectiveIndex) { resolutionLabels.firstOrNull().orEmpty() },
                                ),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                                enabled = enabled,
                                items = resolutionLabels,
                                selectedIndex = effectiveIndex,
                                showValue = false,
                                onSelectedIndexChange = { index ->
                                    capability.supportedResolutions.getOrNull(index)?.let(onSelectResolution)
                                },
                            )
                        } else {
                            AppBasicComponent(
                                title = resolutionTitle,
                                summary = stringResource(
                                    ImplRes.string.imagegen_default_resolution_fixed,
                                    resolutionLabels.firstOrNull().orEmpty(),
                                ),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                            )
                        }
                    }
                    animatedFormItem("doubao-watermark", backend == ImageGenBackend.DOUBAO) {
                        AppSwitchPreference(
                            title = stringResource(ImplRes.string.imagegen_doubao_watermark_title),
                            summary = stringResource(ImplRes.string.imagegen_doubao_watermark_summary),
                            checked = settings.doubao.watermark,
                            enabled = enabled,
                            onCheckedChange = { checked ->
                                onEditSettings { it.copy(doubao = it.doubao.copy(watermark = checked)) }
                            },
                        )
                    }
                    animatedFormItem("qwen-extend", backend == ImageGenBackend.QWEN) {
                        AppSwitchPreference(
                            title = stringResource(ImplRes.string.imagegen_qwen_prompt_extend_title),
                            summary = stringResource(ImplRes.string.imagegen_qwen_prompt_extend_summary),
                            checked = settings.qwen.promptExtend,
                            enabled = enabled,
                            onCheckedChange = { checked ->
                                onEditSettings { it.copy(qwen = it.qwen.copy(promptExtend = checked)) }
                            },
                        )
                    }
                    animatedFormItem("qwen-watermark", backend == ImageGenBackend.QWEN) {
                        AppSwitchPreference(
                            title = stringResource(ImplRes.string.imagegen_qwen_watermark_title),
                            checked = settings.qwen.watermark,
                            enabled = enabled,
                            onCheckedChange = { checked ->
                                onEditSettings { it.copy(qwen = it.qwen.copy(watermark = checked)) }
                            },
                        )
                    }
                }
            }
        }
        put("trial-title") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_trial)
        }
        put("trial") {
            AppFormAsyncAction(
                title = stringResource(ImplRes.string.imagegen_action_test),
                status = stringResource(
                    if (feedback.testing) ImplRes.string.imagegen_action_testing
                    else ImplRes.string.imagegen_action_test_start,
                ),
                running = feedback.testing,
                enabled = enabled,
                onStart = onTest,
                onCancel = onCancelTest,
            )
        }
        if (feedback.previewRecord != null) {
            put("preview") {
                TestPreviewCard(record = feedback.previewRecord)
            }
        }
        put("gallery-title") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_local_images)
        }
        put("gallery") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppArrowPreference(
                    title = stringResource(ImplRes.string.imagegen_open_gallery),
                    summary = if (gallerySummary.count > 0) {
                        stringResource(
                            ImplRes.string.imagegen_gallery_summary_count,
                            gallerySummary.count,
                            formatImageStorageSize(gallerySummary.totalBytes),
                        )
                    } else {
                        stringResource(ImplRes.string.imagegen_gallery_summary_empty)
                    },
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_photo) },
                    enabled = enabled,
                    onClick = {
                        onRefreshGallery()
                        AiNavigator.toImageGenGallery()
                    },
                )
            }
        }
    }
}

/**
 * 生成带本地化前缀的当前取值摘要。
 *
 * @param value 当前选项展示文案
 * @return 包含当前取值的摘要文本
 * @author Joker.X
 */
@Composable
private fun currentValueText(value: String): String =
    stringResource(ImplRes.string.imagegen_current_value, value)

/** OpenAI 兼容 quality 请求参数的界面选项，取值与协议请求语义一致。 */
internal val imageGenOpenAiQualityOptions: List<String> = listOf("auto", "low", "medium", "high")

/**
 * 将持久化的 quality 取值映射为界面可选项。
 *
 * 空白、大小写差异或未知旧值均收敛到协议接受的四个选项，异常值安全回退 auto。
 *
 * @param value 持久化的 quality 字符串
 * @return 可选项之一
 * @author Joker.X
 */
internal fun normalizeImageGenOpenAiQuality(value: String): String =
    value.trim().lowercase().takeIf { it in imageGenOpenAiQualityOptions } ?: "auto"

/**
 * 将协议 quality 取值映射为本地化展示文案。
 *
 * 仅改变界面显示，保存与请求仍使用协议取值。
 *
 * @param value 归一化后的 quality 取值
 * @return 当前语言对应的展示文案
 * @author Joker.X
 */
@Composable
private fun imageGenOpenAiQualityLabel(value: String): String = stringResource(
    when (value) {
        "low" -> ImplRes.string.imagegen_quality_option_low
        "medium" -> ImplRes.string.imagegen_quality_option_medium
        "high" -> ImplRes.string.imagegen_quality_option_high
        else -> ImplRes.string.imagegen_quality_option_auto
    },
)

/**
 * 解析关联服务商在界面上展示的接口地址。
 *
 * 服务商未填写地址时展示该渠道运行时回退的官方默认地址。
 *
 * @param backend 生图渠道
 * @param configuredBaseUrl 关联服务商已配置的地址
 * @param qwenRegion 千问独立配置中的地域，用于回退千问官方默认地址
 * @return 用于只读展示的接口地址
 * @author Joker.X
 */
internal fun linkedEndpointDisplay(
    backend: ImageGenBackend,
    configuredBaseUrl: String,
    qwenRegion: AiSpeechRegion,
): String = configuredBaseUrl.trim().ifEmpty {
    when (backend) {
        ImageGenBackend.GEMINI -> ImageGenGeminiEndpoint.DEFAULT_BASE_URL
        ImageGenBackend.OPENAI_COMPATIBLE -> OpenAiImageConfig.DEFAULT_BASE_URL
        ImageGenBackend.XAI -> XaiImageConfig.DEFAULT_BASE_URL
        ImageGenBackend.DOUBAO -> DoubaoImageConfig.DEFAULT_BASE_URL
        ImageGenBackend.QWEN -> QwenImageConfig(region = qwenRegion).defaultEndpoint()
        ImageGenBackend.SILICONFLOW -> SiliconFlowImageConfig.DEFAULT_BASE_URL
    }
}

/**
 * 试画成功后的预览卡片，点击进入大图查看。
 *
 * @param record 试画保存的图片记录
 * @author Joker.X
 */
@Composable
private fun TestPreviewCard(record: GeneratedImageRecord) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { CommonNavigator.toImageViewer(images = listOf(record.filePath)) },
    ) {
        AppRow(
            padding = SpacePaddingLarge,
            horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            GeneratedImageTile(
                filePath = record.filePath,
                modifier = Modifier.fillMaxWidth(0.35f).aspectRatio(1f),
                onClick = { CommonNavigator.toImageViewer(images = listOf(record.filePath)) },
            )
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                AppText(
                    text = stringResource(ImplRes.string.imagegen_test_preview_title),
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurface,
                )
                AppText(
                    text = record.model + " · " + record.width + "×" + record.height,
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/**
 * 生图渠道展示文案。
 *
 * @param backend 生图渠道
 * @return 本地化渠道名称
 * @author Joker.X
 */
@Composable
internal fun backendLabel(backend: ImageGenBackend): String = stringResource(
    when (backend) {
        ImageGenBackend.GEMINI -> ImplRes.string.imagegen_backend_gemini
        ImageGenBackend.OPENAI_COMPATIBLE -> ImplRes.string.imagegen_backend_openai
        ImageGenBackend.XAI -> ImplRes.string.imagegen_backend_xai
        ImageGenBackend.DOUBAO -> ImplRes.string.imagegen_backend_doubao
        ImageGenBackend.QWEN -> ImplRes.string.imagegen_backend_qwen
        ImageGenBackend.SILICONFLOW -> ImplRes.string.imagegen_backend_siliconflow
    },
)

/**
 * 画面宽高比展示文案。
 *
 * @param ratio 宽高比
 * @return 本地化宽高比名称
 * @author Joker.X
 */
@Composable
internal fun ratioLabel(ratio: ImageGenAspectRatio): String = stringResource(
    when (ratio) {
        ImageGenAspectRatio.AUTO -> ImplRes.string.imagegen_aspect_ratio_auto
        ImageGenAspectRatio.RATIO_1_1 -> ImplRes.string.imagegen_aspect_ratio_1_1
        ImageGenAspectRatio.RATIO_16_9 -> ImplRes.string.imagegen_aspect_ratio_16_9
        ImageGenAspectRatio.RATIO_9_16 -> ImplRes.string.imagegen_aspect_ratio_9_16
        ImageGenAspectRatio.RATIO_4_3 -> ImplRes.string.imagegen_aspect_ratio_4_3
        ImageGenAspectRatio.RATIO_3_4 -> ImplRes.string.imagegen_aspect_ratio_3_4
        ImageGenAspectRatio.RATIO_3_2 -> ImplRes.string.imagegen_aspect_ratio_3_2
        ImageGenAspectRatio.RATIO_2_3 -> ImplRes.string.imagegen_aspect_ratio_2_3
    },
)

/**
 * 清晰度展示文案。
 *
 * @param resolution 清晰度档位
 * @return 本地化清晰度名称
 * @author Joker.X
 */
@Composable
internal fun resolutionLabel(resolution: ImageGenResolution): String = stringResource(
    when (resolution) {
        ImageGenResolution.R_1K -> ImplRes.string.imagegen_resolution_1k
        ImageGenResolution.R_2K -> ImplRes.string.imagegen_resolution_2k
        ImageGenResolution.R_4K -> ImplRes.string.imagegen_resolution_4k
    },
)

/**
 * 格式化图片存储容量。
 *
 * @param bytes 字节数
 * @return 人类可读容量文本
 * @author Joker.X
 */
internal fun formatImageStorageSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/**
 * 生图设置页预览宿主。
 *
 * @param settings 预览设置
 * @param credentials 预览独立凭据
 * @param linkedProviders 预览可关联服务商
 * @param feedback 预览反馈
 * @param gallerySummary 预览图库摘要
 * @param saving 是否展示保存中状态
 * @param dark 是否使用深色主题
 * @author Joker.X
 */
@Composable
private fun ImageGenSettingsPreviewHost(
    settings: ImageGenSettings,
    credentials: ImageGenCredentials = ImageGenCredentials(),
    linkedProviders: Map<ImageGenBackend, List<LinkedImageProviderOption>> = emptyMap(),
    feedback: ImageGenSettingsFeedback = ImageGenSettingsFeedback(),
    gallerySummary: ImageGenGallerySummary = ImageGenGallerySummary(),
    saving: Boolean = false,
    dark: Boolean = false,
) {
    AppTheme(darkTheme = dark) {
        ImageGenSettingsScreen(
            uiState = ImageGenSettingsUiState.Success,
            settings = settings,
            credentials = credentials,
            feedback = feedback,
            saving = saving,
            linkedProviders = linkedProviders,
            gallerySummary = gallerySummary,
        )
    }
}

/**
 * 构建独立 API Key 的 OpenAI 兼容生图预览设置。
 *
 * @return 预览用生图设置
 * @author Joker.X
 */
private fun previewOpenAiSettings(): ImageGenSettings = ImageGenSettings(
    enabled = true,
    backend = ImageGenBackend.OPENAI_COMPATIBLE,
    defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
    defaultResolution = ImageGenResolution.R_2K,
    openAi = OpenAiImageConfig(
        model = "gpt-image-2.6-flare",
        baseUrl = OpenAiImageConfig.DEFAULT_BASE_URL,
        quality = "auto",
    ),
)

/**
 * 构建千问独立配置的预览设置。
 *
 * @return 预览用生图设置
 * @author Joker.X
 */
private fun previewQwenSettings(): ImageGenSettings = ImageGenSettings(
    enabled = true,
    backend = ImageGenBackend.QWEN,
    defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
    defaultResolution = ImageGenResolution.R_2K,
    qwen = QwenImageConfig(region = AiSpeechRegion.SINGAPORE, promptExtend = true, watermark = false),
)

/**
 * 构建 Gemini 自动关联服务商的预览设置。
 *
 * @return 预览用生图设置
 * @author Joker.X
 */
private fun previewGeminiSettings(): ImageGenSettings = ImageGenSettings(
    enabled = true,
    backend = ImageGenBackend.GEMINI,
    defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
    defaultResolution = ImageGenResolution.R_2K,
    gemini = GeminiImageConfig(),
)

/**
 * 构建 Gemini 关联服务商预览列表。
 *
 * @param providerName 预览展示的服务商名称
 * @param hasApiKey 是否已配置 API Key
 * @return 按渠道分组关联服务商
 * @author Joker.X
 */
private fun previewGeminiProviders(
    providerName: String,
    hasApiKey: Boolean = true,
): Map<ImageGenBackend, List<LinkedImageProviderOption>> = mapOf(
    ImageGenBackend.GEMINI to listOf(
        LinkedImageProviderOption(
            id = "preview-gemini",
            name = providerName,
            hasApiKey = hasApiKey,
            baseUrl = ImageGenGeminiEndpoint.DEFAULT_BASE_URL,
        ),
    ),
)

/**
 * 构建试画成功后的预览图片记录。
 *
 * @return 预览图片记录
 * @author Joker.X
 */
private fun previewTestRecord(): GeneratedImageRecord = GeneratedImageRecord(
    id = "img_preview_trial",
    filePath = "preview://blue-tall",
    mimeType = "image/png",
    width = 1024,
    height = 1024,
    prompt = "preview",
    model = "gpt-image-2.6-flare",
)

/**
 * 构建 Gemini Vertex AI 独立配置预览设置。
 *
 * @return 预览用生图设置
 * @author Joker.X
 */
private fun previewVertexSettings(): ImageGenSettings = ImageGenSettings(
    enabled = true,
    backend = ImageGenBackend.GEMINI,
    defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
    defaultResolution = ImageGenResolution.R_2K,
    gemini = GeminiImageConfig(
        endpointMode = ImageGenGeminiEndpoint.VERTEX_AI,
        baseUrl = "",
        vertexProject = "",
        vertexLocation = "global",
    ),
)

/**
 * 构建显式关联未配置密钥服务商的 Gemini 预览设置。
 *
 * @return 预览用生图设置
 * @author Joker.X
 */
private fun previewLinkedWithoutKeySettings(): ImageGenSettings = ImageGenSettings(
    enabled = true,
    backend = ImageGenBackend.GEMINI,
    defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
    defaultResolution = ImageGenResolution.R_2K,
    gemini = GeminiImageConfig(linkedProviderId = "preview-gemini"),
)

/**
 * 生图设置页浅色预览：独立 API Key、连接参数齐全并展示试画成功结果。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ImageGenSettingsScreenPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewOpenAiSettings(),
        credentials = ImageGenCredentials(openAiApiKey = "sk-preview-openai-key"),
        feedback = ImageGenSettingsFeedback(
            previewRecord = previewTestRecord(),
        ),
        gallerySummary = ImageGenGallerySummary(count = 12, totalBytes = 24_000_000L),
    )
}

/**
 * 生图设置页深色预览：与浅色主表单保持同一独立 API Key 状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ImageGenSettingsScreenPreviewDark() {
    ImageGenSettingsPreviewHost(
        settings = previewOpenAiSettings(),
        credentials = ImageGenCredentials(openAiApiKey = "sk-preview-openai-key"),
        feedback = ImageGenSettingsFeedback(
            previewRecord = previewTestRecord(),
        ),
        gallerySummary = ImageGenGallerySummary(count = 12, totalBytes = 24_000_000L),
        dark = true,
    )
}

/**
 * 生图设置页浅色整页预览，加高视口用于核对全部表单与操作区。
 *
 * @author Joker.X
 */
@Preview(name = "Full page light", showBackground = true, widthDp = 360, heightDp = 1760)
@Composable
private fun ImageGenSettingsFullPreview() {
    ImageGenSettingsScreenPreview()
}

/**
 * 生图设置页深色整页预览，加高视口用于核对全部表单与操作区。
 *
 * @author Joker.X
 */
@Preview(
    name = "Full page dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1760,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ImageGenSettingsFullPreviewDark() {
    ImageGenSettingsScreenPreviewDark()
}

/**
 * 关联已有服务商预览：自动匹配已配置 API Key 的服务商并展示只读凭据摘要。
 *
 * @author Joker.X
 */
@Preview(name = "Linked provider", showBackground = true, widthDp = 360, heightDp = 1520)
@Composable
private fun ImageGenSettingsLinkedProviderPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewGeminiSettings(),
        linkedProviders = previewGeminiProviders("Gemini Work"),
        gallerySummary = ImageGenGallerySummary(count = 4, totalBytes = 7_200_000L),
    )
}

/**
 * 试画等待态预览：展示进行中提示与按钮等待文案。
 *
 * @author Joker.X
 */
@Preview(name = "Testing wait", showBackground = true, widthDp = 360, heightDp = 1570)
@Composable
private fun ImageGenSettingsTestingPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewQwenSettings(),
        credentials = ImageGenCredentials(qwenApiKey = "sk-preview-qwen-key"),
        feedback = ImageGenSettingsFeedback(testing = true),
        gallerySummary = ImageGenGallerySummary(count = 2, totalBytes = 3_600_000L),
    )
}

/**
 * 保存等待态深色预览：展示保存中禁用状态。
 *
 * @author Joker.X
 */
@Preview(
    name = "Saving wait dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1570,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ImageGenSettingsSavingPreviewDark() {
    ImageGenSettingsPreviewHost(
        settings = previewQwenSettings(),
        credentials = ImageGenCredentials(qwenApiKey = "sk-preview-qwen-key"),
        saving = true,
        gallerySummary = ImageGenGallerySummary(count = 2, totalBytes = 3_600_000L),
        dark = true,
    )
}

/**
 * Gemini Vertex AI 独立配置预览：核对平台摘要、可选项目地域与地址字段。
 *
 * @author Joker.X
 */
@Preview(name = "Vertex AI standalone", showBackground = true, widthDp = 360, heightDp = 1710)
@Composable
private fun ImageGenSettingsVertexPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewVertexSettings(),
        credentials = ImageGenCredentials(geminiApiKey = "google-preview-key"),
        gallerySummary = ImageGenGallerySummary(count = 6, totalBytes = 11_000_000L),
    )
}

/**
 * 关联服务商缺少密钥预览：核对只读来源行与缺失提示。
 *
 * @author Joker.X
 */
@Preview(name = "Linked provider missing key", showBackground = true, widthDp = 360, heightDp = 1480)
@Composable
private fun ImageGenSettingsMissingKeyPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewLinkedWithoutKeySettings(),
        linkedProviders = previewGeminiProviders("Gemini Work", hasApiKey = false),
    )
}

/**
 * 中文整页预览：核对默认资源语言与中文标签排版。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow light", showBackground = true, widthDp = 300, heightDp = 1900)
@Composable
private fun ImageGenSettingsNarrowPreview() {
    ImageGenSettingsPreviewHost(
        settings = previewOpenAiSettings(),
        credentials = ImageGenCredentials(openAiApiKey = "sk-preview-openai-key"),
        gallerySummary = ImageGenGallerySummary(count = 12, totalBytes = 24_000_000L),
    )
}

/**
 * 中文整页预览：核对默认资源语言与中文标签排版。
 *
 * @author Joker.X
 */
@Preview(name = "Chinese full page", showBackground = true, widthDp = 360, heightDp = 1760, locale = "zh-rCN")
@Composable
private fun ImageGenSettingsChinesePreview() {
    ImageGenSettingsPreviewHost(
        settings = previewOpenAiSettings(),
        credentials = ImageGenCredentials(openAiApiKey = "sk-preview-openai-key"),
        feedback = ImageGenSettingsFeedback(
            previewRecord = previewTestRecord(),
        ),
        gallerySummary = ImageGenGallerySummary(count = 12, totalBytes = 24_000_000L),
    )
}

/**
 * 生图质量参数下拉菜单预览宿主。
 *
 * @param dark 是否使用深色主题
 * @param selected 当前选中的参数值
 * @author Joker.X
 */
@Composable
private fun ImageGenQualityMenuPreviewContent(dark: Boolean, selected: String) {
    AppTheme(darkTheme = dark) {
        AppScaffold(
            titleText = stringResource(ImplRes.string.imagegen_settings_title),
            showBackIcon = false,
        ) { paddingValues ->
            AppColumn(
                modifier = Modifier.padding(paddingValues).padding(horizontal = SpacePaddingLarge),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            ) {
                AppBox {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_field_openai_quality),
                            summary = currentValueText(imageGenOpenAiQualityLabel(selected)),
                            startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_sparkles) },
                            items = imageGenOpenAiQualityOptions.map { quality -> imageGenOpenAiQualityLabel(quality) },
                            selectedIndex = imageGenOpenAiQualityOptions.indexOf(selected).coerceAtLeast(0),
                            showValue = false,
                            onSelectedIndexChange = {},
                        )
                    }
                    // 展开态使用与设置行同源的选项模型，菜单宿主负责渲染全部 quality 协议取值。
                    AppListPopup(
                        show = true,
                        onDismissRequest = {},
                        groups = listOf(
                            AppDropdownGroup(
                                items = imageGenOpenAiQualityOptions.map { quality ->
                                    AppDropdownItem(
                                        text = imageGenOpenAiQualityLabel(quality),
                                        selected = quality == selected,
                                    )
                                },
                            ),
                        ),
                        position = AppPopupPosition.DROPDOWN,
                        alignment = AppPopupAlignment.START,
                    )
                }
            }
        }
    }
}

/**
 * 英文生成质量参数下拉展开预览。
 *
 * @author Joker.X
 */
@Preview(name = "Quality menu EN", showBackground = true, widthDp = 360, heightDp = 560)
@Composable
private fun ImageGenQualityMenuPreview() {
    ImageGenQualityMenuPreviewContent(dark = false, selected = "auto")
}

/**
 * 中文生成质量参数下拉展开预览。
 *
 * @author Joker.X
 */
@Preview(name = "Quality menu ZH", showBackground = true, widthDp = 360, heightDp = 560, locale = "zh-rCN")
@Composable
private fun ImageGenQualityMenuChinesePreview() {
    ImageGenQualityMenuPreviewContent(dark = false, selected = "auto")
}

/**
 * 深色生成质量参数下拉展开预览。
 *
 * @author Joker.X
 */
@Preview(
    name = "Quality menu dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 560,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ImageGenQualityMenuDarkPreview() {
    ImageGenQualityMenuPreviewContent(dark = true, selected = "medium")
}

/**
 * 中文关联服务商预览：核对中文来源摘要与只读凭据行。
 *
 * @author Joker.X
 */
@Preview(name = "Chinese linked provider", showBackground = true, widthDp = 360, heightDp = 1520, locale = "zh-rCN")
@Composable
private fun ImageGenSettingsLinkedProviderChinesePreview() {
    ImageGenSettingsPreviewHost(
        settings = previewGeminiSettings(),
        linkedProviders = previewGeminiProviders("Gemini 主力账号"),
        gallerySummary = ImageGenGallerySummary(count = 4, totalBytes = 7_200_000L),
    )
}
