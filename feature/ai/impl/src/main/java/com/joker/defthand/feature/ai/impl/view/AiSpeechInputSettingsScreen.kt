package com.joker.defthand.feature.ai.impl.view

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hjq.permissions.permission.PermissionLists
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.permission.RuntimePermission
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechRecognitionTestSection
import com.joker.defthand.feature.ai.impl.component.LocalSpeechForm
import com.joker.defthand.feature.ai.impl.component.SpeechFormFields
import com.joker.defthand.feature.ai.impl.component.speechRecognitionSection
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechInputSettingsViewModel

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
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    // 文件转写独立保存的存储配置。
    val storage by viewModel.storage.collectAsStateWithLifecycle()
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
    // 识别测试运行状态。
    val recognitionState by viewModel.recognitionState.collectAsStateWithLifecycle()
    // 最近一次识别测试文本。
    val recognitionResult by viewModel.recognitionResult.collectAsStateWithLifecycle()
    // 识别测试预检失败。
    val recognitionFailure by viewModel.recognitionFailure.collectAsStateWithLifecycle()

    AiSpeechInputSettingsScreen(
        uiState = uiState,
        settings = draft.settings.copy(oss = storage),
        credentials = draft.credentials,
        saving = saving,
        actionRunning = actionRunning,
        hasPendingChanges = hasPendingChanges,
        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
        recognitionState = recognitionState,
        recognitionResult = recognitionResult,
        recognitionFailure = recognitionFailure,
        onRetry = viewModel::onRetry,
        onUpdateSettings = viewModel::updateSettings,
        onUpdateCredential = viewModel::updateCredential,
        onOpenOss = { AiNavigator.toSpeechOssSettings() },
        errors = errors,
        confirmation = confirmation,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmReset = viewModel::confirmReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = viewModel::onSave,
        onStartRecognitionTest = viewModel::startRecognitionTest,
        onStopRecognitionTest = viewModel::stopRecognitionTest,
        onCancelRecognitionTest = viewModel::cancelRecognitionTest,
    )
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
 * @param hasPendingChanges 是否存在未保存修改
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param recognitionState 识别运行状态
 * @param recognitionResult 最近一次识别测试文本
 * @param recognitionFailure 识别测试预检失败
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenOss 打开 OSS 临时存储配置页回调
 * @param errors 字段错误
 * @param confirmation 确认阶段
 * @param onBackRequest 请求返回
 * @param onResetRequest 请求重置
 * @param onConfirmReset 确认重置
 * @param onConfirmDiscard 确认放弃修改
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 提交并返回首个错误字段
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
    actionRunning: Boolean = false,
    hasPendingChanges: Boolean = false,
    hasProviderDeepSeekKey: Boolean = false,
    recognitionState: AiRecognitionState = AiRecognitionState.Idle,
    recognitionResult: String = "",
    recognitionFailure: AiSpeechFailure? = null,
    onRetry: () -> Unit = {},
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onOpenOss: () -> Unit = {},
    errors: Map<SpeechField, AiSpeechFailure> = emptyMap(),
    confirmation: FormConfirmation = FormConfirmation.None,
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> SpeechField? = { null },
    onStartRecognitionTest: () -> Unit = {},
    onStopRecognitionTest: () -> Unit = {},
    onCancelRecognitionTest: () -> Unit = {},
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
    val title = stringResource(AiImplRes.string.ai_speech_input_title)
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
                // 标题和服务商占两项，自定义模型与 OSS 入口按能力插入。
                val connection = if (AiSpeechModelCatalog.resolveAsr(settings).capabilities.supportsModelSelection) 3 else 2
                when (onSave()) {
                    null -> null
                    SpeechField.Model -> 2
                    SpeechField.Oss -> connection + 2
                    else -> connection
                }
            },
        ) {
            AiSpeechInputSettingsContent(
                settings = settings,
                credentials = credentials,
                hasProviderDeepSeekKey = hasProviderDeepSeekKey,
                recognitionState = recognitionState,
                recognitionResult = recognitionResult,
                recognitionFailure = recognitionFailure,
                onUpdateSettings = onUpdateSettings,
                onUpdateCredential = onUpdateCredential,
                onOpenOss = onOpenOss,
                onStartRecognitionTest = startRecognitionTest,
                onStopRecognitionTest = onStopRecognitionTest,
                onCancelRecognitionTest = onCancelRecognitionTest,
            )
        }
    }
}

/**
 * 语音输入设置页内容。
 *
 * 识别服务、连接参数、模型与识别偏好都在识别分区内完成，右上角提供重置与保存；
 * 识别开启且不为系统引擎时提供使用草稿的识别测试区。
 *
 * @param settings 语音设置草稿
 * @param credentials 语音凭据草稿
 * @param hasProviderDeepSeekKey 模型供应商中是否已有可复用的 DeepSeek 凭据
 * @param recognitionState 识别运行状态
 * @param recognitionResult 最近一次识别测试文本
 * @param recognitionFailure 识别测试预检失败
 * @param onUpdateSettings 设置草稿变化回调
 * @param onUpdateCredential 凭据草稿变化回调
 * @param onOpenOss 打开 OSS 临时存储配置页回调
 * @param onStartRecognitionTest 开始识别测试回调
 * @param onStopRecognitionTest 完成识别测试录音回调
 * @param onCancelRecognitionTest 取消识别测试回调
 * @author Joker.X
 */
private fun LazyListScope.AiSpeechInputSettingsContent(
    settings: AiSpeechSettings,
    credentials: AiSpeechCredentials,
    hasProviderDeepSeekKey: Boolean,
    recognitionState: AiRecognitionState,
    recognitionResult: String,
    recognitionFailure: AiSpeechFailure?,
    onUpdateSettings: ((AiSpeechSettings) -> AiSpeechSettings) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onOpenOss: () -> Unit,
    onStartRecognitionTest: () -> Unit,
    onStopRecognitionTest: () -> Unit,
    onCancelRecognitionTest: () -> Unit,
) {
    animatedPageItem(key = "speech-input-recognition-heading") {
        // 页面首个分组标题紧贴页面顶部。
        SectionHeading(
            titleResId = AiImplRes.string.ai_speech_section_recognition,
            topSpacing = 0.dp,
        )
    }
    speechRecognitionSection(
        settings = settings,
        credentials = credentials,
        onUpdateSettings = onUpdateSettings,
        onUpdateCredential = onUpdateCredential,
        hasProviderDeepSeekKey = hasProviderDeepSeekKey,
        onOpenOss = onOpenOss,
    )
    if (settings.recognitionEnabled && settings.asrProvider != AiAsrProvider.SYSTEM) {
        animatedPageItem(key = "speech-input-test-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_speech_section_recognition_test)
        }
        animatedPageItem(key = "speech-input-test") {
            AiSpeechRecognitionTestSection(
                state = recognitionState,
                resultText = recognitionResult,
                preflightFailure = recognitionFailure,
                onStart = onStartRecognitionTest,
                onStop = onStopRecognitionTest,
                onCancel = onCancelRecognitionTest,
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
                oss = AiSpeechOssConfig(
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
 * 覆盖关闭识别后只保留服务设置与关闭提示的状态。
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

/** 识别会话期间保留取消或停止入口，其余控件锁定。 */
@Preview(name = "识别会话", locale = "zh-rCN", widthDp = 390, heightDp = 1900)
@Composable
private fun RecognitionActivePreview() {
    AppTheme {
        AiSpeechInputSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            settings = AiSpeechSettings(recognitionEnabled = true, asrProvider = AiAsrProvider.QWEN_REALTIME),
            recognitionState = AiRecognitionState.Listening(AiAsrProvider.QWEN_REALTIME, "测试文本", 0.5f),
            actionRunning = true,
        )
    }
}
