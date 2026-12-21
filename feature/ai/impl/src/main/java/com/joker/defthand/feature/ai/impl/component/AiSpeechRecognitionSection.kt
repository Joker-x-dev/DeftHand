package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiMimoAsrLanguage
import com.joker.defthand.feature.ai.api.datastore.AiOpenAiAsrConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechRegion
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.state.AiSpeechEditDirection
import com.joker.defthand.feature.ai.impl.state.withDoubaoAuth

/**
 * 语音识别设置分区。
 *
 * 服务商、模型、连接字段、识别语言与识别偏好都由 [AiSpeechModelCatalog] 的能力解析驱动：
 * 流式服务商展示停顿自动发送及静音时长，整段上传服务商只保留纠错开关；千问使用独立语言代码，
 * MiMo 使用语言下拉，OpenAI 兼容使用独立可选语言；千问文件转写额外展示 OSS 临时存储入口。
 * 系统识别保留识别语言下拉，不受云端字段条件约束。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @param onOpenOss 打开 OSS 临时存储配置页的回调
 * @author Joker.X
 */
internal fun LazyListScope.speechRecognitionSection(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    hasProviderDeepSeekKey: Boolean = false,
    onOpenOss: () -> Unit = {},
) {
    val providers = AiAsrProvider.entries
    val languages = AiSpeechLanguage.entries
    val resolved = AiSpeechModelCatalog.resolveAsr(settings)
    val caps = resolved.capabilities
    animatedPageItem(key = "recognition-provider") {
        AppFormGroup {
            item {
                AppSwitchPreference(
                    enabled = LocalSpeechForm.current.enabled,
                    title = stringResource(AiImplRes.string.ai_speech_recognition_enabled),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_microphone) },
                    checked = settings.recognitionEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(recognitionEnabled = enabled) }
                    },
                )
            }
            item {
                AiSpeechDropdown(
                    titleRes = AiImplRes.string.ai_speech_asr_provider,
                    iconRes = AiImplRes.drawable.ic_tabler_server,
                    items = asrProviderItems(),
                    selectedIndex = providers.indexOf(settings.asrProvider),
                    enabled = settings.recognitionEnabled,
                    summary = asrModelSummary(settings, resolved.modelId, resolved.subModelId),
                    onSelectedIndexChange = { index ->
                        providers.getOrNull(index)?.let { provider ->
                            onUpdateSettings { it.copy(asrProvider = provider) }
                        }
                    },
                )
            }
            animatedFormItem("system-language", settings.asrProvider == AiAsrProvider.SYSTEM) {
                AiSpeechDropdown(
                    titleRes = AiImplRes.string.ai_speech_recognition_language,
                    iconRes = AiImplRes.drawable.ic_tabler_language,
                    items = languages.map { language -> stringResource(language.labelRes()) },
                    selectedIndex = languages.indexOf(settings.recognitionLanguage),
                    enabled = settings.recognitionEnabled,
                    onSelectedIndexChange = { index ->
                        languages.getOrNull(index)?.let { language ->
                            onUpdateSettings { it.copy(recognitionLanguage = language) }
                        }
                    },
                )
            }
        }
    }
    if (!settings.recognitionEnabled) return
    if (settings.asrProvider == AiAsrProvider.SYSTEM) return
    if (caps.supportsModelSelection) {
        animatedPageItem(key = "recognition-model") {
            AiSpeechAsrModelRow(settings = settings, onUpdateSettings = onUpdateSettings)
        }
    }
    animatedPageItem(key = "recognition-connection-${settings.asrProvider}") {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
            AiSpeechAsrConnectionSection(
                settings = settings,
                credentials = credentials,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
            )
        }
    }
    animatedPageItem(key = "recognition-preferences-${settings.asrProvider}") {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
            if (caps.supportsQwenLanguage) {
                AiSpeechInputField(
                    value = settings.language,
                    onValueChange = { value -> onUpdateSettings { it.copy(language = value) } },
                    labelRes = AiImplRes.string.ai_speech_language_title,
                    label = stringResource(AiImplRes.string.ai_speech_language_hint),
                )
            }
            if (caps.supportsMimoLanguage) {
                AppCard {
                    val options = AiMimoAsrLanguage.entries
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_mimo_language,
                        iconRes = AiImplRes.drawable.ic_tabler_language,
                        items = options.map { option -> stringResource(option.labelRes()) },
                        selectedIndex = options.indexOf(settings.mimoAsr.language),
                        onSelectedIndexChange = { index ->
                            options.getOrNull(index)?.let { language ->
                                onUpdateSettings { it.copy(mimoAsr = it.mimoAsr.copy(language = language)) }
                            }
                        },
                    )
                }
            }
            if (caps.supportsOpenAiLanguage) {
                AiSpeechInputField(
                    value = settings.openaiAsr.language,
                    onValueChange = { value -> onUpdateSettings { it.copy(openaiAsr = it.openaiAsr.copy(language = value)) } },
                    labelRes = AiImplRes.string.ai_speech_language_title,
                    label = stringResource(AiImplRes.string.ai_speech_language_hint),
                )
            }
            AiSpeechRecognitionBehaviorSection(
                settings = settings,
                streaming = caps.streaming,
                supportsPauseAutoSend = caps.supportsPauseAutoSend,
                onUpdateSettings = onUpdateSettings,
            )
        }
    }
    if (caps.requiresOss) {
        animatedPageItem(key = "recognition-oss") {
            AppCard {
                AppArrowPreference(
                    enabled = LocalSpeechForm.current.enabled,
                    title = formFieldTitle(stringResource(AiImplRes.string.ai_speech_oss_title), required = true),
                    summary = LocalSpeechForm.current.errors[SpeechField.Oss]?.message()
                        ?: settings.oss.bucket.ifBlank { stringResource(AiImplRes.string.ai_speech_oss_not_configured) },
                    startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_cloud_upload) },
                    summaryColor = if (SpeechField.Oss in LocalSpeechForm.current.errors) AppColors.error else null,
                    onClick = onOpenOss,
                )
            }
        }
    }
}

/**
 * 识别模型选择行。
 *
 * 支持模型选择的服务商以下拉预置展示主模型或资源标识，并始终提供自定义输入；豆包额外提供
 * 子模型名输入，千问三种识别模式分别保存实时、短音频与文件模型，互不覆盖。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechAsrModelRow(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val resolved = AiSpeechModelCatalog.resolveAsr(settings)
    val presets = AiSpeechModelCatalog.asrPresets(settings.asrProvider)
    val presetIndex = presets.indexOfFirst { it.id == resolved.modelId }
    val hasCustomSubModel = resolved.capabilities.supportsSubModel &&
        settings.doubaoAsr.model.trim().let { it.isNotEmpty() && it != resolved.subModelId }
    var editingCustom by rememberSaveable(settings.asrProvider) { mutableStateOf(false) }
    val custom = editingCustom || presetIndex < 0 || hasCustomSubModel
    val storedPrimary = when (settings.asrProvider) {
        AiAsrProvider.QWEN_REALTIME -> settings.qwenAsr.model
        AiAsrProvider.QWEN_FLASH -> settings.qwenAsr.flashModel
        AiAsrProvider.QWEN_FILE -> settings.qwenAsr.fileModel
        AiAsrProvider.DOUBAO -> settings.doubaoAsr.resourceId
        AiAsrProvider.MIMO -> settings.mimoAsr.model
        AiAsrProvider.OPENAI_COMPATIBLE -> settings.openaiAsr.model
        AiAsrProvider.SYSTEM, AiAsrProvider.DEEPSEEK -> ""
    }
    val items = presets.map { preset -> preset.name } +
        stringResource(AiImplRes.string.ai_speech_model_custom)
    val itemSummaries = presets.map { preset -> preset.summary } + null
    AppColumn {
        AppCard {
            AiSpeechDropdown(
                titleRes = AiImplRes.string.ai_speech_model,
                iconRes = CoreRes.drawable.ic_tabler_brain,
                items = items,
                itemSummaries = itemSummaries,
                selectedIndex = if (custom) presets.size else presetIndex,
                summary = if (custom) null else presets.getOrNull(presetIndex)?.summary ?: resolved.modelId,
                onSelectedIndexChange = { index ->
                    val preset = presets.getOrNull(index)
                    editingCustom = preset == null
                    if (preset != null) {
                        onUpdateSettings { current ->
                            AiSpeechModelCatalog.applyAsrModel(current, preset.id, subModelId = "")
                        }
                    } else if (!custom) {
                        onUpdateSettings { current ->
                            AiSpeechModelCatalog.applyAsrModel(current, resolved.modelId)
                        }
                    }
                },
            )
        }
        AppExpandableGroupContent(expanded = custom) {
            AppColumn(
                modifier = Modifier.padding(top = SpaceVerticalMedium),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            ) {
                AiSpeechInputField(
                    value = storedPrimary,
                    onValueChange = { value ->
                        editingCustom = true
                        onUpdateSettings { current -> AiSpeechModelCatalog.applyAsrModel(current, value) }
                    },
                    field = SpeechField.Model,
                    required = settings.asrProvider == AiAsrProvider.MIMO || settings.asrProvider == AiAsrProvider.OPENAI_COMPATIBLE,
                    labelRes = if (resolved.capabilities.usesResourceId) {
                        AiImplRes.string.ai_speech_resource_id
                    } else {
                        AiImplRes.string.ai_speech_model_id
                    },
                )
                if (resolved.capabilities.supportsSubModel) {
                    AiSpeechInputField(
                        value = settings.doubaoAsr.model,
                        onValueChange = { value ->
                            onUpdateSettings { current -> current.copy(doubaoAsr = current.doubaoAsr.copy(model = value)) }
                        },
                        labelRes = AiImplRes.string.ai_speech_doubao_asr_model_name,
                        label = AiSpeechModelCatalog.DEFAULT_DOUBAO_ASR_MODEL_NAME,
                    )
                }
            }
        }
    }
}

/**
 * 识别服务连接字段。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @author Joker.X
 */
@Composable
private fun AiSpeechAsrConnectionSection(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    hasProviderDeepSeekKey: Boolean,
) {
    when (settings.asrProvider) {
        AiAsrProvider.QWEN_REALTIME, AiAsrProvider.QWEN_FLASH, AiAsrProvider.QWEN_FILE -> {
            AppCard {
                AiSpeechRegionPreference(
                    region = settings.qwenAsr.region,
                    onRegionChange = { region ->
                        onUpdateSettings { it.copy(qwenAsr = it.qwenAsr.copy(region = region)) }
                    },
                )
            }
            AiSpeechBaseUrlField(
                required = false,
                value = settings.qwenAsr.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(qwenAsr = it.qwenAsr.copy(baseUrl = url)) } },
                hint = stringResource(AiImplRes.string.ai_speech_qwen_base_url_hint),
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.QWEN_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
            )
        }
        AiAsrProvider.DOUBAO -> {
            AiSpeechBaseUrlField(
                value = settings.doubaoAsr.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(doubaoAsr = it.doubaoAsr.copy(baseUrl = url)) } },
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.DOUBAO_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
            )
            AiSpeechDoubaoAuthFields(
                settings = settings,
                direction = AiSpeechEditDirection.RECOGNITION,
                onUpdateSettings = onUpdateSettings,
            )
        }
        AiAsrProvider.MIMO -> {
            AiSpeechBaseUrlField(
                value = settings.mimoAsr.baseUrl,
                onValueChange = { url -> onUpdateSettings { it.copy(mimoAsr = it.mimoAsr.copy(baseUrl = url)) } },
                hint = stringResource(AiImplRes.string.ai_speech_mimo_base_url_hint),
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.MIMO_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
            )
        }
        AiAsrProvider.DEEPSEEK -> {
            AiSpeechBaseUrlField(
                value = settings.deepseekAsr.baseUrl,
                onValueChange = { url ->
                    onUpdateSettings { it.copy(deepseekAsr = it.deepseekAsr.copy(baseUrl = url)) }
                },
                hint = stringResource(AiImplRes.string.ai_speech_deepseek_url_hint),
            )
            AiSpeechSecretField(
                required = !hasProviderDeepSeekKey,
                field = AiSpeechCredentialField.DEEPSEEK_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
            )
        }
        AiAsrProvider.OPENAI_COMPATIBLE -> {
            AiSpeechBaseUrlField(
                value = settings.openaiAsr.baseUrl,
                onValueChange = { url ->
                    onUpdateSettings { it.copy(openaiAsr = it.openaiAsr.copy(baseUrl = url)) }
                },
                hint = stringResource(AiImplRes.string.ai_speech_openai_url_hint),
            )
            AiSpeechSecretField(
                field = AiSpeechCredentialField.OPENAI_ASR,
                credentials = credentials,
                onValueChange = onUpdateCredential,
            )
        }
        AiAsrProvider.SYSTEM -> Unit
    }
}

/**
 * 识别偏好：停顿自动发送、静音时长与智能纠错。
 *
 * 停顿自动发送只对声明支持的服务商展示；静音时长选项只在流式服务商展示，并保留关闭选项，
 * 关闭后仅在用户点击完成或松手时发送。
 *
 * @param settings 语音设置草稿
 * @param streaming 是否为流式服务商
 * @param supportsPauseAutoSend 是否支持停顿自动发送
 * @param onUpdateSettings 设置草稿变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechRecognitionBehaviorSection(
    settings: AiSpeechSettings,
    streaming: Boolean,
    supportsPauseAutoSend: Boolean,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    AppFormGroup {
        if (supportsPauseAutoSend) {
            item {
                AppSwitchPreference(
                    enabled = LocalSpeechForm.current.enabled,
                    title = stringResource(AiImplRes.string.ai_speech_auto_send),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_clock) },
                    checked = settings.autoSendOnPause,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(autoSendOnPause = enabled) }
                    },
                )
            }
            animatedFormItem("silence", streaming && settings.autoSendOnPause) {
                AiSpeechSilencePreference(
                    settings = settings,
                    enabled = true,
                    onUpdateSettings = onUpdateSettings,
                )
            }
        }
        item {
            AppSwitchPreference(
                enabled = LocalSpeechForm.current.enabled,
                title = stringResource(AiImplRes.string.ai_speech_refine),
                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_typography) },
                summary = stringResource(AiImplRes.string.ai_speech_refine_summary),
                checked = settings.refineTranscript,
                onCheckedChange = { enabled ->
                    onUpdateSettings { it.copy(refineTranscript = enabled) }
                },
            )
        }
    }
}

/**
 * 识别模型下拉摘要。
 *
 * @param settings 语音设置草稿
 * @param modelId 当前生效主模型或资源标识
 * @param subModelId 当前子模型标识
 * @return 摘要文本；系统识别为 null
 * @author Joker.X
 */
@Composable
private fun asrModelSummary(settings: AiSpeechSettings, modelId: String, subModelId: String?): String? {
    return when (settings.asrProvider) {
        AiAsrProvider.SYSTEM -> null
        AiAsrProvider.DEEPSEEK -> stringResource(AiImplRes.string.ai_speech_provider_deepseek)
        else -> if (subModelId.isNullOrBlank()) modelId else modelId + " · " + subModelId
    }
}

/**
 * 地域选择。
 *
 * @param region 当前地域
 * @param onRegionChange 地域变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechRegionPreference(region: AiSpeechRegion, onRegionChange: (AiSpeechRegion) -> Unit) {
    val regions = AiSpeechRegion.entries
    AiSpeechDropdown(
        titleRes = AiImplRes.string.ai_speech_region,
        iconRes = AiImplRes.drawable.ic_tabler_world,
        items = regions.map { item -> stringResource(item.labelRes()) },
        selectedIndex = regions.indexOf(region),
        onSelectedIndexChange = { index ->
            regions.getOrNull(index)?.let(onRegionChange)
        },
    )
}

/**
 * 豆包旧版鉴权字段。
 *
 * 开关作为设置行收在页面卡片内，AppId 输入使用自带底色的输入卡片，旧版鉴权开启后才展示 AppId。
 * 字段读写跟随 [direction] 对应的豆包配置，识别与播报的旧版鉴权互不影响。
 *
 * @param settings 语音设置草稿
 * @param direction 当前设置页的编辑方向
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechDoubaoAuthFields(
    settings: AiSpeechSettings,
    direction: AiSpeechEditDirection,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val config = when (direction) {
        AiSpeechEditDirection.SYNTHESIS -> settings.doubao
        AiSpeechEditDirection.RECOGNITION -> settings.doubaoAsr
    }
    AppColumn {
        AppCard {
            AppSwitchPreference(
                enabled = LocalSpeechForm.current.enabled,
                title = stringResource(AiImplRes.string.ai_speech_legacy_auth),
                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_key) },
                summary = stringResource(AiImplRes.string.ai_speech_legacy_auth_summary),
                checked = config.legacyAuth,
                onCheckedChange = { enabled ->
                    onUpdateSettings { current -> current.withDoubaoAuth(direction) { it.copy(legacyAuth = enabled) } }
                },
            )
        }
        // 旧版鉴权开启后才需要 AppId，统一展开分组承担出现与收起动画。
        AppExpandableGroupContent(expanded = config.legacyAuth) {
            AppColumn(modifier = Modifier.padding(top = SpaceVerticalMedium)) {
                AiSpeechInputField(
                    value = config.appId,
                    onValueChange = { value ->
                        onUpdateSettings { current -> current.withDoubaoAuth(direction) { it.copy(appId = value) } }
                    },
                    field = SpeechField.AppId,
                    required = true,
                    labelRes = AiImplRes.string.ai_speech_app_id,
                )
            }
        }
    }
}

/**
 * 停顿时长选择。
 *
 * 已有自定义值也出现在选项中，避免切换服务商后下拉显示错位。
 *
 * @param settings 语音设置
 * @param enabled 是否可操作
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechSilencePreference(
    settings: AiSpeechSettings,
    enabled: Boolean,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val options = (AiSpeechSettings.AUTO_SEND_SILENCE_OPTIONS + settings.autoSendSilenceMs).distinct().sorted()
    AiSpeechDropdown(
        titleRes = AiImplRes.string.ai_speech_auto_send_delay,
        iconRes = AiImplRes.drawable.ic_tabler_clock,
        items = options.map { millis ->
            if (millis == 0) {
                stringResource(AiImplRes.string.ai_speech_auto_send_off)
            } else {
                stringResource(AiImplRes.string.ai_speech_silence_format, millis / 1000f)
            }
        },
        selectedIndex = options.indexOf(settings.autoSendSilenceMs),
        enabled = enabled,
        onSelectedIndexChange = { index ->
            options.getOrNull(index)?.let { millis ->
                onUpdateSettings { it.copy(autoSendSilenceMs = millis) }
            }
        },
    )
}

/**
 * 语音识别设置区浅色/深色预览。
 *
 * 展示开启识别并选用千问实时识别时的字段组合。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechRecognitionSectionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_recognition,
                    topSpacing = 0.dp,
                )
            }
            speechRecognitionSection(
                settings = PreviewSpeechSettings,
                credentials = PreviewSpeechCredentials,
                onUpdateSettings = {},
                onUpdateCredential = { _, _ -> },
            )
        }
    }
}

/**
 * 千问文件转写分区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechQwenFileRecognitionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_recognition,
                    topSpacing = 0.dp,
                )
            }
            speechRecognitionSection(
                settings = PreviewSpeechFileSettings,
                credentials = PreviewSpeechCredentials,
                onUpdateSettings = {},
                onUpdateCredential = { _, _ -> },
            )
        }
    }
}

/**
 * OpenAI 兼容识别分区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechOpenAiRecognitionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_recognition,
                    topSpacing = 0.dp,
                )
            }
            speechRecognitionSection(
                settings = PreviewSpeechOpenAiSettings,
                credentials = PreviewSpeechCredentials,
                onUpdateSettings = {},
                onUpdateCredential = { _, _ -> },
            )
        }
    }
}

/**
 * 豆包旧版鉴权识别分区浅色/深色预览。
 *
 * 覆盖识别方向开启旧版鉴权并填写 AppId 的完整字段。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechDoubaoRecognitionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_recognition,
                    topSpacing = 0.dp,
                )
            }
            speechRecognitionSection(
                settings = PreviewSpeechDoubaoLegacySettings,
                credentials = PreviewSpeechCredentials,
                onUpdateSettings = {},
                onUpdateCredential = { _, _ -> },
            )
        }
    }
}

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"

/** 识别设置预览数据。 */
private val PreviewSpeechSettings = AiSpeechSettings(
    recognitionEnabled = true,
    asrProvider = AiAsrProvider.QWEN_REALTIME,
)

/** 千问文件转写预览数据。 */
private val PreviewSpeechFileSettings = AiSpeechSettings(
    recognitionEnabled = true,
    asrProvider = AiAsrProvider.QWEN_FILE,
    oss = AiSpeechOssConfig(bucket = "defthand-recordings"),
)

/** OpenAI 兼容识别预览数据。 */
private val PreviewSpeechOpenAiSettings = AiSpeechSettings(
    recognitionEnabled = true,
    asrProvider = AiAsrProvider.OPENAI_COMPATIBLE,
    openaiAsr = AiOpenAiAsrConfig(language = "zh"),
)

/** 豆包识别旧版鉴权预览数据。 */
private val PreviewSpeechDoubaoLegacySettings = AiSpeechSettings(
    recognitionEnabled = true,
    asrProvider = AiAsrProvider.DOUBAO,
    doubaoAsr = AiDoubaoSpeechConfig(
        legacyAuth = true,
        appId = "preview-app-id",
        resourceId = "volc.bigasr.auc_turbo",
    ),
)

/** 识别凭据预览数据。 */
private val PreviewSpeechCredentials = AiSpeechCredentials(
    qwenAsr = PreviewSpeechSecret,
    doubaoAsr = PreviewSpeechSecret,
)
