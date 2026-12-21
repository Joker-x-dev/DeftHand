package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.BuiltinProviders
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderConfigParseResult
import com.joker.defthand.feature.ai.impl.model.ProviderEditorField
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.model.validateProviderDraft
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.ProviderCredentialRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.openProviderAccountLink
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.CoordinatedRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.RemoteModelCatalogRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.throwIfCancelled
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 供应商编辑页的独占操作。 */
internal enum class ProviderAction : FormActionKey {
    /** 探测当前连接。 */
    Test,
    /** 拉取远端模型。 */
    Fetch,
}

/**
 * 供应商连接表单页 ViewModel。
 *
 * 表单负责名称、线协议、认证方式、地址、密钥、自定义请求字段、当前模型选择与模型级参数。
 * 页面阶段由 [uiState] 承载，草稿、模型候选、保存、连接测试与账号登录状态均为独立状态流。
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
) : BaseFormViewModel<ProviderConfigDraft, ProviderEditorField, String>(
    initial = ProviderConfigDraft(),
    validator = { draft -> validateProviderDraft(draft) },
) {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ProviderEditorUiState>(ProviderEditorUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ProviderEditorUiState> = _uiState.asStateFlow()

    /** 是否为新增模式。 */
    val isNew: Boolean = navKey.configId.isEmpty()

    /** 打开表单时的初始草稿，用于认证方式切回时恢复。 */
    private var originalDraft: ProviderConfigDraft = ProviderConfigDraft()

    /** 表单内提示可变状态源。 */
    private val _notice = MutableStateFlow<ProviderFormNotice?>(null)

    /** 对外暴露的表单内提示。 */
    val notice: StateFlow<ProviderFormNotice?> = _notice.asStateFlow()

    /** 非保存动作的字段错误。 */
    private val actionErrors = MutableStateFlow<Map<ProviderEditorField, String>>(emptyMap())

    /** 合并保存校验与连接测试等动作的字段错误。 */
    val fieldErrors: StateFlow<Map<ProviderEditorField, String>> =
        combine(errors, actionErrors) { formErrors, action -> formErrors + action }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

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

    /** 已保存的行从零编号，新行使用独立的递减序列，删除后不复用。 */
    private var nextHeaderId = -1

    /** 追加一个空的请求头。 */
    fun onAddHeader() = updateDraft { current ->
        val id = nextHeaderId--
        current.copy(headerRows = current.headerRows + (id to ProviderCustomHeader("", "")))
    }

    /**
     * 删除请求头。
     * @param id 行标识
     */
    fun onRemoveHeader(id: Int) = updateDraft { it.copy(headerRows = it.headerRows - id) }

    /**
     * 更新请求头名称。
     * @param id 行标识
     * @param value 请求头名称
     */
    fun onHeaderNameChange(id: Int, value: String) = updateDraft { it.updateHeader(id) { row -> row.copy(name = value) } }

    /**
     * 更新请求头取值。
     * @param id 行标识
     * @param value 请求头取值
     */
    fun onHeaderValueChange(id: Int, value: String) = updateDraft { it.updateHeader(id) { row -> row.copy(value = value) } }

    /** 更新自定义请求体。 */
    fun onCustomBodyChange(value: String) = updateDraft { it.copy(customBodyJson = value) }

    /** 将合法 JSON 请求体格式化为缩进文本。 */
    fun onFormatCustomBody() = updateDraft { current ->
        val parsed = current.customBodyParsed
        if (parsed is ProviderCustomBodyCodec.ParseResult.Valid) {
            current.copy(customBodyJson = ProviderCustomBodyCodec.formatJsonObject(parsed.entries))
        } else {
            current
        }
    }

    /** 更新当前模型标识并继承已保存模型或远端预设的模型级取值。 */
    fun onSelectModel(value: String) {
        val trimmed = value.trim()
        val stored = providerConfigRepository.configs.value.firstOrNull { it.configId == draft.value.configId }
        val existing = stored?.models?.firstOrNull { it.modelId.equals(trimmed, ignoreCase = true) }
        val preset = catalogModels.firstOrNull { it.modelId.equals(trimmed, ignoreCase = true) }
        updateDraft { it.selectingModel(trimmed, existing, preset) }
    }

    /** 拉取当前连接可用的模型目录，填充模型候选列表。 */
    fun onFetchModels() {
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return
        val current = draft.value
        val config = configForAction() ?: return
        launchFormAction(ProviderAction.Fetch) {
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
        if (!enabled && draft.value.thinkingLocked) return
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
        if (!effort.enablesReasoning && draft.value.thinkingLocked) return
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

    /** 发起订阅账号登录并同步模型目录。 */
    fun onLogin() {
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return
        val authMode = draft.value.authMode
        if (!ProviderAuthModes.isOAuth(authMode)) return
        if (!draft.value.accountLoginSupported) {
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
                        control.throwIfCancelled()
                        connectionId = added.configId
                        form.load(draft.value.copy(configId = added.configId))
                    } else {
                        providerConfigRepository.updateConfig(saved).getOrThrow()
                        control.throwIfCancelled()
                        form.load(draft.value)
                    }
                    _loginPhase.value = ProviderLoginPhase.AUTHORIZING
                    val summary = credentialRepository.login(connectionId, authMode, control) { prompt ->
                        if (loginGeneration == attempt && !control.isCancelled) _loginPrompt.value = prompt
                    }
                    control.throwIfCancelled()
                    _account.value = summary
                    _loginPrompt.value = null
                    _loginPhase.value = ProviderLoginPhase.SYNCING
                    syncModels(connectionId, authMode)
                }
            }
            if (loginGeneration == attempt) {
                result.onFailure { error ->
                    if (!control.isCancelled && error !is CancellationException) {
                        _loginMessage.value = string(AiImplRes.string.ai_provider_login_failed)
                    }
                }.onSuccess { count ->
                    syncDraftAfterSync()
                    actionErrors.value = emptyMap()
                    _notice.value = null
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
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return
        val authMode = draft.value.authMode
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
        val target = if (draft.value.authMode == ProviderAuthModes.XAI_GROK) "https://accounts.x.ai" else "https://chatgpt.com"
        openProviderAccountLink(target)?.let { _loginMessage.value = it }
    }

    /** 打开待完成的浏览器授权链接。 */
    fun onOpenBrowser() {
        val url = _loginPrompt.value?.authorizationUrl ?: return
        openProviderAccountLink(url)?.let { _loginMessage.value = it }
    }

    /** 测试当前草稿的连接：Vertex AI 使用 token 计数探测，其余协议拉取模型目录。 */
    fun onTestConnection() {
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return
        val current = draft.value
        // 测试沿用当前连接标识，使已登录的订阅账号能读取绑定在此连接上的凭据。
        val config = configForAction() ?: return
        launchFormAction(ProviderAction.Test) {
            _notice.value = null
            withContext(Dispatchers.IO) {
                remoteCatalogRepository.testConnection(config, current.model.trim().takeIf { it.isNotEmpty() })
            }.onSuccess { AppSnackbar.show(AiImplRes.string.ai_provider_test_success) }
                .onFailure {
                    _notice.value = ProviderFormNotice(string(AiImplRes.string.ai_provider_test_failure_hint), success = false)
                }
        }
    }

    /** 离开时终止待授权请求，防止回调修改已退出页面。 */
    override fun requestBack() {
        if (loginControl != null) onCancelLogin()
        super.requestBack()
    }

    /** 授权阶段禁止重置连接草稿。 */
    override fun requestReset() {
        if (_loginPhase.value == ProviderLoginPhase.IDLE) super.requestReset()
    }

    /** 清除测试等动作的临时字段错误后保存表单。 */
    fun saveForm(): ProviderEditorField? {
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return null
        actionErrors.value = emptyMap()
        _notice.value = null
        return save()
    }

    /** 校验并持久化表单快照，成功后返回新的保存基准。 */
    override suspend fun persist(snapshot: ProviderConfigDraft): ProviderConfigDraft {
        val parsed = snapshot.toConfig(baseConfig(), modelPreset = presetFor(snapshot.model))
        val config = when (parsed) {
            is ProviderConfigParseResult.Failure -> error("供应商草稿校验失败: ${parsed.issue}")
            is ProviderConfigParseResult.Success -> parsed.config
        }
        val saved = if (config.configId.isEmpty()) {
            providerConfigRepository.addConfig(config).getOrThrow()
        } else {
            providerConfigRepository.updateConfig(config).getOrThrow()
            config
        }
        return ProviderConfigDraft.fromConfig(saved)
    }

    /** 保存成功提示并返回；失败保留草稿并展示错误。 */
    override fun onResult(result: Result<ProviderConfigDraft>) {
        showFormFeedback(result, AiImplRes.string.ai_provider_saved, AiImplRes.string.ai_provider_save_failed)
        result.onSuccess {
            settingsState.updateUseLocalModel(false)
            AiLocalModelState.reset()
            navigateBack()
        }
    }

    /**
     * 校验连接测试、模型拉取和账号登录所需的草稿。
     * @return 通过校验的配置，失败时写入字段错误并返回 null
     */
    private fun configForAction(): AiProviderConfig? {
        val current = draft.value
        return when (val parsed = current.toConfig(baseConfig(), requireModel = false, modelPreset = presetFor(current.model))) {
            is ProviderConfigParseResult.Failure -> {
                val errors = validateProviderDraft(current, requireModel = false)
                actionErrors.value = errors
                _notice.value = ProviderFormNotice(errors.values.firstOrNull().orEmpty(), false)
                null
            }
            is ProviderConfigParseResult.Success -> {
                actionErrors.value = emptyMap()
                parsed.config
            }
        }
    }

    /** 恢复保存基准并清除测试等动作产生的临时错误。 */
    override fun restore() {
        super.restore()
        actionErrors.value = emptyMap()
        _notice.value = null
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
            form.load(resolved)
            actionErrors.value = emptyMap()
            _notice.value = null
            catalogModels = stored?.models.orEmpty()
            _models.value = stored?.models.orEmpty().map { it.modelId }.distinctBy { it.lowercase() }
            _uiState.value = ProviderEditorUiState.Success
            refreshAccount()
        }
    }

    /** 刷新订阅账号状态。 */
    private fun refreshAccount() {
        val draft = draft.value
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
    private fun persistDraftForLogin(): AiProviderConfig? = configForAction()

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
        form.load(draft.value.selectingModel(active.modelId, existing = active))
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
            ?: providerConfigRepository.configs.value.firstOrNull { it.configId == draft.value.configId }
                ?.models?.firstOrNull { it.modelId.equals(id, ignoreCase = true) }
    }

    /** 读取当前已持久化配置作为未展示字段来源。 */
    private fun baseConfig(): AiProviderConfig = providerConfigRepository.configs.value
        .firstOrNull { it.configId == draft.value.configId }
        ?: AiProviderConfig(configId = draft.value.configId, autoCompactionEnabled = autoCompactionDefault)

    /**
     * 以变换方式更新草稿并清除上一次提示。
     *
     * @param transform 草稿变换
     */
    private inline fun updateDraft(transform: (ProviderConfigDraft) -> ProviderConfigDraft) {
        if (saving.value || actionRunning.value || _loginPhase.value != ProviderLoginPhase.IDLE) return
        form.update(transform(draft.value))
        _notice.value = null
        actionErrors.value = emptyMap()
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
