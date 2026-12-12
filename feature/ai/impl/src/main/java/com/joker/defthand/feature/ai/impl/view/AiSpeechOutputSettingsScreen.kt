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
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechPreviewSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisConnectionSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisServiceSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisVoiceSection
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechOutputSettingsViewModel
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard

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
    // 语音设置本体：播报服务商、连接参数、音色、语速与自动朗读来自该状态。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 服务商凭据，界面只展示遮蔽后的文本。
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    // 试听状态与失败原因，用于按钮文案与错误提示。
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val previewFailure by viewModel.previewFailure.collectAsStateWithLifecycle()

    AiSpeechOutputSettingsScreen(
        uiState = uiState,
        settings = settings,
        credentials = credentials,
        previewState = previewState,
        previewFailure = previewFailure,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onClearCredential = viewModel::clearCredential,
        onPreview = viewModel::preview,
        onStopPreview = viewModel::stopPreview,
    )
}

/**
 * 语音朗读设置页骨架。
 *
 * 只承载语音合成方向的配置，语音识别在同级的输入页配置。
 *
 * @param uiState 页面阶段
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechOutputSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    settings: AiSpeechSettings = AiSpeechSettings(),
    credentials: AiSpeechCredentials = AiSpeechCredentials(),
    previewState: AiTtsPreviewState = AiTtsPreviewState.IDLE,
    previewFailure: AiSpeechFailure? = null,
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onClearCredential: (AiSpeechCredentialField) -> Unit = {},
    onPreview: (String) -> Unit = {},
    onStopPreview: () -> Unit = {},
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
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onClearCredential = onClearCredential,
                onPreview = onPreview,
                onStopPreview = onStopPreview,
            )
        }
    }
}

/**
 * 语音朗读设置页内容。
 *
 * 分区顺序与配置顺序一致：服务、连接、声音、试听与自动朗读；
 * 播报关闭时不展示连接、声音与试听，避免配置无效字段。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechOutputSettingsContent(
    contentPadding: PaddingValues,
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    previewState: AiTtsPreviewState,
    previewFailure: AiSpeechFailure?,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onClearCredential: (AiSpeechCredentialField) -> Unit,
    onPreview: (String) -> Unit,
    onStopPreview: () -> Unit,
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
                        onClearCredential = onClearCredential,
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
            }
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

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"
