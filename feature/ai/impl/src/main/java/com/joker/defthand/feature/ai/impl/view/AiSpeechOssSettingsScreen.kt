package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.impl.component.AiSpeechBaseUrlField
import com.joker.defthand.feature.ai.impl.component.AiSpeechInputField
import com.joker.defthand.feature.ai.impl.component.AiSpeechSaveFeedback
import com.joker.defthand.feature.ai.impl.component.LocalSpeechForm
import com.joker.defthand.feature.ai.impl.component.SpeechFormFields
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechOssSettingsViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.AiSpeechSaveOutcome
import com.joker.defthand.feature.ai.impl.R as AiImplRes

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
    // 配置和密钥共同构成独立存储草稿。
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    // 提交期间锁定页面操作。
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 最近一次持久化结果。
    val saveOutcome by viewModel.saveOutcome.collectAsStateWithLifecycle()
    // 是否存在未保存修改。
    val hasPendingChanges by viewModel.isDirty.collectAsStateWithLifecycle()
    // 提交后各字段的校验结果。
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    // 重置或放弃修改的确认阶段。
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()

    AiSpeechOssSettingsScreen(
        uiState = uiState,
        oss = draft.oss,
        ossCredentials = draft.credentials,
        saving = saving,
        saveOutcome = saveOutcome,
        hasPendingChanges = hasPendingChanges,
        onRetry = viewModel::onRetry,
        onUpdateOss = viewModel::updateOss,
        onUpdateCredential = viewModel::updateCredential,
        errors = errors,
        confirmation = confirmation,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmReset = viewModel::confirmReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = viewModel::save,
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
 * @param saveOutcome 最近一次保存反馈
 * @param hasPendingChanges 是否存在未保存修改
 * @param onRetry 读取失败后的重试回调
 * @param onUpdateOss OSS 配置草稿变化回调
 * @param onUpdateCredential OSS 凭据草稿变化回调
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
internal fun AiSpeechOssSettingsScreen(
    uiState: AiSpeechSettingsUiState = AiSpeechSettingsUiState.Loading,
    oss: AiSpeechOssConfig = AiSpeechOssConfig(),
    ossCredentials: AiSpeechCredentials = AiSpeechCredentials(),
    saving: Boolean = false,
    saveOutcome: AiSpeechSaveOutcome? = null,
    hasPendingChanges: Boolean = false,
    onRetry: () -> Unit = {},
    onUpdateOss: ((AiSpeechOssConfig) -> AiSpeechOssConfig) -> Unit = {},
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit = { _, _ -> },
    errors: Map<SpeechField, AiSpeechFailure> = emptyMap(),
    confirmation: FormConfirmation = FormConfirmation.None,
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> SpeechField? = { null },
) {
    val title = stringResource(AiImplRes.string.ai_speech_oss_title)
    if (uiState != AiSpeechSettingsUiState.Success) {
        AppScaffold(titleText = title, onBackClick = { navigateBack() }, contentShouldConsumePadding = true) {
            if (uiState == AiSpeechSettingsUiState.Loading) PageLoading() else EmptyError(onRetryClick = onRetry)
        }
        return
    }
    CompositionLocalProvider(LocalSpeechForm provides SpeechFormFields(!saving, errors)) {
        AppFormScaffold(
            title = title,
            saving = saving,
            dirty = hasPendingChanges,
            confirmation = confirmation,
            onBackRequest = onBackRequest,
            onResetRequest = onResetRequest,
            onConfirmDiscard = onConfirmDiscard,
            onConfirmReset = onConfirmReset,
            onDismissConfirmation = onDismissConfirmation,
            onSave = {
                when (onSave()) {
                    SpeechField.Region -> 0
                    SpeechField.OssEndpoint -> 1
                    SpeechField.Bucket -> 2
                    SpeechField.Prefix -> 3
                    SpeechField.AccessId -> 4
                    SpeechField.AccessSecret -> 5
                    else -> null
                }
            },
        ) {
            AiSpeechOssSettingsContent(
                oss = oss,
                ossCredentials = ossCredentials,
                onUpdateOss = onUpdateOss,
                onUpdateCredential = onUpdateCredential,
            )
        }
        AiSpeechSaveFeedback(saveOutcome)
    }
}

/**
 * OSS 临时存储配置页内容。
 *
 * @param oss OSS 配置草稿
 * @param ossCredentials OSS AccessKey 对草稿
 * @param onUpdateOss OSS 配置草稿变化回调
 * @param onUpdateCredential OSS 凭据草稿变化回调
 * @author Joker.X
 */
private fun LazyListScope.AiSpeechOssSettingsContent(
    oss: AiSpeechOssConfig,
    ossCredentials: AiSpeechCredentials,
    onUpdateOss: ((AiSpeechOssConfig) -> AiSpeechOssConfig) -> Unit,
    onUpdateCredential: (AiSpeechCredentialField, String) -> Unit,
) {
    item(key = "speech-oss-fields") {
        AiSpeechInputField(
            field = SpeechField.Region,
            required = true,
            value = oss.region,
            onValueChange = { value -> onUpdateOss { it.copy(region = value) } },
            labelRes = AiImplRes.string.ai_speech_oss_region,
            label = stringResource(AiImplRes.string.ai_speech_oss_region_hint),
        )
    }
    item(key = "speech-oss-endpoint") {
        AiSpeechBaseUrlField(
            field = SpeechField.OssEndpoint,
            value = oss.endpoint,
            onValueChange = { value -> onUpdateOss { it.copy(endpoint = value) } },
            hint = stringResource(AiImplRes.string.ai_speech_oss_endpoint_hint),
        )
    }
    item(key = "speech-oss-bucket") {
        AiSpeechInputField(
            field = SpeechField.Bucket,
            required = true,
            value = oss.bucket,
            onValueChange = { value -> onUpdateOss { it.copy(bucket = value) } },
            labelRes = AiImplRes.string.ai_speech_oss_bucket,
        )
    }
    item(key = "speech-oss-prefix") {
        AiSpeechInputField(
            field = SpeechField.Prefix,
            value = oss.prefix,
            onValueChange = { value -> onUpdateOss { it.copy(prefix = value) } },
            labelRes = AiImplRes.string.ai_speech_oss_prefix,
            label = stringResource(AiImplRes.string.ai_speech_oss_prefix_hint),
        )
    }
    item(key = "speech-oss-access-key-id") {
        AiSpeechSecretValueField(
            titleRes = AiImplRes.string.ai_speech_oss_key_id,
            field = SpeechField.AccessId,
            value = ossCredentials.ossAccessKeyId,
            onValueChange = { value -> onUpdateCredential(AiSpeechCredentialField.OSS_KEY_ID, value) },
        )
    }
    item(key = "speech-oss-access-key-secret") {
        AiSpeechSecretValueField(
            titleRes = AiImplRes.string.ai_speech_oss_key_secret,
            field = SpeechField.AccessSecret,
            value = ossCredentials.ossAccessKeySecret,
            onValueChange = { value -> onUpdateCredential(AiSpeechCredentialField.OSS_KEY_SECRET, value) },
        )
    }
}

/**
 * OSS AccessKey 字段。
 *
 * 与模型密钥分开建模，标题使用 AccessKey 字段名，输入默认遮蔽并支持切换可见。
 *
 * @param field 凭据校验标识
 * @param titleRes 字段标题资源
 * @param value 当前值
 * @param onValueChange 值变化回调
 * @author Joker.X
 */
@Composable
private fun AiSpeechSecretValueField(
    field: SpeechField,
    titleRes: Int,
    value: String,
    onValueChange: (String) -> Unit,
) {
    AppInputView(
        value = value,
        onValueChange = onValueChange,
        title = stringResource(titleRes),
        required = true,
        enabled = LocalSpeechForm.current.enabled,
        errorMessage = LocalSpeechForm.current.errors[field]?.message().orEmpty(),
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
            errors = mapOf(
                SpeechField.AccessSecret to AiSpeechFailure(
                    code = AiSpeechErrorCode.CONFIGURATION,
                    detail = "config_missing:oss_key_secret",
                ),
            ),
        )
    }
}
