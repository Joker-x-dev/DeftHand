package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.datastore.AiAccountVoice
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialField
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.api.datastore.credentialField
import com.joker.defthand.feature.ai.impl.runtime.voice.AiDeepSeekSpeechProvider
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionOutcome
import com.joker.defthand.feature.ai.impl.runtime.voice.AiRecognitionState
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechAccountVoicesClient
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechErrorCode
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechOwner
import com.joker.defthand.feature.ai.impl.runtime.voice.AiSpeechRecognitionController
import com.joker.defthand.feature.ai.impl.runtime.voice.toSpeechFailure
import com.joker.defthand.feature.ai.impl.runtime.voice.validateSpeechSettingsForSave
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechEditDirection
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.state.persistSpeechDraft
import com.joker.defthand.feature.ai.impl.state.syncSpeechOssCredentialsDraft
import com.joker.defthand.feature.ai.impl.state.syncSpeechOssDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 语音设置保存结果。
 *
 * @author Joker.X
 */
internal sealed interface AiSpeechSaveOutcome {

    /** 保存成功，[hasPendingChanges] 表示保存后草稿又有修改。 */
    data class Saved(val hasPendingChanges: Boolean) : AiSpeechSaveOutcome

    /** 保存失败，携带用于文案展示的语音异常。 */
    data class Failed(val failure: AiSpeechFailure) : AiSpeechSaveOutcome
}

/**
 * 语音设置页草稿编辑状态。
 *
 * 页面只编辑内存草稿，点击保存时先按当前方向执行统一保存校验，校验通过后把设置与凭据写入持久化；
 * 写入成功后才替换运行时使用的已保存设置。离开页面未保存的草稿不会生效。
 *
 * 账号可用音色按当前草稿连接配置拉取，拉取结果只保留在页面内存；识别测试使用当前草稿启动一次
 * 识别会话，不修改已保存的识别开关与运行时默认配置。
 *
 * @param speechSettingsState 已保存的语音设置状态
 * @param credentialsState 已保存的语音凭据状态
 * @param accountVoicesClient 账号音色拉取客户端
 * @param recognitionController 语音识别运行时
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @author Joker.X
 */
internal abstract class AiSpeechSettingsViewModelBase(
    private val speechSettingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
    private val accountVoicesClient: AiSpeechAccountVoicesClient,
    private val recognitionController: AiSpeechRecognitionController,
    private val deepSeekProvider: AiDeepSeekSpeechProvider,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSpeechSettingsUiState>(AiSpeechSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSpeechSettingsUiState> = _uiState.asStateFlow()

    /** 已保存的语音设置，仅用于未保存修改判定。 */
    private val _savedSettings = MutableStateFlow(AiSpeechSettings())

    /** 已保存的语音凭据，仅用于未保存修改判定。 */
    private val _savedCredentials = MutableStateFlow(AiSpeechCredentials())

    /** 页面设置草稿。 */
    private val _settings = MutableStateFlow(AiSpeechSettings())

    /** 对外暴露的设置草稿。 */
    val settings: StateFlow<AiSpeechSettings> = _settings.asStateFlow()

    /** 页面凭据草稿。 */
    private val _credentials = MutableStateFlow(AiSpeechCredentials())

    /** 对外暴露的凭据草稿。 */
    val credentials: StateFlow<AiSpeechCredentials> = _credentials.asStateFlow()

    /** 草稿相对已保存设置是否存在未保存修改。 */
    val hasPendingChanges: StateFlow<Boolean> = combine(
        _settings,
        _credentials,
        _savedSettings,
        _savedCredentials,
    ) { draftSettings, draftCredentials, savedSettings, savedCredentials ->
        draftSettings != savedSettings || draftCredentials != savedCredentials
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 保存中标记。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存中状态。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 最近一次保存结果。 */
    private val _saveOutcome = MutableStateFlow<AiSpeechSaveOutcome?>(null)

    /** 对外暴露的最近一次保存结果。 */
    val saveOutcome: StateFlow<AiSpeechSaveOutcome?> = _saveOutcome.asStateFlow()

    /** 模型供应商中是否存在可复用的 DeepSeek 凭据。 */
    private val _hasProviderDeepSeekKey = MutableStateFlow(false)

    /** 对外暴露的 DeepSeek 凭据复用状态。 */
    val hasProviderDeepSeekKey: StateFlow<Boolean> = _hasProviderDeepSeekKey.asStateFlow()

    /** 账号可用音色弹层是否展示。 */
    private val _showAccountVoices = MutableStateFlow(false)

    /** 对外暴露的账号可用音色弹层展示状态。 */
    val showAccountVoices: StateFlow<Boolean> = _showAccountVoices.asStateFlow()

    /** 账号可用音色列表。 */
    private val _accountVoices = MutableStateFlow<List<AiAccountVoice>>(emptyList())

    /** 对外暴露的账号可用音色列表。 */
    val accountVoices: StateFlow<List<AiAccountVoice>> = _accountVoices.asStateFlow()

    /** 账号可用音色加载中标记。 */
    private val _accountVoicesLoading = MutableStateFlow(false)

    /** 对外暴露的账号可用音色加载中状态。 */
    val accountVoicesLoading: StateFlow<Boolean> = _accountVoicesLoading.asStateFlow()

    /** 账号可用音色加载失败。 */
    private val _accountVoicesFailure = MutableStateFlow<AiSpeechFailure?>(null)

    /** 对外暴露的账号可用音色加载失败。 */
    val accountVoicesFailure: StateFlow<AiSpeechFailure?> = _accountVoicesFailure.asStateFlow()

    /** 识别测试运行状态：只转发设置页发起并持有的会话，其他入口的状态对测试区表现为空闲。 */
    val recognitionState: StateFlow<AiRecognitionState> = combine(
        recognitionController.state,
        recognitionController.activeOwner,
    ) { state, owner ->
        if (owner == AiSpeechOwner.SPEECH_TEST) state else AiRecognitionState.Idle
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiRecognitionState.Idle)

    /** 识别测试的预检失败。 */
    private val _recognitionFailure = MutableStateFlow<AiSpeechFailure?>(null)

    /** 对外暴露的识别测试预检失败。 */
    val recognitionFailure: StateFlow<AiSpeechFailure?> = _recognitionFailure.asStateFlow()

    /** 识别测试最近一次识别文本。 */
    private val _recognitionResult = MutableStateFlow("")

    /** 对外暴露的最近一次识别文本。 */
    val recognitionResult: StateFlow<String> = _recognitionResult.asStateFlow()

    /** 账号音色拉取任务。 */
    private var accountVoicesJob: Job? = null

    /** 已加载的账号音色对应的服务商与 API Key，用于刷新判定。 */
    private var accountVoicesKey: Pair<AiTtsProvider, String>? = null

    init {
        loadSettings()
        // OSS 配置与 AccessKey 由独立页保存并立即生效，未修改这些字段的页面草稿跟随已保存值。
        viewModelScope.launch {
            speechSettingsState.settings.collect { saved ->
                syncSpeechOssDraft(_savedSettings.value, _settings.value, saved)?.let { (draft, baseline) ->
                    _settings.value = draft
                    _savedSettings.value = baseline
                }
            }
        }
        viewModelScope.launch {
            credentialsState.credentials.collect { saved ->
                syncSpeechOssCredentialsDraft(_savedCredentials.value, _credentials.value, saved)
                    ?.let { (draft, baseline) ->
                        _credentials.value = draft
                        _savedCredentials.value = baseline
                    }
            }
        }
        viewModelScope.launch {
            recognitionController.outcomes.collect { outcome ->
                if (outcome.owner == AiSpeechOwner.SPEECH_TEST) acceptRecognitionOutcome(outcome)
            }
        }
    }

    /** 接收识别测试结果。 */
    private fun acceptRecognitionOutcome(outcome: AiRecognitionOutcome) {
        _recognitionResult.value = outcome.text
    }

    /** 重新读取持久化设置，用于读取失败后的重试。 */
    fun onRetry() = loadSettings()

    /**
     * 更新语音设置草稿。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun updateSettings(transform: (AiSpeechSettings) -> AiSpeechSettings) {
        _settings.value = transform(_settings.value).normalized()
        _saveOutcome.value = null
    }

    /**
     * 更新单个凭据字段的草稿。
     *
     * @param field 凭据字段
     * @param value 凭据文本
     * @author Joker.X
     */
    fun updateCredential(field: AiSpeechCredentialField, value: String) {
        _credentials.value = _credentials.value.withValue(field, value)
        _saveOutcome.value = null
    }

    /**
     * 选择账号可用音色并写回当前播报服务商的草稿音色。
     *
     * @param voice 账号音色
     * @author Joker.X
     */
    fun selectAccountVoice(voice: AiAccountVoice) {
        val current = _settings.value
        updateSettings { AiSpeechModelCatalog.withVoice(current, current.ttsProvider, voice.id) }
        _showAccountVoices.value = false
    }

    /** 打开账号可用音色弹层，已有结果时直接展示，否则发起拉取。 */
    fun openAccountVoices() {
        _showAccountVoices.value = true
        val current = _settings.value
        val key = current.ttsProvider to keyFor(current.ttsProvider)
        if (_accountVoices.value.isNotEmpty() && key == accountVoicesKey) return
        refreshAccountVoices()
    }

    /** 关闭账号可用音色弹层并取消正在进行的拉取。 */
    fun dismissAccountVoices() {
        _showAccountVoices.value = false
        accountVoicesJob?.cancel()
        accountVoicesJob = null
        _accountVoicesLoading.value = false
    }

    /** 按当前草稿重新拉取账号可用音色。 */
    fun refreshAccountVoices() {
        accountVoicesJob?.cancel()
        val current = _settings.value
        val snapshotCredentials = _credentials.value
        accountVoicesKey = current.ttsProvider to keyFor(current.ttsProvider)
        _accountVoicesFailure.value = null
        _accountVoicesLoading.value = true
        accountVoicesJob = viewModelScope.launch {
            try {
                val voices = accountVoicesClient.fetch(current, snapshotCredentials)
                _accountVoices.value = voices
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _accountVoicesFailure.value = error.toSpeechFailure(ttsProvider = current.ttsProvider)
            } finally {
                _accountVoicesLoading.value = false
            }
        }
    }

    /** 开始一次使用当前草稿的识别测试。 */
    fun startRecognitionTest() {
        val current = _settings.value
        val resolved = deepSeekProvider.resolve(current, _credentials.value)
        val failureKey = firstMissingRecognitionKey(current, resolved.second)
        if (failureKey != null) {
            _recognitionResult.value = ""
            _recognitionFailure.value = AiSpeechFailure(
                AiSpeechErrorCode.CONFIGURATION,
                asrProvider = current.asrProvider,
                detail = "config_missing:" + failureKey,
            )
            return
        }
        _recognitionFailure.value = null
        _recognitionResult.value = ""
        viewModelScope.launch {
            recognitionController.startDraft(current, _credentials.value)
        }
    }

    /** 结束本次识别测试录音并等待结果，其他入口的识别不受影响。 */
    fun stopRecognitionTest() {
        if (recognitionController.activeOwner.value == AiSpeechOwner.SPEECH_TEST) recognitionController.stop()
    }

    /** 取消页面发起的识别测试并丢弃结果，其他入口的识别不受影响。 */
    fun cancelRecognitionTest() {
        if (recognitionController.activeOwner.value == AiSpeechOwner.SPEECH_TEST) recognitionController.cancel()
    }

    /** 清除测试失败提示。 */
    fun dismissRecognitionFailure() {
        _recognitionFailure.value = null
    }

    /**
     * 校验并保存当前页面方向的设置与凭据。
     *
     * @author Joker.X
     */
    fun onSave() {
        if (_saving.value) return
        val draftSettings = _settings.value
        val draftCredentials = _credentials.value
        _hasProviderDeepSeekKey.value = deepSeekProvider.providerConfig() != null
        try {
            validateSpeechSettingsForSave(
                settings = draftSettings,
                credentials = draftCredentials,
                synthesis = isSynthesisPage,
                hasProviderDeepSeekKey = _hasProviderDeepSeekKey.value,
            )
        } catch (error: AiSpeechFailure) {
            _saveOutcome.value = AiSpeechSaveOutcome.Failed(error)
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val result = persistDraft(draftSettings, draftCredentials)
            result.onSuccess { merged ->
                // 保存期间未再编辑的字段直接采用实际写入值，另一方向的旧草稿同步为最新已保存值；
                // 保存期间产生的新编辑保留为草稿并由未保存判定继续提示。
                if (_settings.value == draftSettings) _settings.value = merged.first
                if (_credentials.value == draftCredentials) _credentials.value = merged.second
                _savedSettings.value = merged.first
                _savedCredentials.value = merged.second
                // 保存期间的新编辑与落盘结果逐项比较，不依赖异步重算的未保存状态。
                val pendingAfterSave = _settings.value != merged.first || _credentials.value != merged.second
                _saveOutcome.value = AiSpeechSaveOutcome.Saved(pendingAfterSave)
            }.onFailure { error ->
                _saveOutcome.value = AiSpeechSaveOutcome.Failed(
                    AiSpeechFailure(
                        AiSpeechErrorCode.CONFIGURATION,
                        ttsProvider = if (isSynthesisPage) draftSettings.ttsProvider else null,
                        asrProvider = if (isSynthesisPage) null else draftSettings.asrProvider,
                        detail = error.message ?: "save_failed",
                    ),
                )
            }
            _saving.value = false
        }
    }

    /**
     * 持久化页面草稿。
     *
     * 只把当前方向的字段合并进最新已保存配置与凭据，另一方向的已保存值保持不变；
     * 成功时返回实际写入的完整设置与凭据，供页面同步已保存基线。
     *
     * @param draftSettings 页面设置草稿
     * @param draftCredentials 页面凭据草稿
     * @return 实际写入的完整设置与凭据
     * @author Joker.X
     */
    protected open suspend fun persistDraft(
        draftSettings: AiSpeechSettings,
        draftCredentials: AiSpeechCredentials,
    ): Result<Pair<AiSpeechSettings, AiSpeechCredentials>> = persistSpeechDraft(
        settingsState = speechSettingsState,
        credentialsState = credentialsState,
        direction = if (isSynthesisPage) AiSpeechEditDirection.SYNTHESIS else AiSpeechEditDirection.RECOGNITION,
        draftSettings = draftSettings,
        draftCredentials = draftCredentials,
    )

    /**
     * 当前页面是否为播报方向。
     *
     * @return 播报页为 true，识别页为 false
     * @author Joker.X
     */
    protected abstract val isSynthesisPage: Boolean

    /** 读取草稿中播报服务商当前生效的凭据。 */
    private fun keyFor(provider: AiTtsProvider): String {
        val key = when (provider) {
            AiTtsProvider.MINIMAX -> _credentials.value.minimaxTts
            AiTtsProvider.GEMINI -> _credentials.value.geminiTts
            else -> ""
        }
        return if (key.isNotBlank()) key.trim() else ""
    }

    /**
     * 识别测试前的字段预检。
     *
     * @param settings 草稿设置
     * @param credentials 已合并复用来源的草稿凭据
     * @return 首个缺失字段标识；系统识别或配置齐全时为 null
     */
    private fun firstMissingRecognitionKey(
        settings: AiSpeechSettings,
        credentials: AiSpeechCredentials,
    ): String? {
        val provider = settings.asrProvider
        if (provider == AiAsrProvider.SYSTEM) return null
        val field = provider.credentialField() ?: return null
        if (credentials.value(field).isBlank()) return "key_" + field.name.lowercase()
        return null
    }

    /** 读取持久化设置并初始化草稿与页面阶段。 */
    private fun loadSettings() {
        viewModelScope.launch {
            _uiState.value = AiSpeechSettingsUiState.Loading
            runCatching {
                speechSettingsState.awaitLoaded()
                credentialsState.awaitLoaded()
            }.onSuccess {
                val savedSettings = speechSettingsState.settings.value.normalized()
                val savedCredentials = credentialsState.credentials.value
                _savedSettings.value = savedSettings
                _savedCredentials.value = savedCredentials
                _settings.value = savedSettings
                _credentials.value = savedCredentials
                _hasProviderDeepSeekKey.value = deepSeekProvider.providerConfig() != null
                _saveOutcome.value = null
                _uiState.value = AiSpeechSettingsUiState.Success
            }.onFailure { _uiState.value = AiSpeechSettingsUiState.Error }
        }
    }
}
