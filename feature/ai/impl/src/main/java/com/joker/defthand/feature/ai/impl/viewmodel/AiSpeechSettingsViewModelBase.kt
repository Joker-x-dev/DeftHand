package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 语音设置页共用的状态基类。
 *
 * 只承载识别页与朗读页都需要读取的语音设置、凭据与页面阶段，字段变化直接写回
 * [AiSpeechSettingsState]，由朗读与识别运行时即时读取，页面不承担任何持久化逻辑。
 *
 * @param speechSettingsState 语音设置状态
 * @param credentialsState 语音凭据状态
 * @author Joker.X
 */
internal abstract class AiSpeechSettingsViewModelBase(
    private val speechSettingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSpeechSettingsUiState>(AiSpeechSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSpeechSettingsUiState> = _uiState.asStateFlow()

    /** 语音设置。 */
    val settings: StateFlow<AiSpeechSettings> = speechSettingsState.settings

    /** 语音凭据。 */
    val credentials: StateFlow<AiSpeechCredentials> = credentialsState.credentials

    init {
        loadSettings()
    }

    /** 重新读取持久化设置，用于读取失败后的重试。 */
    fun onRetry() = loadSettings()

    /**
     * 更新语音设置。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun updateSettings(transform: (AiSpeechSettings) -> AiSpeechSettings) {
        speechSettingsState.update(transform)
    }

    /**
     * 更新单个凭据字段。
     *
     * @param field 凭据字段
     * @param value 凭据文本
     * @author Joker.X
     */
    fun updateCredential(field: AiSpeechCredentialField, value: String) {
        credentialsState.update(field, value)
    }

    /**
     * 清空单个凭据字段。
     *
     * @param field 凭据字段
     * @author Joker.X
     */
    fun clearCredential(field: AiSpeechCredentialField) {
        credentialsState.clear(field)
    }

    /** 读取持久化设置并进入对应页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AiSpeechSettingsUiState.Loading
            runCatching {
                speechSettingsState.awaitLoaded()
                credentialsState.awaitLoaded()
            }
                .onSuccess { _uiState.value = AiSpeechSettingsUiState.Success }
                .onFailure { _uiState.value = AiSpeechSettingsUiState.Error }
        }
    }
}
