package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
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
import com.joker.defthand.feature.ai.impl.runtime.voice.SpeechField
import com.joker.defthand.feature.ai.impl.runtime.voice.speechFormErrors
import com.joker.defthand.feature.ai.impl.runtime.voice.toSpeechFailure
import com.joker.defthand.feature.ai.impl.state.AiSpeechCredentialsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechEditDirection
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSpeechSettingsUiState
import com.joker.defthand.feature.ai.impl.state.persistSpeechDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 语音设置保存结果。
 *
 * @author Joker.X
 */
internal sealed interface AiSpeechSaveOutcome {

    /** 保存成功，提交快照已成为新的重置基准。 */
    data object Saved : AiSpeechSaveOutcome

    /** 保存失败，携带用于文案展示的语音异常。 */
    data class Failed(val failure: AiSpeechFailure) : AiSpeechSaveOutcome
}

/**
 * 方向独立的语音编辑草稿。
 * @property settings 服务商及参数
 * @property credentials 凭据输入
 */
internal data class SpeechDraft(
    val settings: AiSpeechSettings = AiSpeechSettings(),
    val credentials: AiSpeechCredentials = AiSpeechCredentials(),
) {
    /**
     * OSS 由独立页面持久化，校验与试录始终使用最新配置。
     * @param saved 当前已保存设置
     * @param keys 当前已保存凭据
     * @return 保留方向草稿的可执行配置
     */
    fun withStorage(saved: AiSpeechSettings, keys: AiSpeechCredentials): SpeechDraft = copy(
        settings = settings.copy(oss = saved.oss),
        credentials = credentials.copy(ossAccessKeyId = keys.ossAccessKeyId, ossAccessKeySecret = keys.ossAccessKeySecret),
    )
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
 * @param isSynthesisPage 是否编辑朗读配置
 * @param deepSeekProvider DeepSeek 模型供应商凭据复用来源
 * @author Joker.X
 */
internal abstract class AiSpeechSettingsViewModelBase(
    private val speechSettingsState: AiSpeechSettingsState,
    private val credentialsState: AiSpeechCredentialsState,
    private val accountVoicesClient: AiSpeechAccountVoicesClient,
    private val recognitionController: AiSpeechRecognitionController,
    private val deepSeekProvider: AiDeepSeekSpeechProvider,
    private val isSynthesisPage: Boolean,
) : BaseFormViewModel<SpeechDraft, SpeechField, AiSpeechFailure>(
    initial = SpeechDraft(),
    validator = { value ->
        val current = value.withStorage(speechSettingsState.settings.value, credentialsState.credentials.value)
        speechFormErrors(current.settings, current.credentials, isSynthesisPage, deepSeekProvider.providerConfig() != null)
    },
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<AiSpeechSettingsUiState>(AiSpeechSettingsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<AiSpeechSettingsUiState> = _uiState.asStateFlow()

    /** 独立页保存的存储配置不计入当前草稿的修改。 */
    val storage = speechSettingsState.settings.map { it.oss }
        .stateIn(viewModelScope, SharingStarted.Eagerly, speechSettingsState.settings.value.oss)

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
        // 独立存储页保存后只复验已提交的表单，不重建父草稿或修改重置基准。
        if (!isSynthesisPage) viewModelScope.launch {
            combine(storage, credentialsState.credentials) { oss, keys ->
                Triple(oss, keys.ossAccessKeyId, keys.ossAccessKeySecret)
            }.distinctUntilChanged().collect {
                if (checking.value && !saving.value) form.validate()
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
        if (saving.value) return
        form.update(draft.value.copy(settings = transform(draft.value.settings).normalized()))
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
        if (saving.value) return
        form.update(draft.value.copy(credentials = draft.value.credentials.withValue(field, value)))
        _saveOutcome.value = null
    }

    /**
     * 选择账号可用音色并写回当前播报服务商的草稿音色。
     *
     * @param voice 账号音色
     * @author Joker.X
     */
    fun selectAccountVoice(voice: AiAccountVoice) {
        if (saving.value) return
        val current = draft.value.settings
        updateSettings { AiSpeechModelCatalog.withVoice(current, current.ttsProvider, voice.id) }
        dismissAccountVoices()
    }

    /** 打开账号可用音色弹层，已有结果时直接展示，否则发起拉取。 */
    fun openAccountVoices() {
        if (saving.value) return
        _showAccountVoices.value = true
        val current = draft.value.settings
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
        if (saving.value || _accountVoicesLoading.value) return
        accountVoicesJob?.cancel()
        val current = draft.value.settings
        val snapshotCredentials = draft.value.credentials
        val key = current.ttsProvider to keyFor(current.ttsProvider)
        // 切换服务商或密钥后不展示上一账号的音色。
        if (accountVoicesKey != key) _accountVoices.value = emptyList()
        accountVoicesKey = key
        _accountVoicesFailure.value = null
        _accountVoicesLoading.value = true
        accountVoicesJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val voices = accountVoicesClient.fetch(current, snapshotCredentials)
                _accountVoices.value = voices
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _accountVoicesFailure.value = error.toSpeechFailure(ttsProvider = current.ttsProvider)
            } finally {
                if (accountVoicesJob == coroutineContext[Job]) _accountVoicesLoading.value = false
            }
        }
        accountVoicesJob?.start()
    }

    /** 开始一次使用当前草稿的识别测试。 */
    fun startRecognitionTest() {
        if (saving.value) return
        val snapshot = draft.value.withStorage(speechSettingsState.settings.value, credentialsState.credentials.value)
        val current = snapshot.settings
        val resolved = deepSeekProvider.resolve(current, snapshot.credentials)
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
            recognitionController.startDraft(current, snapshot.credentials)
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

    /** @return 按页面顺序排列的首个错误字段 */
    fun onSave(): SpeechField? {
        if (saving.value) return null
        _hasProviderDeepSeekKey.value = deepSeekProvider.providerConfig() != null
        _saveOutcome.value = null
        return save()
    }

    /** 重置方向草稿及其保存提示。 */
    override fun restore() {
        super.restore()
        _saveOutcome.value = null
        _recognitionFailure.value = null
    }

    /**
     * 合并当前方向并采用实际写入的基准。
     * @param snapshot 提交快照
     * @return 实际保存配置
     */
    override suspend fun persist(snapshot: SpeechDraft): SpeechDraft {
        val (settings, credentials) = persistDraft(snapshot.settings, snapshot.credentials).getOrThrow()
        return SpeechDraft(settings, credentials)
    }

    /**
     * 保留保存反馈，失败时允许在原草稿上重试。
     * @param result 保存结果
     */
    override fun onResult(result: Result<SpeechDraft>) {
        _saveOutcome.value = result.fold(
            onSuccess = { AiSpeechSaveOutcome.Saved },
            onFailure = { error ->
                AiSpeechSaveOutcome.Failed(
                    AiSpeechFailure(
                        AiSpeechErrorCode.CONFIGURATION,
                        ttsProvider = if (isSynthesisPage) draft.value.settings.ttsProvider else null,
                        asrProvider = if (isSynthesisPage) null else draft.value.settings.asrProvider,
                        detail = error.message ?: "save_failed",
                    ),
                )
            },
        )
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

    /** 读取草稿中播报服务商当前生效的凭据。 */
    private fun keyFor(provider: AiTtsProvider): String {
        val key = when (provider) {
            AiTtsProvider.MINIMAX -> draft.value.credentials.minimaxTts
            AiTtsProvider.GEMINI -> draft.value.credentials.geminiTts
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
                form.load(SpeechDraft(savedSettings, savedCredentials))
                _hasProviderDeepSeekKey.value = deepSeekProvider.providerConfig() != null
                _saveOutcome.value = null
                _uiState.value = AiSpeechSettingsUiState.Success
            }.onFailure { _uiState.value = AiSpeechSettingsUiState.Error }
        }
    }
}
