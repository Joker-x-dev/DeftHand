package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderConfigIssue
import com.joker.defthand.feature.ai.impl.model.ProviderConfigParseResult
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice
import com.joker.defthand.feature.ai.impl.model.customBodyError
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.ProviderCredentialRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.openProviderAccountLink
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.RemoteModelCatalogRepository
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.ProviderEditorUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 供应商连接表单页 ViewModel。
 *
 * 表单负责名称、线协议、认证方式、地址、密钥、自定义请求字段、当前模型选择与模型级参数及启用
 * 状态。页面阶段由 [uiState] 承载，草稿、模型候选、保存、连接测试与账号登录状态均为独立状态流。
 *
 * @param navKey 导航参数
 * @param providerConfigRepository 供应商配置仓库
 * @param credentialRepository 订阅账号登录仓库
 * @param remoteCatalogRepository 远端模型目录仓库
 * @param settingsState AI 设置状态
 * @param agentDefaultsState 新建配置默认值
 */
@HiltViewModel(assistedFactory = ProviderEditorViewModel.Factory::class)
internal class ProviderEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ProviderEditor,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val credentialRepository: ProviderCredentialRepository,
    private val remoteCatalogRepository: RemoteModelCatalogRepository,
    private val settingsState: AiSettingsState,
    private val agentDefaultsState: AiAgentDefaultsState,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ProviderEditorUiState>(ProviderEditorUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ProviderEditorUiState> = _uiState.asStateFlow()

    /** 是否为新增模式。 */
    val isNew: Boolean = navKey.configId.isEmpty()

    /** 表单草稿可变状态源。 */
    private val _draft = MutableStateFlow(ProviderConfigDraft())

    /** 对外暴露的表单草稿。 */
    val draft: StateFlow<ProviderConfigDraft> = _draft.asStateFlow()

    /** 打开表单时的初始草稿，用于认证方式切回时恢复。 */
    private var originalDraft: ProviderConfigDraft = ProviderConfigDraft()

    /** 保存进行中可变状态源。 */
    private val _isSaving = MutableStateFlow(false)

    /** 对外暴露的保存进行中标记。 */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    /** 连接测试进行中可变状态源。 */
    private val _isTesting = MutableStateFlow(false)

    /** 对外暴露的连接测试进行中标记。 */
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    /** 表单内提示可变状态源。 */
    private val _notice = MutableStateFlow<ProviderFormNotice?>(null)

    /** 对外暴露的表单内提示。 */
    val notice: StateFlow<ProviderFormNotice?> = _notice.asStateFlow()

    /** 草稿校验错误位置可变状态源，key 为字段名。 */
    private val _fieldErrors = MutableStateFlow<Map<String, String>>(emptyMap())

    /** 对外暴露的字段级校验错误。 */
    val fieldErrors: StateFlow<Map<String, String>> = _fieldErrors.asStateFlow()

    /** 订阅账号可变状态源。 */
    private val _account = MutableStateFlow<ProviderAccountSummary?>(null)

    /** 对外暴露的订阅账号摘要。 */
    val account: StateFlow<ProviderAccountSummary?> = _account.asStateFlow()

    /** 账号登录阶段可变状态源。 */
    private val _loginPhase = MutableStateFlow<ProviderLoginPhase>(ProviderLoginPhase.IDLE)

    /** 对外暴露的账号登录阶段。 */
    val loginPhase: StateFlow<ProviderLoginPhase> = _loginPhase.asStateFlow()

    /** 账号登录提示可变状态源。 */
    private val _loginPrompt = MutableStateFlow<ProviderLoginPrompt?>(null)

    /** 对外暴露的待完成授权提示。 */
    val loginPrompt: StateFlow<ProviderLoginPrompt?> = _loginPrompt.asStateFlow()

    /** 账号状态说明可变状态源。 */
    private val _loginMessage = MutableStateFlow<String?>(null)

    /** 对外暴露的账号状态说明。 */
    val loginMessage: StateFlow<String?> = _loginMessage.asStateFlow()

    /** 当前订阅登录取消控制器。 */
    private var loginControl: CoordinatedRunControl? = null

    /** 登录流程代次，用于丢弃过期回调。 */
    private var loginGeneration = 0L

    /** 已拉取的模型标识候选可变状态源。 */
    private val _models = MutableStateFlow<List<String>>(emptyList())

    /** 对外暴露的模型标识候选，供表单模型选择使用。 */
    val models: StateFlow<List<String>> = _models.asStateFlow()

    /** 模型列表拉取中可变状态源。 */
    private val _isFetchingModels = MutableStateFlow(false)

    /** 对外暴露的模型列表拉取中标记。 */
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    /** 最近一次拉取或已保存的模型元数据，用于选择模型后的元数据继承。 */
    private var catalogModels: List<ProviderModel> = emptyList()

    /** 正在编辑的连接标识，新增时为仓库待分配为空。 */
    private var connectionId: String = navKey.configId

    /** 新建配置使用的自动压缩默认值。 */
    private var autoCompactionDefault: Boolean = true

    init {
        prepareDraft()
    }

    /** 读取失败后的重试。 */
    fun onRetry() {
        prepareDraft()
    }

    /** 更新配置名称。 */
    fun onNameChange(value: String) = updateDraft { it.copy(providerName = value) }

    /** 更新线协议，内置官方地址按目标协议替换，搜索开关按能力收敛。 */
    fun onProtocolChange(next: ApiProtocol) = updateDraft { current ->
        current.withProtocol(next, current.providerId.takeIf { BuiltinProviders.providerById(it)?.isBuiltIn == true })
    }

    /** 更新接口地址。 */
    fun onBaseUrlChange(value: String) = updateDraft { it.copy(baseUrl = value) }

    /** 更新 API Key。 */
    fun onApiKeyChange(value: String) = updateDraft { it.copy(apiKey = value) }

    /** 更新认证方式，订阅方式绑定官方地址与协议。 */
    fun onAuthModeChange(mode: String) {
        updateDraft { it.withAuthMode(mode, originalDraft) }
        refreshAccount()
    }

    /** 更新 Vertex AI 项目标识。 */
    fun onVertexProjectChange(value: String) = updateDraft { it.copy(vertexProject = value) }

    /** 更新 Vertex AI 地域。 */
    fun onVertexLocationChange(value: String) = updateDraft { it.copy(vertexLocation = value) }

    /** 更新 Anthropic 协议版本。 */
    fun onAnthropicVersionChange(value: String) = updateDraft { it.copy(anthropicVersion = value) }

    /** 更新托管联网搜索开关。 */
    fun onWebSearchChange(enabled: Boolean) = updateDraft { it.copy(hostedWebSearchEnabled = enabled) }

    /** 追加一个空的请求头。 */
    fun onAddHeader() = updateDraft { it.copy(customHeaders = it.customHeaders + ProviderCustomHeader("", "")) }

    /** 删除指定位置请求头。 */
    fun onRemoveHeader(index: Int) = updateDraft { it.copy(customHeaders = it.customHeaders.filterIndexed { i, _ -> i != index }) }

    /** 更新指定位置请求头名称。 */
    fun onHeaderNameChange(index: Int, value: String) = updateHeader(index) { it.copy(name = value) }

    /** 更新指定位置请求头取值。 */
    fun onHeaderValueChange(index: Int, value: String) = updateHeader(index) { it.copy(value = value) }

    /** 更新自定义请求体 JSON 文本。 */
    fun onCustomBodyChange(value: String) = updateDraft { it.copy(customBodyJson = value) }

    /** 将合法 JSON 请求体格式化为缩进文本。 */
    fun onFormatCustomBody() = updateDraft { current ->
        val parsed = current.customBodyParsed
        if (parsed is com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec.ParseResult.Valid) {
            current.copy(customBodyJson = com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec.formatJsonObject(parsed.entries))
        } else {
            current
        }
    }

    /** 更新当前模型标识并继承已保存模型或远端预设的模型级取值。 */
    fun onSelectModel(value: String) {
        val trimmed = value.trim()
        val stored = providerConfigRepository.configs.value.firstOrNull { it.configId == _draft.value.configId }
        val existing = stored?.models?.firstOrNull { it.modelId.equals(trimmed, ignoreCase = true) }
        val preset = catalogModels.firstOrNull { it.modelId.equals(trimmed, ignoreCase = true) }
        updateDraft { it.selectingModel(trimmed, existing, preset) }
    }

    /** 拉取当前连接可用的模型目录，填充模型候选列表。 */
    fun onFetchModels() {
        if (_isFetchingModels.value) return
        val current = _draft.value
        val config = when (val parsed = current.toConfig(baseConfig(), requireModel = false, modelPreset = presetFor(current.model))) {
            is ProviderConfigParseResult.Failure -> {
                applyValidationFailure(parsed)
                return
            }
            is ProviderConfigParseResult.Success -> parsed.config
        }
        viewModelScope.launch {
            _isFetchingModels.value = true
            try {
                withContext(Dispatchers.IO) {
                    remoteCatalogRepository.fetchModels(config, current.model.trim().takeIf { it.isNotEmpty() })
                }.onSuccess { fetched ->
                    catalogModels = (fetched + catalogModels.filter { it in config.models }).distinctBy { it.modelId.lowercase() }
                    val existingIds = config.models.map { it.modelId }
                    _models.value = (existingIds + fetched.map { it.modelId }).distinctBy { it.lowercase() }
                    _notice.value = if (fetched.isEmpty()) {
                        ProviderFormNotice(string(AiImplRes.string.ai_provider_model_fetch_failure_hint), false)
                    } else {
                        null
                    }
                }.onFailure {
                    _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_model_fetch_failure_hint), false)
                }
            } finally {
                _isFetchingModels.value = false
            }
        }
    }

    /** 更新当前模型上下文窗口覆写，仅保留数字字符。 */
    fun onContextWindowChange(value: String) = updateDraft { it.copy(contextWindow = value.filter(Char::isDigit)) }

    /** 更新当前模型最大输出 Token 覆写，仅保留数字字符。 */
    fun onMaxOutputTokensChange(value: String) = updateDraft { it.copy(maxOutputTokens = value.filter(Char::isDigit)) }

    /** 更新当前模型是否支持图片输入。 */
    fun onSupportsVisionChange(enabled: Boolean) = updateDraft { it.copy(supportsVision = enabled) }

    /** 更新思考开关；强制思考的模型不可关闭。 */
    fun onThinkingChange(enabled: Boolean) {
        if (!enabled && _draft.value.thinkingLocked) return
        updateDraft { draft ->
            if (!enabled) {
                draft.copy(thinkingEnabled = false, reasoningEffort = ReasoningEffort.OFF)
            } else {
                val preferred = draft.reasoningCapabilities?.defaultEffort
                val effort = preferred?.takeIf { it.enablesReasoning } ?: ReasoningEffort.DEFAULT
                draft.copy(thinkingEnabled = true, reasoningEffort = effort)
            }
        }
    }

    /** 更新思考强度；OFF 同步关闭思考，强制思考的模型不接受关闭。 */
    fun onReasoningEffortChange(effort: ReasoningEffort) {
        if (!effort.enablesReasoning && _draft.value.thinkingLocked) return
        updateDraft { draft -> draft.copy(thinkingEnabled = effort.enablesReasoning, reasoningEffort = effort) }
    }

    /** 更新当前模型的线协议覆写。 */
    fun onModelProtocolOverrideChange(value: String) = updateDraft { draft ->
        draft.copy(modelProtocolOverride = ApiProtocol.normalizeOverride(value)?.wireId.orEmpty())
    }

    /** 更新当前模型的接口地址覆写。 */
    fun onModelBaseUrlOverrideChange(value: String) = updateDraft { it.copy(modelBaseUrlOverride = value) }

    /** 更新系统提示。 */
    fun onSystemPromptChange(value: String) = updateDraft { it.copy(systemPrompt = value) }

    /** 更新启用状态。 */
    fun onEnabledChange(enabled: Boolean) = updateDraft { it.copy(enabled = enabled) }

    /** 发起订阅账号登录并同步模型目录。 */
    fun onLogin() {
        if (_loginPhase.value != ProviderLoginPhase.IDLE) return
        val authMode = _draft.value.authMode
        if (!ProviderAuthModes.isOAuth(authMode)) return
        if (!_draft.value.accountLoginSupported) {
            _loginMessage.value = string(AiImplRes.string.ai_provider_login_unavailable)
            return
        }
        val saved = persistDraftForLogin() ?: return
        val control = CoordinatedRunControl()
        loginControl = control
        val attempt = ++loginGeneration
        _loginPhase.value = ProviderLoginPhase.SAVING
        _loginMessage.value = null
        _loginPrompt.value = null
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    if (saved.configId.isEmpty()) {
                        val added = providerConfigRepository.addConfig(saved).getOrThrow()
                        connectionId = added.configId
                        _draft.value = _draft.value.copy(configId = added.configId)
                    } else {
                        providerConfigRepository.updateConfig(saved).getOrThrow()
                    }
                    _loginPhase.value = ProviderLoginPhase.AUTHORIZING
                    val summary = credentialRepository.login(connectionId, authMode, control) { prompt ->
                        if (loginGeneration == attempt && !control.isCancelled) _loginPrompt.value = prompt
                    }
                    _account.value = summary
                    _loginPrompt.value = null
                    _loginPhase.value = ProviderLoginPhase.SYNCING
                    syncModels(connectionId, authMode)
                }
            }
            if (loginGeneration == attempt) {
                result.onFailure { error ->
                    if (!control.isCancelled && error !is java.util.concurrent.CancellationException) {
                        _loginMessage.value = string(AiImplRes.string.ai_provider_login_failed)
                    }
                }.onSuccess { count ->
                    syncDraftAfterSync()
                    _loginMessage.value = string(AiImplRes.string.ai_provider_login_synced, count)
                }
                loginControl = null
                _loginPhase.value = ProviderLoginPhase.IDLE
                _loginPrompt.value = null
            }
        }
    }

    /** 取消进行中的账号登录。 */
    fun onCancelLogin() {
        loginGeneration++
        loginControl?.cancel()
        loginControl = null
        _loginPhase.value = ProviderLoginPhase.IDLE
        _loginPrompt.value = null
        _loginMessage.value = null
    }

    /** 断开订阅账号，清除本地令牌并尽力撤销远端令牌。 */
    fun onDisconnect() {
        if (_loginPhase.value != ProviderLoginPhase.IDLE) return
        val authMode = _draft.value.authMode
        if (!ProviderAuthModes.isOAuth(authMode)) return
        val control = CoordinatedRunControl()
        _loginPhase.value = ProviderLoginPhase.DISCONNECTING
        _loginMessage.value = null
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val revoked = credentialRepository.disconnect(connectionId, authMode, control)
                    if (revoked == false) {
                        string(AiImplRes.string.ai_provider_logout_unconfirmed)
                    } else {
                        string(AiImplRes.string.ai_provider_logout_done)
                    }
                }
            }
            result.onSuccess { message -> _account.value = null; _loginMessage.value = message }
                .onFailure { _loginMessage.value = string(AiImplRes.string.ai_provider_logout_failed) }
            _loginPhase.value = ProviderLoginPhase.IDLE
        }
    }

    /** 打开订阅账号的用量管理页面，地址由服务商官方网页决定。 */
    fun onManageUsage() {
        val target = if (_draft.value.authMode == ProviderAuthModes.XAI_GROK) "https://accounts.x.ai" else "https://chatgpt.com"
        openProviderAccountLink(target)?.let { _loginMessage.value = it }
    }

    /** 打开待完成的浏览器授权链接。 */
    fun onOpenBrowser() {
        val url = _loginPrompt.value?.authorizationUrl ?: return
        openProviderAccountLink(url)?.let { _loginMessage.value = it }
    }

    /** 测试当前草稿的连接：Vertex AI 使用 token 计数探测，其余协议拉取模型目录。 */
    fun onTestConnection() {
        if (_isTesting.value) return
        val draft = _draft.value
        // 测试沿用当前连接标识，使已登录的订阅账号能读取绑定在此连接上的凭据。
        val config = when (val parsed = draft.toConfig(baseConfig(), requireModel = false, modelPreset = presetFor(draft.model))) {
            is ProviderConfigParseResult.Failure -> {
                applyValidationFailure(parsed)
                return
            }
            is ProviderConfigParseResult.Success -> parsed.config
        }
        viewModelScope.launch {
            _isTesting.value = true
            _notice.value = null
            try {
                withContext(Dispatchers.IO) {
                    remoteCatalogRepository.testConnection(config, draft.model.trim().takeIf { it.isNotEmpty() })
                }.onSuccess { AppSnackbar.show(AiImplRes.string.ai_provider_test_success) }
                    .onFailure {
                        _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_test_failure_hint), success = false)
                    }
            } finally {
                _isTesting.value = false
            }
        }
    }

    /** 校验草稿与当前模型覆写，写入配置并按保存结果返回列表。 */
    fun onSave() {
        if (_isSaving.value) return
        val current = _draft.value
        val base = baseConfig()
        when (val parsed = current.toConfig(base, modelPreset = presetFor(current.model))) {
            is ProviderConfigParseResult.Failure -> applyValidationFailure(parsed)
            is ProviderConfigParseResult.Success -> viewModelScope.launch {
                _isSaving.value = true
                val config = parsed.config
                val result = if (config.configId.isEmpty()) {
                    providerConfigRepository.addConfig(config).map { }
                } else {
                    providerConfigRepository.updateConfig(config)
                }
                result.onSuccess {
                    settingsState.updateUseLocalModel(false)
                    com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState.reset()
                    AppSnackbar.show(AiImplRes.string.ai_provider_saved)
                    navigateBack()
                }.onFailure {
                    _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_save_failed), false)
                }
                _isSaving.value = false
            }
        }
    }

    /**
     * 应用字段级校验失败。
     *
     * @param failure 校验失败结果
     */
    private fun applyValidationFailure(failure: ProviderConfigParseResult.Failure) {
        val detail = failure.detail
        when (failure.issue) {
            ProviderConfigIssue.CUSTOM_BODY_INVALID -> {
                val parsed = _draft.value.customBodyParsed
                val message = if (parsed is com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec.ParseResult.Invalid) {
                    customBodyError(parsed.error)
                } else detail
                _fieldErrors.value = mapOf("customBody" to (message ?: string(AiImplRes.string.ai_provider_custom_body_invalid)))
                _notice.value = ProviderFormNotice(message ?: string(AiImplRes.string.ai_provider_custom_body_invalid), false)
            }
            ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> {
                _fieldErrors.value = mapOf("headers" to (detail ?: string(AiImplRes.string.ai_provider_err_headers)))
                _notice.value = ProviderFormNotice(detail ?: string(AiImplRes.string.ai_provider_err_headers), false)
            }
            else -> {
                val message = detail ?: string(failure.issue.messageRes())
                _fieldErrors.value = when (failure.issue) {
                    ProviderConfigIssue.VERTEX_INVALID -> mapOf("vertex" to message)
                    ProviderConfigIssue.API_KEY_MISSING -> mapOf("apiKey" to message)
                    ProviderConfigIssue.MODEL_MISSING -> mapOf("model" to message)
                    ProviderConfigIssue.CONTEXT_WINDOW_INVALID -> mapOf("contextWindow" to message)
                    ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID -> mapOf("maxOutputTokens" to message)
                    ProviderConfigIssue.MODEL_BASE_URL_INVALID -> mapOf("modelBaseUrlOverride" to message)
                    else -> emptyMap()
                }
                _notice.value = ProviderFormNotice(message, false)
            }
        }
    }

    /** 水合默认值后准备草稿与已有模型候选。 */
    private fun prepareDraft() {
        viewModelScope.launch {
            agentDefaultsState.awaitHydrated()
            autoCompactionDefault = agentDefaultsState.autoCompactionEnabled.value
            val stored = providerConfigRepository.configs.value.firstOrNull { it.configId == navKey.configId }
            val resolved = if (navKey.configId.isEmpty()) {
                val customName = string(AiImplRes.string.ai_provider_custom)
                val profiles = providerProfiles(customName)
                val profile = profiles.firstOrNull { it.id == navKey.providerId } ?: profiles.first()
                ProviderConfigDraft.fromProfile(profile).withThinkingDefault(agentDefaultsState.thinkingEnabled.value)
            } else {
                stored?.let(ProviderConfigDraft::fromConfig)
            }
            if (resolved == null) {
                _uiState.value = ProviderEditorUiState.Error
                return@launch
            }
            originalDraft = resolved
            _draft.value = resolved
            catalogModels = stored?.models.orEmpty()
            _models.value = stored?.models.orEmpty().map { it.modelId }.distinctBy { it.lowercase() }
            _uiState.value = ProviderEditorUiState.Success
            refreshAccount()
        }
    }

    /** 刷新订阅账号状态。 */
    private fun refreshAccount() {
        val draft = _draft.value
        if (!ProviderAuthModes.isOAuth(draft.authMode) || connectionId.isEmpty()) {
            _account.value = null
            return
        }
        val mode = draft.authMode
        viewModelScope.launch {
            _account.value = runCatching { withContext(Dispatchers.IO) { credentialRepository.account(connectionId, mode) } }.getOrNull()
        }
    }

    /** 登录前保存连接表单，使凭据绑定到稳定连接标识。 */
    private fun persistDraftForLogin(): AiProviderConfig? {
        val base = baseConfig()
        val current = _draft.value
        return when (val parsed = current.toConfig(base, requireModel = false, modelPreset = presetFor(current.model))) {
            is ProviderConfigParseResult.Failure -> {
                applyValidationFailure(parsed)
                null
            }
            is ProviderConfigParseResult.Success -> parsed.config
        }
    }

    /**
     * 登录后同步远端模型到该连接。
     *
     * @param configId 连接标识
     * @param authMode 发起登录时的认证方式
     * @return 同步的模型数量
     */
    private suspend fun syncModels(configId: String, authMode: String): Int {
        val config = providerConfigRepository.configs.value.firstOrNull { it.configId == configId }
            ?: error("服务商连接不存在")
        if (config.authMode != authMode) error("服务商登录方式已变更，请重新拉取模型")
        val models = remoteCatalogRepository.fetchModels(config).getOrThrow()
        providerConfigRepository.importModels(configId, models, selectFirst = config.models.isEmpty()).getOrThrow()
        return models.size
    }

    /** 登录同步模型后刷新草稿中的当前模型与候选列表。 */
    private fun syncDraftAfterSync() {
        val stored = providerConfigRepository.configs.value.firstOrNull { it.configId == connectionId } ?: return
        val active = stored.activeModel ?: return
        _draft.value = _draft.value.selectingModel(active.modelId, existing = active)
        catalogModels = stored.models
        _models.value = stored.models.map { it.modelId }.distinctBy { it.lowercase() }
    }

    /**
     * 按模型标识查找最近的远端或已保存模型元数据。
     *
     * @param modelId 模型标识
     * @return 匹配的模型元数据或 null
     */
    private fun presetFor(modelId: String): ProviderModel? {
        val id = modelId.trim()
        if (id.isEmpty()) return null
        return catalogModels.firstOrNull { it.modelId.equals(id, ignoreCase = true) }
            ?: providerConfigRepository.configs.value.firstOrNull { it.configId == _draft.value.configId }
                ?.models?.firstOrNull { it.modelId.equals(id, ignoreCase = true) }
    }

    /** 读取当前已持久化配置作为未展示字段来源。 */
    private fun baseConfig(): AiProviderConfig = providerConfigRepository.configs.value
        .firstOrNull { it.configId == _draft.value.configId }
        ?: AiProviderConfig(configId = _draft.value.configId, autoCompactionEnabled = autoCompactionDefault)

    /**
     * 更新指定位置请求头。
     *
     * @param index 下标
     * @param transform 变换
     */
    private inline fun updateHeader(index: Int, transform: (ProviderCustomHeader) -> ProviderCustomHeader) {
        updateDraft { draft ->
            if (index !in draft.customHeaders.indices) return@updateDraft draft
            draft.copy(customHeaders = draft.customHeaders.mapIndexed { i, item -> if (i == index) transform(item) else item })
        }
    }

    /**
     * 以变换方式更新草稿并清除上一次提示。
     *
     * @param transform 草稿变换
     */
    private inline fun updateDraft(transform: (ProviderConfigDraft) -> ProviderConfigDraft) {
        _draft.value = transform(_draft.value)
        _notice.value = null
        _fieldErrors.value = emptyMap()
    }

    /**
     * 解析字符串资源。
     *
     * @param resId 字符串资源 ID
     * @param formatArgs 格式化参数
     * @return 解析后的文本
     */
    private fun string(@StringRes resId: Int, vararg formatArgs: Any): String =
        AppRuntimeContext.application.getString(resId, *formatArgs)

    /** 供应商表单页 ViewModel 工厂。 */
    @AssistedFactory
    interface Factory {
        /**
         * 创建表单页 ViewModel。
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         */
        fun create(navKey: AiRoutes.ProviderEditor): ProviderEditorViewModel
    }
}

/**
 * 订阅账号登录阶段。
 */
internal enum class ProviderLoginPhase { IDLE, SAVING, AUTHORIZING, SYNCING, DISCONNECTING }

/**
 * 校验失败原因对应的提示文案资源。
 *
 * @return 字符串资源 ID
 */
@StringRes
private fun ProviderConfigIssue.messageRes(): Int = when (this) {
    ProviderConfigIssue.NAME_MISSING -> AiImplRes.string.ai_provider_err_name
    ProviderConfigIssue.BASE_URL_MISSING -> AiImplRes.string.ai_provider_err_base_url
    ProviderConfigIssue.BASE_URL_INVALID -> AiImplRes.string.ai_provider_err_base_url_invalid
    ProviderConfigIssue.MODEL_MISSING -> AiImplRes.string.ai_provider_err_model
    ProviderConfigIssue.API_KEY_MISSING -> AiImplRes.string.ai_provider_err_api_key
    ProviderConfigIssue.CONTEXT_WINDOW_INVALID -> AiImplRes.string.ai_provider_err_context_window
    ProviderConfigIssue.MAX_OUTPUT_TOKENS_INVALID -> AiImplRes.string.ai_provider_err_max_output
    ProviderConfigIssue.MODEL_BASE_URL_INVALID -> AiImplRes.string.ai_provider_err_model_base_url
    ProviderConfigIssue.CUSTOM_HEADERS_INVALID -> AiImplRes.string.ai_provider_err_headers
    ProviderConfigIssue.CUSTOM_BODY_INVALID -> AiImplRes.string.ai_provider_custom_body_invalid
    ProviderConfigIssue.VERTEX_INVALID -> AiImplRes.string.ai_provider_err_vertex
}
