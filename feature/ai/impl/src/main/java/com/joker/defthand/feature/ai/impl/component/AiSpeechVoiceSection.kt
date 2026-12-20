package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechLanguage
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiSpeechVoiceCatalog
import com.joker.defthand.feature.ai.api.datastore.AiTtsCapabilities
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 语音播报的音色与朗读参数分区。
 *
 * 音色先按当前模型所属分组展示预置目录（可读名称与特点），并始终提供「自定义音色」输入兜底；
 * 保存值不在目录中时自动归入自定义。支持账号音色的服务商提供在线拉取入口。
 * 语速、朗读风格、朗读指令与 Markdown 过滤按模型能力声明显隐；系统 TTS 保留语言、语速与音调控件。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层的回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechSynthesisVoiceSection(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onOpenAccountVoices: () -> Unit = {},
) {
    if (settings.ttsProvider == AiTtsProvider.NONE) return
    if (settings.ttsProvider == AiTtsProvider.SYSTEM) {
        AiSpeechSystemVoiceControls(settings, onUpdateSettings)
        return
    }
    val resolved = AiSpeechModelCatalog.resolveTts(settings)
    val voice = AiSpeechModelCatalog.voiceFor(settings, settings.ttsProvider)
    val presets = AiSpeechVoiceCatalog.presetsForGroup(resolved.voiceGroup)
    val presetIndex = presets.indexOfFirst { it.id == voice }
    var editingCustom by rememberSaveable(settings.ttsProvider, resolved.voiceGroup) { mutableStateOf(false) }
    // 保存值不在当前分组目录中（自定义 ID、账号音色或旧值）时自动使用自定义输入。
    val custom = presets.isEmpty() || editingCustom || presetIndex < 0

    val hasSelector = presets.isNotEmpty() || resolved.capabilities.supportsAccountVoices
    AppColumn {
        if (hasSelector) {
            AppFormGroup {
                if (presets.isNotEmpty()) {
                    item {
                        val customLabel = stringResource(AiImplRes.string.ai_speech_voice_custom)
                        AiSpeechDropdown(
                            titleRes = AiImplRes.string.ai_speech_voice,
                            iconRes = AiImplRes.drawable.ic_tabler_music,
                            items = presets.map { preset ->
                                if (preset.summary.isBlank()) preset.name else cfgCaption(preset.name, preset.summary)
                            } + customLabel,
                            selectedIndex = if (custom) presets.size else presetIndex,
                            summary = presets.firstOrNull { it.id == voice }?.name
                                ?: stringResource(AiImplRes.string.ai_speech_voice_custom),
                            onSelectedIndexChange = { index ->
                                val preset = presets.getOrNull(index)
                                editingCustom = preset == null
                                // 切换自定义时保留当前值以便微调；选择预置时写入真实音色 ID。
                                if (preset != null) {
                                    onUpdateSettings { current ->
                                        AiSpeechModelCatalog.withVoice(current, settings.ttsProvider, preset.id)
                                    }
                                }
                            },
                        )
                    }
                }
                if (resolved.capabilities.supportsAccountVoices) {
                    item {
                        AppArrowPreference(
                            enabled = LocalSpeechForm.current.enabled,
                            title = stringResource(AiImplRes.string.ai_speech_account_voices_action),
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_refresh) },
                            onClick = onOpenAccountVoices,
                        )
                    }
                }
            }
        }
        AppExpandableGroupContent(expanded = custom) {
            AppColumn(modifier = if (hasSelector) Modifier.padding(top = SpaceVerticalMedium) else Modifier) {
                AiSpeechInputField(
                    value = voice,
                    onValueChange = { value ->
                        editingCustom = true
                        onUpdateSettings { current ->
                            AiSpeechModelCatalog.withVoice(current, settings.ttsProvider, value)
                        }
                    },
                    field = SpeechField.Voice,
                    required = true,
                    labelRes = AiImplRes.string.ai_speech_voice_id,
                    label = stringResource(AiImplRes.string.ai_speech_voice_custom),
                )
            }
        }
        AiSpeechTtsVoiceParameters(settings, onUpdateSettings, resolved.capabilities)
    }
}

/**
 * 把名称与补充说明合并为下拉项文本。
 *
 * @param name 名称
 * @param summary 说明
 * @return 展示文本
 */
private fun cfgCaption(name: String, summary: String): String = name + " · " + summary

/**
 * 系统 TTS 保留的语言、语速与音调控件。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechSystemVoiceControls(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
) {
    AppFormGroup {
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
                enabled = LocalSpeechForm.current.enabled,
                value = settings.speechRate,
                onValueChange = { rate -> onUpdateSettings { it.copy(speechRate = rate) } },
                title = stringResource(AiImplRes.string.ai_speech_rate),
                startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_gauge) },
                valueText = stringResource(AiImplRes.string.ai_speech_value_format, settings.speechRate),
                valueRange = AiSpeechSettings.MIN_RATE..AiSpeechSettings.MAX_RATE,
            )
        }
        item {
            AppSliderPreference(
                enabled = LocalSpeechForm.current.enabled,
                value = settings.pitch,
                onValueChange = { pitch -> onUpdateSettings { it.copy(pitch = pitch) } },
                title = stringResource(AiImplRes.string.ai_speech_pitch),
                startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_music) },
                valueText = stringResource(AiImplRes.string.ai_speech_value_format, settings.pitch),
                valueRange = AiSpeechSettings.MIN_PITCH..AiSpeechSettings.MAX_PITCH,
            )
        }
    }
}

/**
 * 按模型能力展示云端播报的朗读参数。
 *
 * @param settings 语音设置草稿
 * @param onUpdateSettings 设置草稿变化回调
 * @param caps 当前模型能力
 * @author Joker.X
 */
@Composable
private fun AiSpeechTtsVoiceParameters(
    settings: AiSpeechSettings,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    caps: AiTtsCapabilities,
) {
    val provider = settings.ttsProvider
    val hasParameters = provider == AiTtsProvider.MINIMAX ||
        (provider == AiTtsProvider.OPENAI_COMPATIBLE && (caps.supportsSpeed || caps.supportsStyle)) ||
        ((provider == AiTtsProvider.GEMINI || provider == AiTtsProvider.MIMO) && caps.supportsStyle) ||
        (provider == AiTtsProvider.DEEPSEEK && caps.supportsFilterMarkdown)
    if (!hasParameters) return
    AppColumn(
        modifier = Modifier.padding(top = SpaceVerticalMedium),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        if (provider == AiTtsProvider.MINIMAX) {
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
        if (provider == AiTtsProvider.OPENAI_COMPATIBLE && caps.supportsSpeed) {
            AppCard {
                val speeds = OPENAI_SPEEDS.plus(settings.openaiTts.speed).distinct().sorted()
                AiSpeechDropdown(
                    titleRes = AiImplRes.string.ai_speech_speed,
                    iconRes = CoreRes.drawable.ic_tabler_gauge,
                    items = speeds.map { speed -> stringResource(AiImplRes.string.ai_speech_speed_format, speed) },
                    selectedIndex = speeds.indexOf(settings.openaiTts.speed),
                    onSelectedIndexChange = { index ->
                        speeds.getOrNull(index)?.let { speed ->
                            onUpdateSettings { it.copy(openaiTts = it.openaiTts.copy(speed = speed)) }
                        }
                    },
                )
            }
        }
        if (provider == AiTtsProvider.GEMINI && caps.supportsStyle) {
            AiSpeechInputField(
                value = settings.gemini.style,
                onValueChange = { style -> onUpdateSettings { it.copy(gemini = it.gemini.copy(style = style)) } },
                field = SpeechField.Style,
                labelRes = AiImplRes.string.ai_speech_style_optional,
                singleLine = false,
                maxCount = AiSpeechSettings.MAX_STYLE_LENGTH,
                showCount = true,
            )
        }
        if (provider == AiTtsProvider.MIMO && caps.supportsStyle) {
            AiSpeechInputField(
                value = settings.mimoTts.style,
                onValueChange = { style -> onUpdateSettings { it.copy(mimoTts = it.mimoTts.copy(style = style)) } },
                field = SpeechField.Style,
                labelRes = AiImplRes.string.ai_speech_style_optional,
                singleLine = false,
                maxCount = AiSpeechSettings.MAX_STYLE_LENGTH,
                showCount = true,
            )
        }
        if (provider == AiTtsProvider.OPENAI_COMPATIBLE && caps.supportsStyle) {
            AiSpeechInputField(
                value = settings.openaiTts.instructions,
                onValueChange = { value ->
                    onUpdateSettings { it.copy(openaiTts = it.openaiTts.copy(instructions = value)) }
                },
                field = SpeechField.Style,
                labelRes = AiImplRes.string.ai_speech_instructions_optional,
                singleLine = false,
                maxCount = AiSpeechSettings.MAX_STYLE_LENGTH,
                showCount = true,
            )
        }
        if (provider == AiTtsProvider.DEEPSEEK && caps.supportsFilterMarkdown) {
            AppCard {
                AppSwitchPreference(
                    enabled = LocalSpeechForm.current.enabled,
                    title = stringResource(AiImplRes.string.ai_speech_filter_markdown),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_typography) },
                    checked = settings.deepseekTts.filterMarkdown,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(deepseekTts = it.deepseekTts.copy(filterMarkdown = enabled)) }
                    },
                )
            }
        }
    }
}


/** MiniMax 可选语速。 */
private val MINIMAX_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** OpenAI 兼容可选语速。 */
private val OPENAI_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)

/**
 * 播报音色分区浅色/深色预览。
 *
 * 覆盖预置音色下拉、账号音色入口与朗读指令输入。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSpeechVoiceSectionPreview() {
    AppTheme {
        MiuixPageLazyColumn {
            item {
                AiSpeechSynthesisVoiceSection(
                    settings = AiSpeechSettings(
                        ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE,
                        openaiTts = PreviewOpenAiVoiceSettings,
                    ),
                    onUpdateSettings = {},
                )
            }
        }
    }
}

/** 预览用 OpenAI 兼容合成配置。 */
private val PreviewOpenAiVoiceSettings = AiOpenAiTtsConfig(
    voice = "alloy",
    instructions = "语速稍慢，语气温和自然。",
)
