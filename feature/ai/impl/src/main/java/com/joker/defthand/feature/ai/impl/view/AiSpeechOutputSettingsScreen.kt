package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechNote
import com.joker.defthand.feature.ai.impl.component.AiSpeechPreviewSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSaveSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisConnectionSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisServiceSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisVoiceSection
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechOutputSettingsViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 语音朗读设置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSpeechOutputSettingsRoute(
    viewModel: AiSpeechOutputSettingsViewModel = hiltViewModel(),
) {
    // 语音设置页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 页面设置草稿：播报服务商、连接参数、音色与朗读参数。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 页面凭据草稿。
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    // 试听状态与失败原因，用于按钮文案与错误提示。
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val previewFailure by viewModel.previewFailure.collectAsStateWithLifecycle()
    // 保存中标记。
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 最近一次保存结果。
    val saveOutcome by viewModel.saveOutcome.collectAsStateWithLifecycle()
    // 是否存在未保存修改。
    val hasPendingChanges by viewModel.hasPendingChanges.collectAsStateWithLifecycle()
    // 模型供应商中是否已有可复用的 DeepSeek 凭据。
    val hasProviderDeepSeekKey by viewModel.hasProviderDeepSeekKey.collectAsStateWithLifecycle()
    // 账号可用音色弹层展示状态。
    val showAccountVoices by viewModel.showAccountVoices.collectAsStateWithLifecycle()

    AiSpeechOutputSettingsScreen(
        uiState = uiState,
        settings = settings,
        credentials = credentials,
        previewState = previewState,
        previewFailure = previewFailure,
        saving = saving,
        saveOutcome = saveOutcome,
        hasPendingChanges = hasPendingChanges,
        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onOpenAccountVoices = viewModel::openAccountVoices,
        onPreview = viewModel::preview,
        onStopPreview = viewModel::stopPreview,
        onSave = viewModel::onSave,
    )
    AiSpeechAccountVoicesSheetHost(viewModel = viewModel, visible = showAccountVoices)
}

/**
 * 语音朗读设置页骨架。
 *
 * 只承载语音合成方向的配置，语音识别在同级的输入页配置；编辑只改页面草稿，点击保存后生效。
 *
 * @param uiState 页面阶段
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param saving 是否正在保存
 * @param saveOutcome 最近一次保存结果
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechOutputSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    settings: AiSpeechSettings = AiSpeechSettings(),
    credentials: AiSpeechCredentials = AiSpeechCredentials(),
    previewState: AiTtsPreviewState = AiTtsPreviewState.IDLE,
    previewFailure: AiSpeechFailure? = null,
    saving: Boolean = false,
    saveOutcome: AiSpeechSaveOutcome? = null,
    hasPendingChanges: Boolean = false,
    hasProviderDeepSeekKey: Boolean = false,
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onOpenAccountVoices: () -> Unit = {},
    onPreview: (String) -> Unit = {},
    onStopPreview: () -> Unit = {},
    onSave: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_speech_output_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            AiSpeechSettingsUiState.Loading -> PageLoading()
            AiSpeechSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiSpeechSettingsUiState.Success -> AiSpeechOutputSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                credentials = credentials,
                previewState = previewState,
                previewFailure = previewFailure,
                saving = saving,
                saveOutcome = saveOutcome,
                hasPendingChanges = hasPendingChanges,
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onOpenAccountVoices = onOpenAccountVoices,
                onPreview = onPreview,
                onStopPreview = onStopPreview,
                onSave = onSave,
            )
        }
    }
}

/**
 * 语音朗读设置页内容。
 *
 * 分区顺序与配置顺序一致：服务、连接、声音、试听、自动朗读与保存；
 * 播报关闭时不展示连接、声音与试听，系统播报不展示云端连接。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param saving 是否正在保存
 * @param saveOutcome 最近一次保存结果
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechOutputSettingsContent(
    contentPadding: PaddingValues,
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    previewState: AiTtsPreviewState,
    previewFailure: AiSpeechFailure?,
    saving: Boolean,
    saveOutcome: AiSpeechSaveOutcome?,
    hasPendingChanges: Boolean,
    hasProviderDeepSeekKey: Boolean,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onOpenAccountVoices: () -> Unit,
    onPreview: (String) -> Unit,
    onStopPreview: () -> Unit,
    onSave: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "speech-output-service-heading") {
            // 页面首个分组标题紧贴页面顶部。
            SectionHeading(
                titleResId = AiImplRes.string.ai_speech_section_synthesis_service,
                topSpacing = 0.dp,
            )
        }
        item(key = "speech-output-service") {
            AiSpeechSynthesisServiceSection(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
            )
        }
        if (settings.ttsProvider != AiTtsProvider.NONE) {
            // 系统引擎没有连接参数，不展示只有标题的空分区。
            if (settings.ttsProvider != AiTtsProvider.SYSTEM) {
                item(key = "speech-output-connection-heading") {
                    SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_connection)
                }
                item(key = "speech-output-connection") {
                    AiSpeechSynthesisConnectionSection(
                        settings = settings,
                        credentials = credentials,
                        onUpdateSettings = onUpdateSettings,
                        onUpdateCredential = onUpdateCredential,
                        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                    )
                }
            }
            item(key = "speech-output-voice-heading") {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_voice)
            }
            item(key = "speech-output-voice") {
                AiSpeechSynthesisVoiceSection(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenAccountVoices = onOpenAccountVoices,
                )
            }
            item(key = "speech-output-preview-heading") {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_preview)
            }
            item(key = "speech-output-preview") {
                AiSpeechPreviewSection(
                    previewState = previewState,
                    previewFailure = previewFailure,
                    onPreview = onPreview,
                    onStopPreview = onStopPreview,
                )
            }
            item(key = "speech-output-preview-note") {
                AiSpeechNote(stringResource(AiImplRes.string.ai_speech_action_note))
            }
        }
        item(key = "speech-output-assistant-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_speech_section_assistant)
        }
        item(key = "speech-output-assistant-card") {
            AppCard {
                // 播报关闭时自动朗读没有作用对象，直接禁用开关。
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_speech_auto_speak),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_volume) },
                    checked = settings.autoSpeak && settings.ttsProvider != AiTtsProvider.NONE,
                    enabled = settings.ttsProvider != AiTtsProvider.NONE,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSpeak = enabled) } },
                )
                // 聊天页自动朗读与助手浮窗自动朗读分开配置。
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_speech_chat_auto_speak),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_message_circle) },
                    checked = settings.chatAutoSpeak && settings.ttsProvider != AiTtsProvider.NONE,
                    enabled = settings.ttsProvider != AiTtsProvider.NONE,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(chatAutoSpeak = enabled) }
                    },
                )
            }
        }
        item(key = "speech-output-save") {
            AiSpeechSaveSection(
                saving = saving,
                outcome = saveOutcome,
                hasPendingChanges = hasPendingChanges,
                onSave = onSave,
            )
        }
    }
}

/**
 * 语音朗读设置页浅色预览。
 *
 * 覆盖系统播报、自动朗读开启的状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechOutputSettingsScreenPreview() {
    AppTheme {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                ttsProvider = AiTtsProvider.SYSTEM,
                speechRate = 1.0f,
                pitch = 1.0f,
                autoSpeak = true,
                chatAutoSpeak = true,
            ),
        )
    }
}

/**
 * 语音朗读设置页深色预览。
 *
 * 覆盖云端服务商、已配置密钥与试听失败的状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSpeechOutputSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                ttsProvider = AiTtsProvider.QWEN,
                autoSpeak = true,
            ),
            credentials = AiSpeechCredentials(qwenTts = PreviewSpeechSecret),
            previewFailure = AiSpeechFailure(
                AiSpeechErrorCode.CREDENTIALS,
                AiTtsProvider.QWEN,
            ),
        )
    }
}

/**
 * OpenAI 兼容播报设置浅色预览。
 *
 * 覆盖预设音色、朗读指令、语速与未保存修改提示。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechOutputOpenAiScreenPreview() {
    AppTheme {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE,
                openaiTts = com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig(
                    instructions = "语速稍慢，语气温和自然。",
                ),
            ),
            credentials = AiSpeechCredentials(openaiTts = PreviewSpeechSecret),
            hasPendingChanges = true,
        )
    }
}

/**
 * DeepSeek 语音朗读设置浅色预览。
 *
 * 覆盖独立密钥、模型提供商凭据复用提示与自动朗读开关。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechOutputDeepSeekScreenPreview() {
    AppTheme {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                ttsProvider = AiTtsProvider.DEEPSEEK,
                autoSpeak = true,
                chatAutoSpeak = true,
            ),
            credentials = AiSpeechCredentials(deepseekTts = PreviewSpeechSecret),
            hasProviderDeepSeekKey = true,
        )
    }
}

/**
 * DeepSeek 语音朗读设置深色预览。
 *
 * 覆盖仅使用模型提供商复用凭据的状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSpeechOutputDeepSeekScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(ttsProvider = AiTtsProvider.DEEPSEEK),
            hasProviderDeepSeekKey = true,
        )
    }
}

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"
