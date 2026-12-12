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
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechRecognitionSection
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechInputSettingsViewModel
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 语音输入设置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSpeechInputSettingsRoute(
    viewModel: AiSpeechInputSettingsViewModel = hiltViewModel(),
) {
    // 语音设置页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 语音设置本体：识别服务商、连接参数、识别语言与自动发送来自该状态。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 服务商凭据，界面只展示遮蔽后的文本。
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()

    AiSpeechInputSettingsScreen(
        uiState = uiState,
        settings = settings,
        credentials = credentials,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onClearCredential = viewModel::clearCredential,
    )
}

/**
 * 语音输入设置页骨架。
 *
 * 只承载语音识别方向的配置，语音朗读在同级的朗读页配置。
 *
 * @param uiState 页面阶段
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechInputSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    settings: AiSpeechSettings = AiSpeechSettings(),
    credentials: AiSpeechCredentials = AiSpeechCredentials(),
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onClearCredential: (AiSpeechCredentialField) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_speech_input_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            AiSpeechSettingsUiState.Loading -> PageLoading()
            AiSpeechSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiSpeechSettingsUiState.Success -> AiSpeechInputSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                credentials = credentials,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onClearCredential = onClearCredential,
            )
        }
    }
}

/**
 * 语音输入设置页内容。
 *
 * 识别服务、连接参数、识别语言与输入相关开关都在识别分区内完成。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 语音设置
 * @param credentials 语音凭据
 * @param onUpdateSettings 设置变化回调
 * @param onUpdateCredential 凭据变化回调
 * @param onClearCredential 凭据清除回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechInputSettingsContent(
    contentPadding: PaddingValues,
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onClearCredential: (AiSpeechCredentialField) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "speech-input-recognition-heading") {
            // 页面首个分组标题紧贴页面顶部。
            SectionHeading(
                titleResId = AiImplRes.string.ai_speech_section_recognition,
                topSpacing = 0.dp,
            )
        }
        item(key = "speech-input-recognition") {
            AiSpeechRecognitionSection(
                settings = settings,
                credentials = credentials,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onClearCredential = onClearCredential,
            )
        }
    }
}

/**
 * 语音输入设置页浅色预览。
 *
 * 使用系统识别与默认输入开关，覆盖未配置凭据的状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechInputSettingsScreenPreview() {
    AppTheme {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                recognitionEnabled = true,
                asrProvider = AiAsrProvider.SYSTEM,
                autoSendOnPause = true,
            ),
        )
    }
}

/**
 * 语音输入设置页深色预览。
 *
 * 覆盖云端识别服务与已配置密钥的状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSpeechInputSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                recognitionEnabled = true,
                asrProvider = AiAsrProvider.QWEN_REALTIME,
                autoSendOnPause = false,
            ),
            credentials = AiSpeechCredentials(qwenAsr = PreviewSpeechSecret),
        )
    }
}

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"
