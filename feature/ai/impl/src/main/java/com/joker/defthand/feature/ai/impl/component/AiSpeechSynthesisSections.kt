package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechDefaults
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.AiSpeechEditDirection
import com.joker.defthand.core.resource.R as CoreRes
import androidx.compose.foundation.layout.Arrangement

/**
 * 播报服务商模型选择行。
 *
 * 主模型以开放字符串保存并以下拉预置展示，选择「自定义模型」时展示模型 ID 或资源 ID 输入，
 * 并按能力提供千问流式模型覆写与豆包子模型输入。选择预置模型时同步清空旧子模型/流式覆写并
 * 由目录迁移内置预置音色。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechTtsModelRow(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val resolved = AiSpeechModelCatalog.resolveTts(settings)
    if (!resolved.capabilities.supportsModelSelection) return
    val presets = AiSpeechModelCatalog.ttsPresets(settings.ttsProvider)
    val presetIndex = presets.indexOfFirst { it.id == resolved.modelId }
    val customExtra = (resolved.capabilities.supportsSubModel && settings.doubao.model.isNotBlank()) ||
        (resolved.capabilities.supportsStreamModelOverride && settings.qwen.streamModel.isNotBlank())
    var editingCustom by rememberSaveable(settings.ttsProvider) { mutableStateOf(false) }
    val custom = editingCustom || presetIndex < 0 || customExtra
    val storedPrimary = when (settings.ttsProvider) {
        AiTtsProvider.QWEN -> settings.qwen.model
        AiTtsProvider.DOUBAO -> settings.doubao.resourceId
        AiTtsProvider.GEMINI -> settings.gemini.model
        AiTtsProvider.MINIMAX -> settings.minimax.model
        AiTtsProvider.MIMO -> settings.mimoTts.model
        AiTtsProvider.OPENAI_COMPATIBLE -> settings.openaiTts.model
        AiTtsProvider.NONE, AiTtsProvider.SYSTEM, AiTtsProvider.DEEPSEEK -> ""
    }
    val items = presets.map { preset -> preset.name } +
        stringResource(AiImplRes.string.ai_speech_model_custom)
    val itemSummaries = presets.map { preset -> preset.summary } +
        stringResource(AiImplRes.string.ai_speech_model_custom_summary)
    val customLabel = stringResource(AiImplRes.string.ai_speech_model_custom)
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppCard {
            AiSpeechDropdown(
                titleRes = AiImplRes.string.ai_speech_model,
                iconRes = CoreRes.drawable.ic_tabler_brain,
                items = items,
                itemSummaries = itemSummaries,
                selectedIndex = if (custom) presets.size else presetIndex,
                summary = if (custom) {
                    stringResource(AiImplRes.string.ai_speech_model_custom_summary)
                } else {
                    presets.getOrNull(presetIndex)?.summary ?: resolved.modelId
                },
                onSelectedIndexChange = { index ->
                    val preset = presets.getOrNull(index)
                    editingCustom = preset == null
                    if (preset != null) {
                        onUpdateSettings { current ->
                            AiSpeechModelCatalog.applyTtsModel(
                                settings = current,
                                modelId = preset.id,
                                streamModelId = "",
                                subModelId = "",
                            )
                        }
                    } else if (!custom) {
                        // 切到自定义时预填当前生效主模型，并清空旧的实时/子模型覆写。
                        onUpdateSettings { current ->
                            AiSpeechModelCatalog.applyTtsModel(
                                settings = current,
                                modelId = resolved.modelId,
                                streamModelId = "",
                                subModelId = "",
                            )
                        }
                    }
                },
            )
        }
        AppExpandableGroupContent(expanded = custom) {
            AiSpeechInputField(
                value = storedPrimary,
                onValueChange = { value ->
                    editingCustom = true
                    onUpdateSettings { current -> AiSpeechModelCatalog.applyTtsModel(current, value) }
                },
                labelRes = if (resolved.capabilities.usesResourceId) {
                    AiImplRes.string.ai_speech_resource_id
                } else {
                    AiImplRes.string.ai_speech_model_id
                },
                label = customLabel,
            )
            if (resolved.capabilities.supportsStreamModelOverride) {
                AiSpeechInputField(
                    value = settings.qwen.streamModel,
                    onValueChange = { value ->
                        onUpdateSettings { current -> current.copy(qwen = current.qwen.copy(streamModel = value)) }
                    },
                    labelRes = AiImplRes.string.ai_speech_qwen_stream_model,
                    label = AiSpeechModelCatalog.DEFAULT_QWEN_TTS_STREAM_MODEL,
                )
            }
            if (resolved.capabilities.supportsSubModel) {
                AiSpeechInputField(
                    value = settings.doubao.model,
                    onValueChange = { value ->
                        onUpdateSettings { current -> current.copy(doubao = current.doubao.copy(model = value)) }
                    },
                    labelRes = AiImplRes.string.ai_speech_doubao_sub_model,
                )
            }
        }
        val note = ttsModelNote(settings)
        if (note != null) AiSpeechNote(note)
    }
}

/**
 * 播报模型补充说明。
 *
 * @param settings 语音设置草稿
 * @return 说明文本；无需说明时为 null
 * @author Joker.X
 */
@Composable
private fun ttsModelNote(settings: AiSpeechSettings): String? = when (settings.ttsProvider) {
    AiTtsProvider.QWEN -> stringResource(AiImplRes.string.ai_speech_qwen_base_url_note)
    else -> null
}

/**
 * 语音播报服务选择卡片。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisServiceSection(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val providers = AiTtsProvider.entries
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppCard {
            AiSpeechDropdown(
                titleRes = AiImplRes.string.ai_speech_tts_provider,
                iconRes = AiImplRes.drawable.ic_tabler_server,
                items = ttsProviderItems(),
                selectedIndex = providers.indexOf(settings.ttsProvider),
                onSelectedIndexChange = { index ->
                    providers.getOrNull(index)?.let { provider ->
                        onUpdateSettings { it.copy(ttsProvider = provider) }
                    }
                },
            )
        }
        if (settings.ttsProvider != AiTtsProvider.NONE && settings.ttsProvider != AiTtsProvider.SYSTEM) {
            AiSpeechTtsModelRow(settings = settings, onUpdateSettings = onUpdateSettings)
        }
    }
}

/**
 * 语音播报连接分区。
 *
 * 系统引擎不需要凭据；云端服务商按各自协议展示地域、地址、密钥、AppId 与 DeepSeek 凭据复用说明。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param hasProviderDeepSeekKey 模型供应商中是否配置了可复用的 DeepSeek 凭据
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisConnectionSection(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    hasProviderDeepSeekKey: Boolean = false,
) {
    if (settings.ttsProvider == AiTtsProvider.NONE || settings.ttsProvider == AiTtsProvider.SYSTEM) return
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        when (settings.ttsProvider) {
            AiTtsProvider.QWEN -> {
                AppCard {
                    AiSpeechRegionPreference(
                        region = settings.qwen.region,
                        onRegionChange = { region ->
                            onUpdateSettings { it.copy(qwen = it.qwen.copy(region = region)) }
                        },
                    )
                }
                AiSpeechBaseUrlField(
                    value = settings.qwen.baseUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(qwen = it.qwen.copy(baseUrl = url)) } },
                    hint = stringResource(AiImplRes.string.ai_speech_qwen_base_url_hint),
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.QWEN_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
            }
            AiTtsProvider.DOUBAO -> {
                AiSpeechBaseUrlField(
                    value = settings.doubao.baseUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(doubao = it.doubao.copy(baseUrl = url)) } },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.DOUBAO_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
                AiSpeechDoubaoAuthFields(
                    settings = settings,
                    direction = AiSpeechEditDirection.SYNTHESIS,
                    onUpdateSettings = onUpdateSettings,
                )
            }
            AiTtsProvider.GEMINI -> {
                AiSpeechBaseUrlField(
                    value = settings.gemini.baseUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(gemini = it.gemini.copy(baseUrl = url)) } },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.GEMINI_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
            }
            AiTtsProvider.MINIMAX -> {
                AiSpeechBaseUrlField(
                    value = settings.minimax.baseUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(minimax = it.minimax.copy(baseUrl = url)) } },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.MINIMAX_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
            }
            AiTtsProvider.MIMO -> {
                AiSpeechBaseUrlField(
                    value = settings.mimoTts.baseUrl,
                    onValueChange = { url -> onUpdateSettings { it.copy(mimoTts = it.mimoTts.copy(baseUrl = url)) } },
                    hint = stringResource(AiImplRes.string.ai_speech_mimo_base_url_hint),
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.MIMO_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
                AiSpeechNote(stringResource(AiImplRes.string.ai_speech_mimo_url_note))
            }
            AiTtsProvider.DEEPSEEK -> {
                AiSpeechBaseUrlField(
                    value = settings.deepseekTts.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(deepseekTts = it.deepseekTts.copy(baseUrl = url)) }
                    },
                    hint = stringResource(AiImplRes.string.ai_speech_deepseek_url_hint),
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.DEEPSEEK_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
                AiSpeechNote(
                    stringResource(
                        if (hasProviderDeepSeekKey) {
                            AiImplRes.string.ai_speech_deepseek_key_present
                        } else {
                            AiImplRes.string.ai_speech_deepseek_tts_reuse_note
                        },
                    ),
                )
            }
            AiTtsProvider.OPENAI_COMPATIBLE -> {
                AiSpeechBaseUrlField(
                    value = settings.openaiTts.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(openaiTts = it.openaiTts.copy(baseUrl = url)) }
                    },
                    hint = stringResource(AiImplRes.string.ai_speech_openai_url_hint),
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.OPENAI_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                )
                AiSpeechNote(stringResource(AiImplRes.string.ai_speech_openai_tts_note))
            }
            AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> Unit
        }
    }
}

/**
 * 云端播报分区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSynthesisSectionsPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechSynthesisServiceSection(
                    settings = PreviewCloudSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
            item {
                AiSpeechSynthesisConnectionSection(
                    settings = PreviewCloudSynthesisSettings,
                    credentials = PreviewSynthesisCredentials,
                    onUpdateSettings = {},
                    onUpdateCredential = { _, _ -> },
                )
            }
        }
    }
}

/**
 * 系统播报分区浅色/深色预览。
 *
 * 系统引擎保留语言、语速与音调控件，不展示云端模型与连接字段。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSystemSynthesisPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechSynthesisServiceSection(
                    settings = PreviewSystemSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
            item {
                AiSpeechSynthesisVoiceSection(
                    settings = PreviewSystemSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
        }
    }
}

/**
 * OpenAI 兼容播报分区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechOpenAiSynthesisPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechSynthesisServiceSection(
                    settings = PreviewOpenAiSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
            item {
                AiSpeechSynthesisConnectionSection(
                    settings = PreviewOpenAiSynthesisSettings,
                    credentials = PreviewOpenAiCredentials,
                    onUpdateSettings = {},
                    onUpdateCredential = { _, _ -> },
                )
            }
            item {
                AiSpeechSynthesisVoiceSection(
                    settings = PreviewOpenAiSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
        }
    }
}

/** 云端播报预览设置。 */
private val PreviewCloudSynthesisSettings = AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN)

/** 系统播报预览设置。 */
private val PreviewSystemSynthesisSettings = AiSpeechSettings(ttsProvider = AiTtsProvider.SYSTEM)

/** OpenAI 兼容播报预览设置。 */
private val PreviewOpenAiSynthesisSettings = AiSpeechSettings(
    ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE,
    openaiTts = com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig(instructions = "语速稍慢，语气温和自然。"),
)

/** 播报凭据预览数据。 */
private val PreviewSynthesisCredentials = AiSpeechCredentials(qwenTts = PreviewSynthesisSecret)

/** OpenAI 兼容凭据预览数据。 */
private val PreviewOpenAiCredentials = AiSpeechCredentials(openaiTts = PreviewSynthesisSecret)

/** 预览用密钥。 */
private const val PreviewSynthesisSecret = "sk-preview-key"
