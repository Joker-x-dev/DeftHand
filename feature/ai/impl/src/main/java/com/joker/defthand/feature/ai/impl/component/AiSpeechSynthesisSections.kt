package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiGeminiTtsModel
import com.joker.defthand.feature.ai.api.datastore.AiMiniMaxTtsModel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音播报服务选择卡片。
 *
 * 服务商固定在云端时其协议模型是固定的，作为下拉摘要展示，不再单独占用说明行。
 * 区块标题由页面提供，卡片只承载设置行。
 *
 * @param settings 语音设置
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisServiceSection(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    val providers = AiTtsProvider.entries
    AppCard {
        AiSpeechDropdown(
            titleRes = AiImplRes.string.ai_speech_tts_provider,
            iconRes = AiImplRes.drawable.ic_tabler_server,
            items = ttsProviderItems(),
            selectedIndex = providers.indexOf(settings.ttsProvider),
            summary = ttsModelSummary(settings.ttsProvider),
            onSelectedIndexChange = { index ->
                providers.getOrNull(index)?.let { provider ->
                    onUpdateSettings { it.copy(ttsProvider = provider) }
                }
            },
        )
    }
}

/**
 * 语音播报连接分区。
 *
 * 服务商决定需要哪些连接字段：系统引擎不需要凭据，云端服务商按各自协议展示地域、地址、
 * 模型与密钥。下拉属于设置行收在页面卡片内，地址与密钥使用自带底色的输入卡片。
 *
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisConnectionSection(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onClearCredential: (AiSpeechCredentialField) -> Unit,
) {
    // 系统引擎与关闭状态没有连接参数，整段不展示，避免出现只有标题的空分区。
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
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(qwen = it.qwen.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.QWEN_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
            }
            AiTtsProvider.DOUBAO -> {
                AiSpeechBaseUrlField(
                    value = settings.doubao.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(doubao = it.doubao.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.DOUBAO_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
                AiSpeechDoubaoAuthFields(settings = settings, onUpdateSettings = onUpdateSettings)
            }
            AiTtsProvider.GEMINI -> {
                AiSpeechBaseUrlField(
                    value = settings.gemini.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(gemini = it.gemini.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.GEMINI_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
                AppCard {
                    val models = AiGeminiTtsModel.entries
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_model,
                        iconRes = CoreRes.drawable.ic_tabler_brain,
                        items = models.map { model -> stringResource(model.labelRes()) },
                        selectedIndex = models.indexOf(settings.gemini.model),
                        onSelectedIndexChange = { index ->
                            models.getOrNull(index)?.let { model ->
                                onUpdateSettings { it.copy(gemini = it.gemini.copy(model = model)) }
                            }
                        },
                    )
                }
            }
            AiTtsProvider.MINIMAX -> {
                AiSpeechBaseUrlField(
                    value = settings.minimax.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(minimax = it.minimax.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.MINIMAX_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
                AppCard {
                    val models = AiMiniMaxTtsModel.entries
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_model,
                        iconRes = CoreRes.drawable.ic_tabler_brain,
                        items = models.map { model -> stringResource(model.labelRes()) },
                        selectedIndex = models.indexOf(settings.minimax.model),
                        onSelectedIndexChange = { index ->
                            models.getOrNull(index)?.let { model ->
                                onUpdateSettings { it.copy(minimax = it.minimax.copy(model = model)) }
                            }
                        },
                    )
                }
            }
            AiTtsProvider.MIMO -> {
                AiSpeechBaseUrlField(
                    value = settings.mimo.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(mimo = it.mimo.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.MIMO_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
            }
            AiTtsProvider.DEEPSEEK -> {
                AiSpeechBaseUrlField(
                    value = settings.deepseek.baseUrl,
                    onValueChange = { url ->
                        onUpdateSettings { it.copy(deepseek = it.deepseek.copy(baseUrl = url)) }
                    },
                )
                AiSpeechSecretField(
                    field = AiSpeechCredentialField.DEEPSEEK_TTS,
                    credentials = credentials,
                    onValueChange = onUpdateCredential,
                    onClear = onClearCredential,
                )
            }
            AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> Unit
        }
    }
}

/**
 * 语音播报声音分区。
 *
 * 系统引擎暴露语言、语速与音调；云端服务商暴露各自的音色、模型风格与语速参数。
 * 音色与风格使用输入卡片，选择与开关收在页面卡片内；风格上限由输入卡片的字数统计表达。
 *
 * @param settings 语音设置
 * @param onUpdateSettings 设置变化回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisVoiceSection(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        when (settings.ttsProvider) {
            AiTtsProvider.NONE -> Unit
            AiTtsProvider.SYSTEM -> {
                AppCard {
                    AppListGroup {
                        item {
                            val languages = AiSpeechLanguage.entries
                            AiSpeechDropdown(
                                titleRes = AiImplRes.string.ai_speech_synthesis_language,
                                iconRes = AiImplRes.drawable.ic_tabler_language,
                                items = languages.map { language -> stringResource(language.labelRes()) },
                                selectedIndex = languages.indexOf(settings.synthesisLanguage),
                                onSelectedIndexChange = { index ->
                                    languages.getOrNull(index)?.let { language ->
                                        onUpdateSettings { it.copy(synthesisLanguage = language) }
                                    }
                                },
                            )
                        }
                        item {
                            AppSliderPreference(
                                value = settings.speechRate,
                                onValueChange = { rate -> onUpdateSettings { it.copy(speechRate = rate) } },
                                title = stringResource(AiImplRes.string.ai_speech_rate),
                                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_gauge) },
                                valueText = stringResource(
                                    AiImplRes.string.ai_speech_value_format,
                                    settings.speechRate,
                                ),
                                valueRange = AiSpeechSettings.MIN_RATE..AiSpeechSettings.MAX_RATE,
                            )
                        }
                        item {
                            AppSliderPreference(
                                value = settings.pitch,
                                onValueChange = { pitch -> onUpdateSettings { it.copy(pitch = pitch) } },
                                title = stringResource(AiImplRes.string.ai_speech_pitch),
                                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_music) },
                                valueText = stringResource(
                                    AiImplRes.string.ai_speech_value_format,
                                    settings.pitch,
                                ),
                                valueRange = AiSpeechSettings.MIN_PITCH..AiSpeechSettings.MAX_PITCH,
                            )
                        }
                    }
                }
            }
            AiTtsProvider.QWEN -> AiSpeechInputField(
                value = settings.qwen.voice,
                onValueChange = { voice -> onUpdateSettings { it.copy(qwen = it.qwen.copy(voice = voice)) } },
                labelRes = AiImplRes.string.ai_speech_voice,
            )
            AiTtsProvider.DOUBAO -> AiSpeechInputField(
                value = settings.doubao.voice,
                onValueChange = { voice -> onUpdateSettings { it.copy(doubao = it.doubao.copy(voice = voice)) } },
                labelRes = AiImplRes.string.ai_speech_voice,
            )
            AiTtsProvider.GEMINI -> {
                AiSpeechInputField(
                    value = settings.gemini.voice,
                    onValueChange = { voice -> onUpdateSettings { it.copy(gemini = it.gemini.copy(voice = voice)) } },
                    labelRes = AiImplRes.string.ai_speech_voice,
                )
                AiSpeechInputField(
                    value = settings.gemini.style,
                    onValueChange = { style -> onUpdateSettings { it.copy(gemini = it.gemini.copy(style = style)) } },
                    labelRes = AiImplRes.string.ai_speech_style,
                    singleLine = false,
                    maxCount = AiSpeechSettings.MAX_STYLE_LENGTH,
                    showCount = true,
                )
            }
            AiTtsProvider.MINIMAX -> {
                AiSpeechInputField(
                    value = settings.minimax.voice,
                    onValueChange = { voice -> onUpdateSettings { it.copy(minimax = it.minimax.copy(voice = voice)) } },
                    labelRes = AiImplRes.string.ai_speech_voice,
                )
                AppCard {
                    val speeds = MINIMAX_SPEEDS.plus(settings.minimax.speed).distinct().sorted()
                    AiSpeechDropdown(
                        titleRes = AiImplRes.string.ai_speech_speed,
                        iconRes = CoreRes.drawable.ic_tabler_gauge,
                        items = speeds.map { speed -> stringResource(AiImplRes.string.ai_speech_speed_format, speed) },
                        selectedIndex = speeds.indexOf(settings.minimax.speed),
                        onSelectedIndexChange = { index ->
                            speeds.getOrNull(index)?.let { speed ->
                                onUpdateSettings { it.copy(minimax = it.minimax.copy(speed = speed)) }
                            }
                        },
                    )
                }
            }
            AiTtsProvider.MIMO -> {
                AiSpeechInputField(
                    value = settings.mimo.voice,
                    onValueChange = { voice -> onUpdateSettings { it.copy(mimo = it.mimo.copy(voice = voice)) } },
                    labelRes = AiImplRes.string.ai_speech_voice,
                )
                AiSpeechInputField(
                    value = settings.mimo.style,
                    onValueChange = { style -> onUpdateSettings { it.copy(mimo = it.mimo.copy(style = style)) } },
                    labelRes = AiImplRes.string.ai_speech_style,
                    singleLine = false,
                    maxCount = AiSpeechSettings.MAX_STYLE_LENGTH,
                    showCount = true,
                )
            }
            AiTtsProvider.DEEPSEEK -> {
                AiSpeechInputField(
                    value = settings.deepseek.voice,
                    onValueChange = { voice ->
                        onUpdateSettings { it.copy(deepseek = it.deepseek.copy(voice = voice)) }
                    },
                    labelRes = AiImplRes.string.ai_speech_voice,
                )
                AppCard {
                    AppSwitchPreference(
                        title = stringResource(AiImplRes.string.ai_speech_filter_markdown),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_typography) },
                        checked = settings.deepseek.filterMarkdown,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(deepseek = it.deepseek.copy(filterMarkdown = enabled)) }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 播报服务商固定使用的协议模型。
 *
 * @param provider 当前播报服务商
 * @return 模型说明；千问之外的模型由服务商自己的模型下拉展示，返回 null
 * @author Joker.X
 */
@Composable
private fun ttsModelSummary(provider: AiTtsProvider): String? = when (provider) {
    AiTtsProvider.QWEN -> stringResource(AiImplRes.string.ai_speech_tts_model_qwen)
    else -> null
}

/** MiniMax 可选语速。 */
private val MINIMAX_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/**
 * 云端播报分区浅色/深色预览。
 *
 * 服务商选用千问，依次展示服务选择、连接凭据与音色三个分区。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSynthesisSectionsPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_synthesis_service,
                    topSpacing = 0.dp,
                )
            }
            item {
                AiSpeechSynthesisServiceSection(
                    settings = PreviewCloudSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
            item {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_connection)
            }
            item {
                AiSpeechSynthesisConnectionSection(
                    settings = PreviewCloudSynthesisSettings,
                    credentials = PreviewSynthesisCredentials,
                    onUpdateSettings = {},
                    onUpdateCredential = { _, _ -> },
                    onClearCredential = {},
                )
            }
            item {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_voice)
            }
            item {
                AiSpeechSynthesisVoiceSection(
                    settings = PreviewCloudSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
        }
    }
}

/**
 * 系统播报分区浅色/深色预览。
 *
 * 系统引擎在声音分区暴露语言、语速与音调滑块。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechSystemSynthesisPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                SectionHeading(
                    titleResId = AiImplRes.string.ai_speech_section_synthesis_service,
                    topSpacing = 0.dp,
                )
            }
            item {
                AiSpeechSynthesisServiceSection(
                    settings = PreviewSystemSynthesisSettings,
                    onUpdateSettings = {},
                )
            }
            item {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_voice)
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

/** 云端播报预览设置。 */
private val PreviewCloudSynthesisSettings = AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN)

/** 系统播报预览设置。 */
private val PreviewSystemSynthesisSettings = AiSpeechSettings(ttsProvider = AiTtsProvider.SYSTEM)

/** 播报凭据预览数据。 */
private val PreviewSynthesisCredentials = AiSpeechCredentials(qwenTts = PreviewSynthesisSecret)

/** 预览用密钥。 */
private const val PreviewSynthesisSecret = "sk-preview-key"
