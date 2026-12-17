package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppPasswordField
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenCredentials
import com.joker.defthand.feature.ai.api.datastore.ImageGenGeminiEndpoint
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelCapability
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelPreset
import com.joker.defthand.feature.ai.api.model.imagegen.ImageGenModelPresets
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.component.GeneratedImageTile
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageRecord
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsFeedback
import com.joker.defthand.feature.ai.impl.state.ImageGenSettingsUiState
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
    // 草稿生图设置。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 草稿独立凭据，输出已脱敏。
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    // 保存与试画反馈。
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    // 各渠道可关联的已有服务商。
    val linkedProviders by viewModel.linkedProviders.collectAsStateWithLifecycle()
    // 本地图库容量摘要。
    val gallerySummary by viewModel.gallerySummary.collectAsStateWithLifecycle()
    // 试画进行中离开页面时取消请求。
    DisposableEffect(viewModel) {
        onDispose { if (feedback.testing) viewModel.cancelTest() }
    }
    ImageGenSettingsScreen(
        uiState = uiState,
        settings = settings,
        credentials = credentials,
        feedback = feedback,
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
        onSave = viewModel::save,
        onTest = viewModel::testGenerate,
        onRefreshGallery = viewModel::refreshGallerySummary,
    )
}

/**
 * AI 生图设置页整页预览。
 *
 * 使用加高视口核对全部配置分组、试画预览与图库入口的完整排布。
 *
 * @author Joker.X
 */
@androidx.compose.ui.tooling.preview.Preview(showBackground = true, backgroundColor = 0xFFF7F8FA, widthDp = 360, heightDp = 1500)
@Composable
private fun ImageGenSettingsFullPreview() {
    ImageGenSettingsScreenPreview()
}

/**
 * AI 生图设置页骨架。
 *
 * @param uiState 页面阶段
 * @param settings 草稿生图设置
 * @param credentials 草稿独立凭据
 * @param feedback 保存与试画反馈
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
 * @param onSave 保存配置回调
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
    linkedProviders: Map<ImageGenBackend, List<com.joker.defthand.feature.ai.api.repository.LinkedImageProviderOption>> = emptyMap(),
    gallerySummary: ImageGenGallerySummary = ImageGenGallerySummary(),
    onRetry: () -> Unit = {},
    onEditSettings: ((ImageGenSettings) -> ImageGenSettings) -> Unit = {},
    onEditApiKey: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectBackend: (ImageGenBackend) -> Unit = {},
    onSelectLinkedProvider: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectModel: (ImageGenBackend, String) -> Unit = { _, _ -> },
    onSelectAspectRatio: (ImageGenAspectRatio) -> Unit = {},
    onSelectResolution: (ImageGenResolution) -> Unit = {},
    onSave: () -> Unit = {},
    onTest: () -> Unit = {},
    onRefreshGallery: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(ImplRes.string.imagegen_settings_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ImageGenSettingsUiState.Loading -> PageLoading()
            ImageGenSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            ImageGenSettingsUiState.Success -> ImageGenSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                credentials = credentials,
                feedback = feedback,
                linkedProviders = linkedProviders,
                gallerySummary = gallerySummary,
                onEditSettings = onEditSettings,
                onEditApiKey = onEditApiKey,
                onSelectBackend = onSelectBackend,
                onSelectLinkedProvider = onSelectLinkedProvider,
                onSelectModel = onSelectModel,
                onSelectAspectRatio = onSelectAspectRatio,
                onSelectResolution = onSelectResolution,
                onSave = onSave,
                onTest = onTest,
                onRefreshGallery = onRefreshGallery,
            )
        }
    }
}

/**
 * AI 生图设置页内容区，按分区展示开关、渠道、连接参数、默认偏好、反馈与图库入口。
 *
 * @param contentPadding 页面内边距
 * @author Joker.X
 */
@Composable
private fun ImageGenSettingsContent(
    contentPadding: PaddingValues,
    settings: ImageGenSettings,
    credentials: ImageGenCredentials,
    feedback: ImageGenSettingsFeedback,
    linkedProviders: Map<ImageGenBackend, List<com.joker.defthand.feature.ai.api.repository.LinkedImageProviderOption>>,
    gallerySummary: ImageGenGallerySummary,
    onEditSettings: ((ImageGenSettings) -> ImageGenSettings) -> Unit,
    onEditApiKey: (ImageGenBackend, String) -> Unit,
    onSelectBackend: (ImageGenBackend) -> Unit,
    onSelectLinkedProvider: (ImageGenBackend, String) -> Unit,
    onSelectModel: (ImageGenBackend, String) -> Unit,
    onSelectAspectRatio: (ImageGenAspectRatio) -> Unit,
    onSelectResolution: (ImageGenResolution) -> Unit,
    onSave: () -> Unit,
    onTest: () -> Unit,
    onRefreshGallery: () -> Unit,
) {
    val backend = settings.backend
    val presets = ImageGenModelPresets.forBackend(backend)
    val currentModel = settings.model(backend)
    val options = linkedProviders[backend].orEmpty()
    val currentLinkId = settings.linkedProviderId(backend)
    val currentApiKey = credentials.value(backend)
    val resolvedLink = options.firstOrNull { option ->
        option.hasApiKey && currentApiKey.isBlank() &&
            (currentLinkId.isEmpty() || option.id == currentLinkId) && currentLinkId != ImageGenSettings.STANDALONE_LINK_ID
    }
    val usingLinkedProvider = resolvedLink != null && resolvedLink.hasApiKey && currentApiKey.isBlank()
    val effectiveBaseUrl = when {
        usingLinkedProvider -> resolvedLink!!.baseUrl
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
        options.forEach { option ->
            add(
                if (option.hasApiKey) option.name
                else stringResource(ImplRes.string.imagegen_link_provider_no_key, option.name),
            )
        }
        add(stringResource(ImplRes.string.imagegen_link_standalone))
    }
    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        modifier = Modifier.imePadding(),
    ) {
        item(key = "imagegen-enable") {
            AppCard {
                AppSwitchPreference(
                    title = stringResource(ImplRes.string.imagegen_enable_title),
                    summary = stringResource(ImplRes.string.imagegen_enable_summary),
                    checked = settings.enabled,
                    onCheckedChange = { checked -> onEditSettings { it.copy(enabled = checked) } },
                )
            }
        }
        item(key = "imagegen-service-heading") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_service)
        }
        item(key = "imagegen-service") {
            AppCard {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_provider_channel),
                            items = ImageGenBackend.entries.map { backendLabel(it) },
                            selectedIndex = ImageGenBackend.entries.indexOf(backend).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                ImageGenBackend.entries.getOrNull(index)?.let(onSelectBackend)
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_credential_source),
                            items = linkChoiceLabels,
                            selectedIndex = linkChoiceIds.indexOf(currentLinkId).let { if (it >= 0) it else 0 },
                            onSelectedIndexChange = { index ->
                                val id = linkChoiceIds.getOrElse(index) { ImageGenSettings.STANDALONE_LINK_ID }
                                onSelectLinkedProvider(backend, id)
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_model_presets),
                            items = presets.map { preset -> preset.label + " (" + preset.id + ")" } +
                                stringResource(ImplRes.string.imagegen_preset_custom_model),
                            selectedIndex = presets.indexOfFirst { it.id == currentModel.trim() }
                                .let { if (it >= 0) it else presets.size },
                            onSelectedIndexChange = { index ->
                                presets.getOrNull(index)?.let { preset -> onSelectModel(backend, preset.id) }
                            },
                        )
                    }
                }
            }
        }
        if (usingLinkedProvider) {
            item(key = "imagegen-linked-footer") {
                AppText(
                    text = stringResource(ImplRes.string.imagegen_linked_provider_footer, resolvedLink!!.name),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.primary,
                )
            }
        }
        capability.deprecationNotice?.let { notice ->
            item(key = "imagegen-deprecation") {
                AppText(text = notice, level = AppTextLevel.CAPTION, color = AppColors.error)
            }
        }
        item(key = "imagegen-connection-heading") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_connection)
        }
        item(key = "imagegen-connection") {
            AppCard {
                AppColumn(padding = SpaceVerticalSmall, verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                    AppTextField(
                        value = currentModel,
                        onValueChange = { value -> onSelectModel(backend, value) },
                        label = if (backend == ImageGenBackend.DOUBAO) {
                            stringResource(ImplRes.string.imagegen_field_model_or_endpoint_id)
                        } else {
                            stringResource(ImplRes.string.imagegen_field_model_id)
                        },
                    )
                    if (!usingLinkedProvider) {
                        when (backend) {
                            ImageGenBackend.GEMINI -> {
                                val modes = listOf(ImageGenGeminiEndpoint.AI_STUDIO, ImageGenGeminiEndpoint.VERTEX_AI)
                                val modeLabels = listOf(
                                    stringResource(ImplRes.string.imagegen_gemini_endpoint_ai_studio),
                                    stringResource(ImplRes.string.imagegen_gemini_endpoint_vertex),
                                )
                                AppDropdownPreference(
                                    title = stringResource(ImplRes.string.imagegen_gemini_platform),
                                    items = modeLabels,
                                    selectedIndex = modes.indexOf(ImageGenGeminiEndpoint.normalize(settings.gemini.endpointMode)).coerceAtLeast(0),
                                    onSelectedIndexChange = { index ->
                                        val mode = modes.getOrElse(index) { ImageGenGeminiEndpoint.AI_STUDIO }
                                        onEditSettings { it.copy(gemini = it.gemini.copy(endpointMode = mode)) }
                                    },
                                )
                                AppTextField(
                                    value = settings.gemini.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(gemini = it.gemini.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_base_url_optional),
                                )
                                if (ImageGenGeminiEndpoint.normalize(settings.gemini.endpointMode) == ImageGenGeminiEndpoint.VERTEX_AI) {
                                    AppTextField(
                                        value = settings.gemini.vertexProject,
                                        onValueChange = { value -> onEditSettings { it.copy(gemini = it.gemini.copy(vertexProject = value)) } },
                                        label = stringResource(ImplRes.string.imagegen_field_vertex_project),
                                    )
                                    AppTextField(
                                        value = settings.gemini.vertexLocation,
                                        onValueChange = { value -> onEditSettings { it.copy(gemini = it.gemini.copy(vertexLocation = value)) } },
                                        label = stringResource(ImplRes.string.imagegen_field_vertex_location_default),
                                    )
                                }
                            }

                            ImageGenBackend.OPENAI_COMPATIBLE -> {
                                AppTextField(
                                    value = settings.openAi.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(openAi = it.openAi.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_openai_base_url),
                                )
                            }

                            ImageGenBackend.XAI -> {
                                AppTextField(
                                    value = settings.xai.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(xai = it.xai.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_xai_base_url),
                                )
                            }

                            ImageGenBackend.DOUBAO -> {
                                AppTextField(
                                    value = settings.doubao.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(doubao = it.doubao.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_doubao_base_url),
                                )
                            }

                            ImageGenBackend.QWEN -> {
                                val regions = listOf(AiSpeechRegion.BEIJING, AiSpeechRegion.SINGAPORE)
                                val regionLabels = listOf(
                                    stringResource(ImplRes.string.imagegen_qwen_region_beijing),
                                    stringResource(ImplRes.string.imagegen_qwen_region_singapore),
                                )
                                AppDropdownPreference(
                                    title = stringResource(ImplRes.string.imagegen_qwen_region),
                                    items = regionLabels,
                                    selectedIndex = regions.indexOf(settings.qwen.region).coerceAtLeast(0),
                                    onSelectedIndexChange = { index ->
                                        val region = regions.getOrElse(index) { AiSpeechRegion.BEIJING }
                                        onEditSettings { it.copy(qwen = it.qwen.copy(region = region)) }
                                    },
                                )
                                AppTextField(
                                    value = settings.qwen.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(qwen = it.qwen.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_qwen_base_url),
                                )
                            }

                            ImageGenBackend.SILICONFLOW -> {
                                AppTextField(
                                    value = settings.siliconFlow.baseUrl,
                                    onValueChange = { value -> onEditSettings { it.copy(siliconFlow = it.siliconFlow.copy(baseUrl = value)) } },
                                    label = stringResource(ImplRes.string.imagegen_field_siliconflow_base_url),
                                )
                            }
                        }
                        AppPasswordField(
                            value = currentApiKey,
                            onValueChange = { value -> onEditApiKey(backend, value) },
                            label = stringResource(ImplRes.string.imagegen_field_api_key),
                            enabled = !feedback.saving && !feedback.testing,
                        )
                    }
                    if (backend == ImageGenBackend.OPENAI_COMPATIBLE && !usingLinkedProvider) {
                        AppTextField(
                            value = settings.openAi.quality,
                            onValueChange = { value -> onEditSettings { it.copy(openAi = it.openAi.copy(quality = value)) } },
                            label = stringResource(ImplRes.string.imagegen_field_openai_quality),
                            placeholder = "auto",
                        )
                    }
                }
            }
        }
        item(key = "imagegen-defaults-heading") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_defaults)
        }
        item(key = "imagegen-defaults") {
            AppCard {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            title = stringResource(ImplRes.string.imagegen_default_aspect_ratio),
                            items = ImageGenAspectRatio.entries.map { ratioLabel(it) },
                            selectedIndex = ImageGenAspectRatio.entries.indexOf(settings.defaultAspectRatio).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                ImageGenAspectRatio.entries.getOrNull(index)?.let(onSelectAspectRatio)
                            },
                        )
                    }
                    if (capability.supportedResolutions.size > 1) {
                        item {
                            AppDropdownPreference(
                                title = stringResource(
                                    if (capability.resolutionIsQualityTier) ImplRes.string.imagegen_default_quality_tier
                                    else ImplRes.string.imagegen_default_resolution,
                                ),
                                items = resolutionLabels,
                                selectedIndex = capability.supportedResolutions.indexOf(effectiveResolution).coerceAtLeast(0),
                                onSelectedIndexChange = { index ->
                                    capability.supportedResolutions.getOrNull(index)?.let(onSelectResolution)
                                },
                            )
                        }
                    } else {
                        item {
                            AppArrowPreference(
                                title = stringResource(ImplRes.string.imagegen_default_resolution),
                                summary = resolutionLabels.firstOrNull().orEmpty(),
                                enabled = false,
                            )
                        }
                    }
                    if (backend == ImageGenBackend.DOUBAO) {
                        item {
                            AppSwitchPreference(
                                title = stringResource(ImplRes.string.imagegen_doubao_watermark_title),
                                summary = stringResource(ImplRes.string.imagegen_doubao_watermark_summary),
                                checked = settings.doubao.watermark,
                                onCheckedChange = { checked -> onEditSettings { it.copy(doubao = it.doubao.copy(watermark = checked)) } },
                            )
                        }
                    }
                    if (backend == ImageGenBackend.QWEN) {
                        item {
                            AppSwitchPreference(
                                title = stringResource(ImplRes.string.imagegen_qwen_prompt_extend_title),
                                summary = stringResource(ImplRes.string.imagegen_qwen_prompt_extend_summary),
                                checked = settings.qwen.promptExtend,
                                onCheckedChange = { checked -> onEditSettings { it.copy(qwen = it.qwen.copy(promptExtend = checked)) } },
                            )
                        }
                        item {
                            AppSwitchPreference(
                                title = stringResource(ImplRes.string.imagegen_qwen_watermark_title),
                                checked = settings.qwen.watermark,
                                onCheckedChange = { checked -> onEditSettings { it.copy(qwen = it.qwen.copy(watermark = checked)) } },
                            )
                        }
                    }
                }
            }
        }
        item(key = "imagegen-feedback") {
            ImageGenFeedbackBlock(feedback = feedback)
        }
        item(key = "imagegen-actions") {
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppButton(
                    text = stringResource(if (feedback.testing) ImplRes.string.imagegen_action_testing else ImplRes.string.imagegen_action_test),
                    onClick = onTest,
                    enabled = !feedback.testing && !feedback.saving,
                    modifier = Modifier.weight(1f),
                )
                AppButton(
                    text = stringResource(if (feedback.saving) ImplRes.string.imagegen_action_saving else ImplRes.string.imagegen_action_save_config),
                    onClick = onSave,
                    enabled = !feedback.saving && !feedback.testing,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "imagegen-gallery-heading") {
            SectionHeading(titleResId = ImplRes.string.imagegen_section_local_images)
        }
        item(key = "imagegen-gallery") {
            AppCard {
                AppArrowPreference(
                    title = stringResource(ImplRes.string.imagegen_open_gallery),
                    summary = if (gallerySummary.count > 0) {
                        stringResource(ImplRes.string.imagegen_gallery_summary_count, gallerySummary.count, formatImageStorageSize(gallerySummary.totalBytes))
                    } else {
                        stringResource(ImplRes.string.imagegen_gallery_summary_empty)
                    },
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_photo) },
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
 * 保存与试画反馈区域，展示成功提示、错误提示与试画预览。
 *
 * @param feedback 反馈状态
 * @author Joker.X
 */
@Composable
private fun ImageGenFeedbackBlock(feedback: ImageGenSettingsFeedback) {
    val error = feedback.errorMessage
    val status = feedback.statusMessage
    val previewRecord = feedback.previewRecord
    if (error.isNullOrBlank() && status.isNullOrBlank() && previewRecord == null) return
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        if (!error.isNullOrBlank()) {
            AppText(text = error, level = AppTextLevel.CAPTION, color = AppColors.error)
        }
        if (!status.isNullOrBlank()) {
            AppText(text = status, level = AppTextLevel.CAPTION, color = AppColors.primary)
        }
        if (previewRecord != null) {
            TestPreviewCard(previewRecord)
        }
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
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppRow(
            modifier = Modifier.clickable {
                CommonNavigator.toImageViewer(images = listOf(record.filePath))
            },
            horizontalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            GeneratedImageTile(
                filePath = record.filePath,
                modifier = Modifier.fillMaxWidth(0.35f).aspectRatio(1f),
                onClick = { CommonNavigator.toImageViewer(images = listOf(record.filePath)) },
            )
            AppColumn(modifier = Modifier.weight(1f)) {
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

@ScreenPreview
@Composable
private fun ImageGenSettingsScreenPreview() {
    AppTheme {
        ImageGenSettingsScreen(
            uiState = ImageGenSettingsUiState.Success,
            settings = ImageGenSettings(
                enabled = true,
                backend = ImageGenBackend.GEMINI,
                defaultAspectRatio = ImageGenAspectRatio.RATIO_16_9,
                defaultResolution = ImageGenResolution.R_2K,
            ),
            linkedProviders = mapOf(
                ImageGenBackend.GEMINI to listOf(
                    com.joker.defthand.feature.ai.api.repository.LinkedImageProviderOption(
                        id = "preview-gemini",
                        name = "Gemini 主力账号",
                        hasApiKey = true,
                        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
                    ),
                ),
            ),
            gallerySummary = ImageGenGallerySummary(count = 12, totalBytes = 24_000_000L),
            feedback = ImageGenSettingsFeedback(
                statusMessage = "试画成功（1024×1024）",
                previewRecord = GeneratedImageRecord(
                    id = "img_preview_trial",
                    filePath = com.joker.defthand.feature.ai.impl.component.PREVIEW_SCHEME + "blue-tall",
                    mimeType = "image/png",
                    width = 1024,
                    height = 1024,
                    prompt = "试画",
                    model = "gemini-nano-banana-2.1",
                ),
            ),
        )
    }
}

@ScreenPreviewDark
@Composable
private fun ImageGenSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        ImageGenSettingsScreen(
            uiState = ImageGenSettingsUiState.Success,
            settings = ImageGenSettings(
                enabled = true,
                backend = ImageGenBackend.QWEN,
                defaultResolution = ImageGenResolution.R_2K,
                qwen = com.joker.defthand.feature.ai.api.datastore.QwenImageConfig(promptExtend = true, watermark = false),
            ),
            credentials = ImageGenCredentials(qwenApiKey = "sk-preview-key"),
            feedback = ImageGenSettingsFeedback(errorMessage = "请先填写 API Key 或关联已有提供商"),
            gallerySummary = ImageGenGallerySummary(),
        )
    }
}