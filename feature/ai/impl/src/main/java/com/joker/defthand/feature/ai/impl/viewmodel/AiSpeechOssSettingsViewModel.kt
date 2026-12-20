package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.runtime.voice.speechOssErrors
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 独立存储页的配置和密钥。
 * @property oss 存储配置
 * @property credentials 访问凭据
 */
internal data class SpeechOssDraft(
    val oss: AiSpeechOssConfig = AiSpeechOssConfig(),
    val credentials: AiSpeechCredentials = AiSpeechCredentials(),
)

/**
 * 千问文件转写 OSS 临时存储配置页 ViewModel。
 *
 * 页面只编辑 OSS 地域、域名、Bucket、目录前缀与 AccessKey 对的草稿；保存前校验格式，
 * 写入成功后才替换已保存凭据，失败时保留原凭据并给出错误原因。
 *
 * @param speechSettingsState 已保存的语音设置状态
 * @param credentialsState 已保存的语音凭据状态
 * @author Joker.X
 */
@HiltViewModel
internal class AiSpeechOssSettingsViewModel @Inject constructor(
    private val speechSettingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
) : BaseFormViewModel<SpeechOssDraft, SpeechField, AiSpeechFailure>(
    initial = SpeechOssDraft(),
    validator = { speechOssErrors(it.oss.normalizedFields(), it.credentials.trimOssKeys()) },
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSpeechSettingsUiState>(AiSpeechSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSpeechSettingsUiState> = _uiState.asStateFlow()

    /** 存储保存结果。 */
    private val _saveOutcome = MutableStateFlow<AiSpeechSaveOutcome?>(null)

    /** 最近一次提交反馈。 */
    val saveOutcome = _saveOutcome.asStateFlow()

    init {
        load()
    }

    /** 重新读取持久化配置。 */
    fun onRetry() = load()

    /**
     * 更新 OSS 配置草稿。
     *
     * @param transform 配置变换
     * @author Joker.X
     */
    fun updateOss(transform: (AiSpeechOssConfig) -> AiSpeechOssConfig) {
        if (saving.value) return
        form.update(draft.value.copy(oss = transform(draft.value.oss)))
        _saveOutcome.value = null
    }

    /**
     * 更新访问凭据。
     * @param field 凭据字段
     * @param value 输入值
     */
    fun updateCredential(field: AiSpeechCredentialField, value: String) {
        if (saving.value) return
        form.update(draft.value.copy(credentials = draft.value.credentials.withValue(field, value)))
        _saveOutcome.value = null
    }

    /** 恢复最近一次成功保存的配置。 */
    override fun restore() {
        super.restore()
        _saveOutcome.value = null
    }

    /**
     * 仅更新存储字段，保留识别和朗读的独立配置。
     * @param snapshot 提交草稿
     * @return 写入后的存储配置
     */
    override suspend fun persist(snapshot: SpeechOssDraft): SpeechOssDraft {
        val oss = snapshot.oss.normalizedFields()
        val keys = snapshot.credentials.trimOssKeys()
        speechSettingsState.updateAndSave { it.copy(oss = oss) }.getOrThrow()
        credentialsState.updateAndSave { current ->
            current.copy(ossAccessKeyId = keys.ossAccessKeyId, ossAccessKeySecret = keys.ossAccessKeySecret)
        }.getOrThrow()
        return savedDraft()
    }

    /**
     * 展示提交反馈。
     * @param result 保存结果
     */
    override fun onResult(result: Result<SpeechOssDraft>) {
        _saveOutcome.value = result.fold(
            onSuccess = { AiSpeechSaveOutcome.Saved },
            onFailure = {
                AiSpeechSaveOutcome.Failed(
                    AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, detail = it.message ?: "save_failed"),
                )
            },
        )
    }

    /** @return 当前存储配置与密钥，排除其他服务凭据 */
    private fun savedDraft(): SpeechOssDraft {
        val keys = credentialsState.credentials.value
        return SpeechOssDraft(
            speechSettingsState.settings.value.oss,
            AiSpeechCredentials(ossAccessKeyId = keys.ossAccessKeyId, ossAccessKeySecret = keys.ossAccessKeySecret),
        )
    }

    /** 等待配置与密钥加载完成后建立重置基准。 */
    private fun load() {
        viewModelScope.launch {
            _uiState.value = AiSpeechSettingsUiState.Loading
            runCatching {
                speechSettingsState.awaitLoaded()
                credentialsState.awaitLoaded()
            }.onSuccess {
                form.load(savedDraft())
                _saveOutcome.value = null
                _uiState.value = AiSpeechSettingsUiState.Success
            }.onFailure { _uiState.value = AiSpeechSettingsUiState.Error }
        }
    }
}

/**
 * 去除 OSS 配置字段首尾空白。
 *
 * 保存与签名共用同一份规范化字段，粘贴内容带空白时仍得到一致的地域、域名与 Bucket。
 *
 * @return 去除首尾空白后的 OSS 配置
 * @author Joker.X
 */
private fun AiSpeechOssConfig.normalizedFields(): AiSpeechOssConfig = copy(
    region = region.trim(),
    endpoint = endpoint.trim(),
    bucket = bucket.trim(),
    prefix = prefix.trim(),
)

/**
 * 去除 OSS AccessKey 对首尾空白。
 *
 * @return 去除首尾空白后的语音凭据
 * @author Joker.X
 */
private fun AiSpeechCredentials.trimOssKeys(): AiSpeechCredentials = copy(
    ossAccessKeyId = ossAccessKeyId.trim(),
    ossAccessKeySecret = ossAccessKeySecret.trim(),
)
