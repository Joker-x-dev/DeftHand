package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechPreviewSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisConnectionSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisServiceSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSynthesisVoiceSection
import com.joker.defthand.feature.ai.impl.component.LocalSpeechForm
import com.joker.defthand.feature.ai.impl.component.SpeechFormFields
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.tts.AiTtsPreviewState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechOutputSettingsViewModel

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
    val draft by viewModel.draft.collectAsStateWithLifecycle()

    // 试听状态与失败原因，用于按钮文案与错误提示。
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    // 试听失败原因。
    val previewFailure by viewModel.previewFailure.collectAsStateWithLifecycle()
    // 保存中标记。
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 录音或试听全程持有辅助锁，保留专用停止和取消操作。
    val actionRunning by viewModel.actionRunning.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) { onDispose { viewModel.cancelFormAction() } }
    // 是否存在未保存修改。
    val hasPendingChanges by viewModel.isDirty.collectAsStateWithLifecycle()
    // 提交后各字段的校验结果。
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    // 重置或放弃修改的确认阶段。
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    // 模型供应商中是否已有可复用的 DeepSeek 凭据。
    val hasProviderDeepSeekKey by viewModel.hasProviderDeepSeekKey.collectAsStateWithLifecycle()
    // 账号可用音色弹层展示状态。
    val showAccountVoices by viewModel.showAccountVoices.collectAsStateWithLifecycle()

    AiSpeechOutputSettingsScreen(
        uiState = uiState,
        settings = draft.settings,
        credentials = draft.credentials,
        previewState = previewState,
        previewFailure = previewFailure,
        saving = saving,
        actionRunning = actionRunning,
        hasPendingChanges = hasPendingChanges,
        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onOpenAccountVoices = viewModel::openAccountVoices,
        onPreview = viewModel::preview,
        onStopPreview = viewModel::stopPreview,
        errors = errors,
        confirmation = confirmation,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmReset = viewModel::confirmReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onDismissConfirmation = viewModel::dismissConfirmation,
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
 * @param actionRunning 当前语音会话是否持有编辑锁
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @param errors 字段错误
 * @param confirmation 确认阶段
 * @param onBackRequest 请求返回
 * @param onResetRequest 请求重置
 * @param onConfirmReset 确认重置
 * @param onConfirmDiscard 确认放弃修改
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 提交并返回首个错误字段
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
    actionRunning: Boolean = false,
    hasPendingChanges: Boolean = false,
    hasProviderDeepSeekKey: Boolean = false,
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onOpenAccountVoices: () -> Unit = {},
    onPreview: (String) -> Unit = {},
    onStopPreview: () -> Unit = {},
    errors: Map<SpeechField, AiSpeechFailure> = emptyMap(),
    confirmation: FormConfirmation = FormConfirmation.None,
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> SpeechField? = { null },
) {
    val title = stringResource(AiImplRes.string.ai_speech_output_title)
    if (uiState != AiSpeechSettingsUiState.Success) {
        AppScaffold(titleText = title, onBackClick = { navigateBack() }, contentShouldConsumePadding = true) {
            if (uiState == AiSpeechSettingsUiState.Loading) PageLoading() else EmptyError(onRetryClick = onRetry)
        }
        return
    }
    CompositionLocalProvider(LocalSpeechForm provides SpeechFormFields(!saving && !actionRunning, errors)) {
        AppFormScaffold(
            title = title,
            saving = saving,
            actionRunning = actionRunning,
            dirty = hasPendingChanges,
            confirmation = confirmation,
            onBackRequest = onBackRequest,
            onResetRequest = onResetRequest,
            onConfirmDiscard = onConfirmDiscard,
            onConfirmReset = onConfirmReset,
            onDismissConfirmation = onDismissConfirmation,
            onSave = {
                // 云端方向的服务、连接和音色各占一个标题与一个正文条目。
                when (onSave()) {
                    null -> null
                    SpeechField.Model -> 1
                    SpeechField.Endpoint, SpeechField.Key, SpeechField.AppId -> 3
                    else -> 5
                }
            },
        ) {
            AiSpeechOutputSettingsContent(
                settings = settings,
                credentials = credentials,
                previewState = previewState,
                previewFailure = previewFailure,
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onOpenAccountVoices = onOpenAccountVoices,
                onPreview = onPreview,
                onStopPreview = onStopPreview,
            )
        }
    }
}

/**
 * 语音朗读设置页内容。
 *
 * 正文依次展示服务、连接、声音、试听与自动朗读。
 * 播报关闭时不展示连接、声音与试听，系统播报不展示云端连接。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param previewState 试听状态
 * @param previewFailure 试听失败
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onPreview 开始试听回调
 * @param onStopPreview 停止试听回调
 * @author Joker.X
 */
private fun LazyListScope.AiSpeechOutputSettingsContent(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    previewState: AiTtsPreviewState,
    previewFailure: AiSpeechFailure?,
    hasProviderDeepSeekKey: Boolean,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onOpenAccountVoices: () -> Unit,
    onPreview: (String) -> Unit,
    onStopPreview: () -> Unit,
) {
    animatedPageItem(key = "speech-output-service-heading") {
        // 页面首个分组标题紧贴页面顶部。
        SectionHeading(
            titleResId = AiImplRes.string.ai_speech_section_synthesis_service,
            topSpacing = 0.dp,
        )
    }
    animatedPageItem(key = "speech-output-service") {
        AiSpeechSynthesisServiceSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
        )
    }
    if (settings.ttsProvider != AiTtsProvider.NONE) {
        // 系统引擎没有连接参数，不展示只有标题的空分区。
        if (settings.ttsProvider != AiTtsProvider.SYSTEM) {
            animatedPageItem(key = "speech-output-connection-heading") {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_connection)
            }
            animatedPageItem(key = "speech-output-connection-${settings.ttsProvider}") {
                AiSpeechSynthesisConnectionSection(
                    settings = settings,
                    credentials = credentials,
                    onUpdateSettings = onUpdateSettings,
                    onUpdateCredential = onUpdateCredential,
                    hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                )
            }
        }
        animatedPageItem(key = "speech-output-voice-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_voice)
        }
        animatedPageItem(key = "speech-output-voice-${settings.ttsProvider}") {
            AiSpeechSynthesisVoiceSection(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onOpenAccountVoices = onOpenAccountVoices,
            )
        }
        animatedPageItem(key = "speech-output-preview-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_speech_section_synthesis_preview)
        }
        animatedPageItem(key = "speech-output-preview") {
            AiSpeechPreviewSection(
                previewState = previewState,
                previewFailure = previewFailure,
                onPreview = onPreview,
                onStopPreview = onStopPreview,
            )
        }
    }
    animatedPageItem(key = "speech-output-assistant-heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_speech_section_assistant)
    }
    animatedPageItem(key = "speech-output-assistant-card") {
        AppFormGroup {
            // 播报关闭时自动朗读没有作用对象，直接禁用开关。
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_speech_auto_speak),
                    startAction = { AppPreferenceIcon(AiRes.drawable.ic_tabler_volume) },
                    checked = settings.autoSpeak && settings.ttsProvider != AiTtsProvider.NONE,
                    enabled = LocalSpeechForm.current.enabled && settings.ttsProvider != AiTtsProvider.NONE,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoSpeak = enabled) } },
                )
            }
            // 聊天页自动朗读与助手浮窗自动朗读分开配置。
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_speech_chat_auto_speak),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_message_circle) },
                    checked = settings.chatAutoSpeak && settings.ttsProvider != AiTtsProvider.NONE,
                    enabled = LocalSpeechForm.current.enabled && settings.ttsProvider != AiTtsProvider.NONE,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(chatAutoSpeak = enabled) }
                    },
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
                openaiTts = AiOpenAiTtsConfig(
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

/** 朗读试听期间保留取消或停止入口，其余控件锁定。 */
@Preview(name = "朗读试听", locale = "zh-rCN", widthDp = 390, heightDp = 1900)
@Composable
private fun PlaybackActivePreview() {
    AppTheme {
        AiSpeechOutputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE),
            previewState = AiTtsPreviewState.PLAYING,
            actionRunning = true,
        )
    }
}
