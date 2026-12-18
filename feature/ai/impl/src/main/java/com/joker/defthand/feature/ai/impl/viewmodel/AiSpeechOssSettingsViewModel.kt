package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.validateSpeechOss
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
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSpeechSettingsUiState>(AiSpeechSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSpeechSettingsUiState> = _uiState.asStateFlow()

    /** OSS 配置草稿。 */
    private val _oss = MutableStateFlow(AiSpeechOssConfig())

    /** 对外暴露的 OSS 配置草稿。 */
    val oss: StateFlow<AiSpeechOssConfig> = _oss.asStateFlow()

    /** OSS AccessKey 对草稿。 */
    private val _ossCredentials = MutableStateFlow(AiSpeechCredentials())

    /** 对外暴露的 OSS AccessKey 对草稿。 */
    val ossCredentials: StateFlow<AiSpeechCredentials> = _ossCredentials.asStateFlow()

    /** 保存中标记。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存中状态。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 最近一次保存失败。 */
    private val _saveFailure = MutableStateFlow<AiSpeechFailure?>(null)

    /** 对外暴露的最近一次保存失败。 */
    val saveFailure: StateFlow<AiSpeechFailure?> = _saveFailure.asStateFlow()

    /** 是否已保存成功。 */
    private val _saved = MutableStateFlow(false)

    /** 对外暴露的保存成功标记。 */
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    /** OSS 草稿相对已保存配置是否存在修改。 */
    private val _hasPendingChanges = MutableStateFlow(false)

    /** 对外暴露的未保存修改标记。 */
    val hasPendingChanges: StateFlow<Boolean> = _hasPendingChanges.asStateFlow()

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
        _oss.value = transform(_oss.value)
        _saved.value = false
        _hasPendingChanges.value = true
        _saveFailure.value = null
    }

    /**
     * 更新 OSS AccessKey 草稿字段。
     *
     * @param field AccessKey ID 或 AccessKey Secret 字段
     * @param value 字段文本
     * @author Joker.X
     */
    fun updateCredential(field: AiSpeechCredentialField, value: String) {
        _ossCredentials.value = _ossCredentials.value.withValue(field, value)
        _saved.value = false
        _hasPendingChanges.value = true
        _saveFailure.value = null
    }

    /** 校验并保存 OSS 配置与 AccessKey。 */
    fun onSave() {
        if (_saving.value) return
        val draftOss = _oss.value.normalizedFields()
        val draftCredentials = _ossCredentials.value.trimOssKeys()
        try {
            validateSpeechOss(draftOss, draftCredentials)
        } catch (error: AiSpeechFailure) {
            _saveFailure.value = error
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val settingsResult = speechSettingsState.updateAndSave { current -> current.copy(oss = draftOss) }
            if (settingsResult.isFailure) {
                _saveFailure.value = AiSpeechFailure(
                    code = com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode.CONFIGURATION,
                    detail = settingsResult.exceptionOrNull()?.message ?: "save_failed",
                )
                _saving.value = false
                return@launch
            }
            credentialsState.updateAndSave { current ->
                current.copy(
                    ossAccessKeyId = draftCredentials.ossAccessKeyId,
                    ossAccessKeySecret = draftCredentials.ossAccessKeySecret,
                )
            }.onFailure { error ->
                _saveFailure.value = AiSpeechFailure(
                    code = com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode.CONFIGURATION,
                    detail = error.message ?: "save_failed",
                )
            }.onSuccess {
                // 以落盘时的草稿与最新已保存值比较，保存期间的编辑继续保留为待保存修改。
                val latestOss = speechSettingsState.settings.value.oss
                val latestCredentials = credentialsState.credentials.value
                val pending = _oss.value.normalizedFields() != latestOss ||
                    _ossCredentials.value.ossAccessKeyId.trim() != latestCredentials.ossAccessKeyId ||
                    _ossCredentials.value.ossAccessKeySecret.trim() != latestCredentials.ossAccessKeySecret
                _saved.value = true
                _hasPendingChanges.value = pending
            }
            _saving.value = false
        }
    }

    /** 读取已保存配置并初始化草稿。 */
    private fun load() {
        viewModelScope.launch {
            _uiState.value = AiSpeechSettingsUiState.Loading
            runCatching {
                speechSettingsState.awaitLoaded()
                credentialsState.awaitLoaded()
            }.onSuccess {
                _oss.value = speechSettingsState.settings.value.oss
                _ossCredentials.value = credentialsState.credentials.value
                _saved.value = false
                _hasPendingChanges.value = false
                _saveFailure.value = null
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
