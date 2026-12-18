package com.joker.defthand.feature.ai.impl.view

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hjq.permissions.permission.PermissionLists
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.permission.RuntimePermission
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
import com.joker.defthand.feature.ai.impl.component.AiSpeechRecognitionTestSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSaveSection
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechInputSettingsViewModel
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome
import com.joker.defthand.feature.ai.api.navigation.AiNavigator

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
    // 页面设置草稿：识别服务商、连接参数、识别语言与识别偏好。
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // 页面凭据草稿。
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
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
    // 识别测试运行状态。
    val recognitionState by viewModel.recognitionState.collectAsStateWithLifecycle()
    // 最近一次识别测试文本。
    val recognitionResult by viewModel.recognitionResult.collectAsStateWithLifecycle()
    // 识别测试预检失败。
    val recognitionFailure by viewModel.recognitionFailure.collectAsStateWithLifecycle()

    AiSpeechInputSettingsScreen(
        uiState = uiState,
        settings = settings,
        credentials = credentials,
        saving = saving,
        saveOutcome = saveOutcome,
        hasPendingChanges = hasPendingChanges,
        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
        recognitionState = recognitionState,
        recognitionResult = recognitionResult,
        recognitionFailure = recognitionFailure,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onOpenAccountVoices = viewModel::openAccountVoices,
        onOpenOss = { AiNavigator.toSpeechOssSettings() },
        onSave = viewModel::onSave,
        onStartRecognitionTest = viewModel::startRecognitionTest,
        onStopRecognitionTest = viewModel::stopRecognitionTest,
        onCancelRecognitionTest = viewModel::cancelRecognitionTest,
    )
    AiSpeechAccountVoicesSheetHost(viewModel = viewModel, visible = showAccountVoices)
}

/**
 * 语音输入设置页骨架。
 *
 * 只承载语音识别方向的配置，语音朗读在同级的朗读页配置。设置只在点击保存时校验并落盘，
 * 识别测试使用当前页面草稿，不写入已保存设置。
 *
 * @param uiState 页面阶段
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param saving 是否正在保存
 * @param saveOutcome 最近一次保存结果
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param recognitionState 识别运行状态
 * @param recognitionResult 最近一次识别测试文本
 * @param recognitionFailure 识别测试预检失败
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onOpenOss 打开 OSS 临时存储配置页回调
 * @param onSave 保存回调
 * @param onStartRecognitionTest 开始识别测试回调
 * @param onStopRecognitionTest 完成识别测试录音回调
 * @param onCancelRecognitionTest 取消识别测试回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechInputSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    settings: AiSpeechSettings = AiSpeechSettings(),
    credentials: AiSpeechCredentials = AiSpeechCredentials(),
    saving: Boolean = false,
    saveOutcome: AiSpeechSaveOutcome? = null,
    hasPendingChanges: Boolean = false,
    hasProviderDeepSeekKey: Boolean = false,
    recognitionState: AiRecognitionState = AiRecognitionState.Idle,
    recognitionResult: String = "",
    recognitionFailure: AiSpeechFailure? = null,
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onOpenAccountVoices: () -> Unit = {},
    onOpenOss: () -> Unit = {},
    onSave: () -> Unit = {},
    onStartRecognitionTest: () -> Unit = {},
    onStopRecognitionTest: () -> Unit = {},
    onCancelRecognitionTest: () -> Unit = {},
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
                saving = saving,
                saveOutcome = saveOutcome,
                hasPendingChanges = hasPendingChanges,
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                recognitionState = recognitionState,
                recognitionResult = recognitionResult,
                recognitionFailure = recognitionFailure,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onOpenAccountVoices = onOpenAccountVoices,
                onOpenOss = onOpenOss,
                onSave = onSave,
                onStartRecognitionTest = onStartRecognitionTest,
                onStopRecognitionTest = onStopRecognitionTest,
                onCancelRecognitionTest = onCancelRecognitionTest,
            )
        }
    }
}

/**
 * 语音输入设置页内容。
 *
 * 识别服务、连接参数、模型与识别偏好都在识别分区内完成，页面末尾为保存区；
 * 识别开启且不为系统引擎时提供使用草稿的识别测试区。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param saving 是否正在保存
 * @param saveOutcome 最近一次保存结果
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param recognitionState 识别运行状态
 * @param recognitionResult 最近一次识别测试文本
 * @param recognitionFailure 识别测试预检失败
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenAccountVoices 打开账号可用音色弹层回调
 * @param onOpenOss 打开 OSS 临时存储配置页回调
 * @param onSave 保存回调
 * @param onStartRecognitionTest 开始识别测试回调
 * @param onStopRecognitionTest 完成识别测试录音回调
 * @param onCancelRecognitionTest 取消识别测试回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechInputSettingsContent(
    contentPadding: PaddingValues,
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    saving: Boolean,
    saveOutcome: AiSpeechSaveOutcome?,
    hasPendingChanges: Boolean,
    hasProviderDeepSeekKey: Boolean,
    recognitionState: AiRecognitionState,
    recognitionResult: String,
    recognitionFailure: AiSpeechFailure?,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onOpenAccountVoices: () -> Unit,
    onOpenOss: () -> Unit,
    onSave: () -> Unit,
    onStartRecognitionTest: () -> Unit,
    onStopRecognitionTest: () -> Unit,
    onCancelRecognitionTest: () -> Unit,
) {
    val context = LocalContext.current
    // 识别测试先确认麦克风权限，授权成功后使用当前草稿启动测试会话。
    val startRecognitionTest = {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartRecognitionTest()
        } else {
            RuntimePermission.request(
                context = context,
                permissions = arrayOf(PermissionLists.getRecordAudioPermission()),
                nameResId = AiImplRes.string.ai_speech_permission_microphone,
            ) { allowed -> if (allowed) onStartRecognitionTest() }
        }
    }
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
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                onOpenOss = onOpenOss,
            )
        }
        if (settings.recognitionEnabled && settings.asrProvider != AiAsrProvider.SYSTEM) {
            item(key = "speech-input-test-heading") {
                SectionHeading(titleResId = AiImplRes.string.ai_speech_section_recognition_test)
            }
            item(key = "speech-input-test") {
                AiSpeechRecognitionTestSection(
                    state = recognitionState,
                    resultText = recognitionResult,
                    preflightFailure = recognitionFailure,
                    onStart = startRecognitionTest,
                    onStop = onStopRecognitionTest,
                    onCancel = onCancelRecognitionTest,
                )
            }
        }
        item(key = "speech-input-save") {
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
            ),
        )
    }
}

/**
 * 语音输入设置页深色预览。
 *
 * 覆盖云端识别服务、已配置密钥与未保存修改的状态。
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
                autoSendOnPause = true,
            ),
            credentials = AiSpeechCredentials(qwenAsr = PreviewSpeechSecret),
            hasPendingChanges = true,
        )
    }
}

/**
 * 千问文件转写设置浅色预览。
 *
 * 覆盖 OSS 已配置的完整字段组合。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechInputQwenFileScreenPreview() {
    AppTheme {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                recognitionEnabled = true,
                asrProvider = AiAsrProvider.QWEN_FILE,
                oss = com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig(
                    bucket = "defthand-recordings",
                    prefix = "defthand-speech/",
                ),
            ),
            credentials = AiSpeechCredentials(
                qwenAsr = PreviewSpeechSecret,
                ossAccessKeyId = "LTAI-preview",
                ossAccessKeySecret = "oss-preview-secret",
            ),
        )
    }
}

/**
 * 识别关闭预览。
 *
 * 覆盖关闭识别后只保留开关与保存区的状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechInputSettingsScreenDisabledPreview() {
    AppTheme {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(recognitionEnabled = false),
        )
    }
}

/**
 * DeepSeek 语音输入设置浅色预览。
 *
 * 覆盖独立密钥、模型提供商凭据复用提示与识别测试入口。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechInputDeepSeekScreenPreview() {
    AppTheme {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                recognitionEnabled = true,
                asrProvider = AiAsrProvider.DEEPSEEK,
            ),
            credentials = AiSpeechCredentials(deepseekAsr = PreviewSpeechSecret),
            hasProviderDeepSeekKey = true,
        )
    }
}

/**
 * DeepSeek 语音输入设置深色预览。
 *
 * 覆盖仅使用模型提供商复用凭据的状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSpeechInputDeepSeekScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(
                recognitionEnabled = true,
                asrProvider = AiAsrProvider.DEEPSEEK,
            ),
            hasProviderDeepSeekKey = true,
        )
    }
}

/** 预览用密钥。 */
private const val PreviewSpeechSecret = "sk-preview-key"
