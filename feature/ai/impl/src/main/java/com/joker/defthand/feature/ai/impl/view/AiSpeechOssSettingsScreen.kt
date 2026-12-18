package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.AiSpeechBaseUrlField
import com.joker.defthand.feature.ai.impl.component.AiSpeechInputField
import com.joker.defthand.feature.ai.impl.component.AiSpeechNote
import com.joker.defthand.feature.ai.impl.component.AiSpeechSaveSection
import com.joker.defthand.feature.ai.impl.component.AiSpeechSecretField
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechOssSettingsViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 千问文件转写 OSS 临时存储配置页路由入口。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AiSpeechOssSettingsRoute(
    viewModel: AiSpeechOssSettingsViewModel = hiltViewModel(),
) {
    // 页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // OSS 配置草稿。
    val oss by viewModel.oss.collectAsStateWithLifecycle()
    // OSS AccessKey 对草稿。
    val ossCredentials by viewModel.ossCredentials.collectAsStateWithLifecycle()
    // 保存中标记。
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 最近一次保存失败。
    val saveFailure by viewModel.saveFailure.collectAsStateWithLifecycle()
    // 是否已保存成功。
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    // 是否存在未保存修改。
    val hasPendingChanges by viewModel.hasPendingChanges.collectAsStateWithLifecycle()

    AiSpeechOssSettingsScreen(
        uiState = uiState,
        oss = oss,
        ossCredentials = ossCredentials,
        saving = saving,
        saveFailure = saveFailure,
        saved = saved,
        hasPendingChanges = hasPendingChanges,
        onRetry = viewModel::onRetry,
        onUpdateOss = viewModel::updateOss,
        onUpdateCredential = viewModel::updateCredential,
        onSave = viewModel::onSave,
    )
}

/**
 * 千问文件转写 OSS 临时存储配置页骨架。
 *
 * 承载地域、地域域名、Bucket、目录前缀与 AccessKey 对的草稿编辑，点击保存时校验并落盘；
 * 保存失败时保留原已保存凭据并显示具体原因。
 *
 * @param uiState 页面阶段
 * @param oss OSS 配置草稿
 * @param ossCredentials OSS AccessKey 对草稿
 * @param saving 是否正在保存
 * @param saveFailure 最近一次保存失败
 * @param saved 是否已保存成功
 * @param hasPendingChanges 是否存在未保存修改
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateOss OSS 配置草稿变化回调
 * @param onUpdateCredential OSS 凭据草稿变化回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun AiSpeechOssSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    oss: AiSpeechOssConfig = AiSpeechOssConfig(),
    ossCredentials: AiSpeechCredentials = AiSpeechCredentials(),
    saving: Boolean = false,
    saveFailure: AiSpeechFailure? = null,
    saved: Boolean = false,
    hasPendingChanges: Boolean = false,
    onRetry: () -> Unit = {},
    onUpdateOss: ((AiSpeechOssConfig) -> AiSpeechOssConfig) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    onSave: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_speech_oss_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            AiSpeechSettingsUiState.Loading -> PageLoading()
            AiSpeechSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiSpeechSettingsUiState.Success -> AiSpeechOssSettingsContent(
                contentPadding = paddingValues,
                oss = oss,
                ossCredentials = ossCredentials,
                saving = saving,
                saveFailure = saveFailure,
                saved = saved,
                hasPendingChanges = hasPendingChanges,
                onUpdateOss = onUpdateOss,
                onUpdateCredential = onUpdateCredential,
                onSave = onSave,
            )
        }
    }
}

/**
 * OSS 临时存储配置页内容。
 *
 * @param contentPadding 页面安全区边距
 * @param oss OSS 配置草稿
 * @param ossCredentials OSS AccessKey 对草稿
 * @param saving 是否正在保存
 * @param saveFailure 最近一次保存失败
 * @param saved 是否已保存成功
 * @param hasPendingChanges 是否存在未保存修改
 * @param onUpdateOss OSS 配置草稿变化回调
 * @param onUpdateCredential OSS 凭据草稿变化回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechOssSettingsContent(
    contentPadding: PaddingValues,
    oss: AiSpeechOssConfig,
    ossCredentials: AiSpeechCredentials,
    saving: Boolean,
    saveFailure: AiSpeechFailure?,
    saved: Boolean,
    hasPendingChanges: Boolean,
    onUpdateOss: ((AiSpeechOssConfig) -> AiSpeechOssConfig) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
    onSave: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "speech-oss-fields") {
            AiSpeechInputField(
                value = oss.region,
                onValueChange = { value -> onUpdateOss { it.copy(region = value) } },
                labelRes = AiImplRes.string.ai_speech_oss_region,
                label = stringResource(AiImplRes.string.ai_speech_oss_region_hint),
            )
        }
        item(key = "speech-oss-endpoint") {
            AiSpeechBaseUrlField(
                value = oss.endpoint,
                onValueChange = { value -> onUpdateOss { it.copy(endpoint = value) } },
                hint = stringResource(AiImplRes.string.ai_speech_oss_endpoint_hint),
            )
        }
        item(key = "speech-oss-bucket") {
            AiSpeechInputField(
                value = oss.bucket,
                onValueChange = { value -> onUpdateOss { it.copy(bucket = value) } },
                labelRes = AiImplRes.string.ai_speech_oss_bucket,
            )
        }
        item(key = "speech-oss-prefix") {
            AiSpeechInputField(
                value = oss.prefix,
                onValueChange = { value -> onUpdateOss { it.copy(prefix = value) } },
                labelRes = AiImplRes.string.ai_speech_oss_prefix,
                label = stringResource(AiImplRes.string.ai_speech_oss_prefix_hint),
            )
        }
        item(key = "speech-oss-access-key-id") {
            AiSpeechSecretValueField(
                titleRes = AiImplRes.string.ai_speech_oss_key_id,
                value = ossCredentials.ossAccessKeyId,
                onValueChange = { value -> onUpdateCredential(AiSpeechCredentialField.OSS_KEY_ID, value) },
            )
        }
        item(key = "speech-oss-access-key-secret") {
            AiSpeechSecretValueField(
                titleRes = AiImplRes.string.ai_speech_oss_key_secret,
                value = ossCredentials.ossAccessKeySecret,
                onValueChange = { value -> onUpdateCredential(AiSpeechCredentialField.OSS_KEY_SECRET, value) },
            )
        }
        item(key = "speech-oss-note") {
            AiSpeechNote(stringResource(AiImplRes.string.ai_speech_oss_note))
        }
        item(key = "speech-oss-save") {
            AiSpeechSaveSection(
                saving = saving,
                outcome = when {
                    saveFailure != null -> AiSpeechSaveOutcome.Failed(saveFailure)
                    saved -> AiSpeechSaveOutcome.Saved(hasPendingChanges = hasPendingChanges)
                    else -> null
                },
                hasPendingChanges = hasPendingChanges,
                onSave = onSave,
            )
        }
    }
}

/**
 * OSS AccessKey 字段。
 *
 * 与模型密钥分开建模，标题使用 AccessKey 字段名，输入默认遮蔽并支持切换可见。
 *
 * @param titleRes 字段标题资源
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechSecretValueField(
    titleRes: Int,
    value: String,
    onValueChange: (String) -> Unit,
) {
    AppInputView(
        value = value,
        onValueChange = onValueChange,
        title = stringResource(titleRes),
        showClearButton = true,
        showPasswordToggle = true,
        initialPasswordVisible = false,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

/**
 * OSS 配置页浅色预览。
 *
 * 覆盖已填写完整字段的状态。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AiSpeechOssSettingsScreenPreview() {
    AppTheme {
        AiSpeechOssSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            oss = AiSpeechOssConfig(
                region = "cn-beijing",
                bucket = "defthand-recordings",
                prefix = "defthand-speech/",
            ),
            ossCredentials = AiSpeechCredentials(
                ossAccessKeyId = "LTAI-preview-id",
                ossAccessKeySecret = "oss-preview-secret",
            ),
        )
    }
}

/**
 * OSS 配置页深色预览。
 *
 * 覆盖保存失败时的错误提示状态。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AiSpeechOssSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        AiSpeechOssSettingsScreen(
            uiState = AiSpeechSettingsUiState.Success,
            oss = AiSpeechOssConfig(region = "cn-beijing", bucket = "defthand-recordings"),
            saveFailure = AiSpeechFailure(
                code = com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode.CONFIGURATION,
                detail = "config_missing:oss_key_secret",
            ),
        )
    }
}
