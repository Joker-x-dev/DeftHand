package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.component.openMcpOAuthBrowser
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpOAuthCredentialSummary
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerDetailData
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.model.validateMcpEditorDraft
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClientOverrides
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthException
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionTest
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpServerManager
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MCP 服务器页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；服务器列表、新增/编辑草稿、校验错误、连接测试、保存中标记、
 * 服务器详情、OAuth 授权流程、删除确认与操作提示都是独立业务状态。
 * 一次性加载与导航不在此转发；需要业务处理的详情选择、授权、刷新、启停与保存由本类编排。
 *
 * @param repository 服务器配置与凭据仓库
 * @param manager 服务器发现与刷新编排
 * @param oauthManager OAuth 令牌与授权协调器
 * @author Joker.X
 */
@HiltViewModel
internal class McpServersViewModel @Inject constructor(
    private val repository: McpServerRepository,
    private val manager: McpServerManager,
    private val oauthManager: McpOAuthManager,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<McpServersUiState>(McpServersUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<McpServersUiState> = _uiState.asStateFlow()

    /** 编辑草稿可变状态源，null 表示新增/编辑弹层关闭。 */
    private val _editor = MutableStateFlow<McpServerEditorDraft?>(null)

    /** 对外暴露的编辑草稿。 */
    val editor: StateFlow<McpServerEditorDraft?> = _editor.asStateFlow()

    /** 表单校验错误可变状态源。 */
    private val _editorError = MutableStateFlow<McpEditorError?>(null)

    /** 对外暴露的表单校验错误。 */
    val editorError: StateFlow<McpEditorError?> = _editorError.asStateFlow()

    /** OAuth 高级选项区是否展开。 */
    private val _oauthAdvancedExpanded = MutableStateFlow(false)

    /** 对外暴露的 OAuth 高级选项区展开状态。 */
    val oauthAdvancedExpanded: StateFlow<Boolean> = _oauthAdvancedExpanded.asStateFlow()

    /** 连接测试状态可变状态源。 */
    private val _testState = MutableStateFlow<McpServerTestState>(McpServerTestState.Idle)

    /** 对外暴露的连接测试状态。 */
    val testState: StateFlow<McpServerTestState> = _testState.asStateFlow()

    /** 保存或请求进行中标记。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的请求进行中标记。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** OAuth 授权流程状态。 */
    private val _oauthFlow = MutableStateFlow<McpOAuthFlowState>(McpOAuthFlowState.Idle)

    /** 对外暴露的 OAuth 授权流程状态。 */
    val oauthFlow: StateFlow<McpOAuthFlowState> = _oauthFlow.asStateFlow()

    /** 当前授权流程取消信号。 */
    private var authCancellation: McpOAuthCancellation? = null

    /** 待确认删除的服务器。 */
    private val _pendingDelete = MutableStateFlow<McpServerCard?>(null)

    /** 对外暴露的待确认删除服务器。 */
    val pendingDelete: StateFlow<McpServerCard?> = _pendingDelete.asStateFlow()

    /** 操作提示可变状态源。 */
    private val _notice = MutableStateFlow<McpServersNotice?>(null)

    /** 对外暴露的操作提示。 */
    val notice: StateFlow<McpServersNotice?> = _notice.asStateFlow()

    /** OAuth 凭据摘要映射，仅包含非敏感展示字段；凭据轮换后通过刷新计数重新读取。 */
    private val credentialSummaries = MutableStateFlow<Map<String, McpOAuthCredentialSummary>>(emptyMap())

    /** 已打开详情的服务器标识，null 表示列表页。 */
    private val selectedServerId = MutableStateFlow<String?>(null)

    /** 对外暴露的详情数据，未选择或服务器已删除时为 null。 */
    val detail: StateFlow<McpServerDetailData?> = combine(
        repository.servers,
        manager.states,
        credentialSummaries,
        selectedServerId,
    ) { servers, states, summaries, selectedId ->
        val config = servers.firstOrNull { server -> server.id == selectedId } ?: return@combine null
        val state = states[config.id]
        McpServerDetailData(
            config = config,
            status = state?.status ?: McpConnectionStatus.IDLE,
            failureCode = state?.failureCode,
            failureDetail = state?.failureDetail.orEmpty(),
            oauth = summaries[config.id],
        )
    }.stateIn(
        scope = viewModelScope,
        started = kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null,
    )

    /** 对外暴露的服务器列表，配置、连接状态与 OAuth 摘要在此合并。 */
    val servers: StateFlow<List<McpServerCard>> = combine(
        repository.servers,
        manager.states,
        credentialSummaries,
    ) { servers, states, summaries ->
        servers.sortedBy { server -> server.sortOrder }.map { config ->
            val state = states[config.id]
            val summary = summaries[config.id]
            McpServerCard(
                id = config.id,
                name = config.name,
                url = config.url,
                enabled = config.enabled,
                protocolMode = config.protocolMode,
                authorizationType = config.authorizationType,
                enabledToolCount = config.tools.count { tool -> tool.name in config.enabledToolNames },
                toolCount = config.tools.size,
                truncated = config.toolsTruncationReason != null,
                lastProtocolVersion = config.lastProtocolVersion,
                oauthNeedsAuthorization = config.authorizationType == McpAuthorizationType.OAUTH &&
                    summary?.isAuthorized != true,
                status = state?.status ?: McpConnectionStatus.IDLE,
                protocolVersion = state?.protocolVersion ?: config.lastProtocolVersion.orEmpty(),
                registeredCount = state?.registeredCount ?: config.tools.size,
                failureCode = state?.failureCode,
                failureDetail = state?.failureDetail.orEmpty(),
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    init {
        load()
    }

    /** 重新读取持久化配置，用于读取失败后的重试。 */
    fun onRetry() = load()

    /** 打开新增弹层。 */
    fun onAddClick() {
        _editorError.value = null
        _testState.value = McpServerTestState.Idle
        _oauthFlow.value = McpOAuthFlowState.Idle
        _oauthAdvancedExpanded.value = false
        _editor.value = McpServerEditorDraft()
    }

    /**
     * 打开编辑弹层。
     *
     * @param card 列表条目
     * @author Joker.X
     */
    fun onEditClick(card: McpServerCard) {
        val config = repository.servers.value.firstOrNull { server -> server.id == card.id } ?: return
        _editorError.value = null
        _testState.value = McpServerTestState.Idle
        _oauthFlow.value = McpOAuthFlowState.Idle
        _oauthAdvancedExpanded.value = false
        _editor.value = McpServerEditorDraft.from(config)
    }

    /** 关闭编辑弹层并取消进行中的授权。 */
    fun onEditorDismiss() {
        if (_saving.value) return
        cancelOAuthFlow()
        _editor.value = null
        _editorError.value = null
        _testState.value = McpServerTestState.Idle
        _oauthFlow.value = McpOAuthFlowState.Idle
    }

    /** 选中服务器进入详情页。 */
    fun onServerSelected(card: McpServerCard) {
        _pendingDelete.value = null
        _editor.value = null
        _oauthFlow.value = McpOAuthFlowState.Idle
        selectedServerId.value = card.id
        // 详情实时展示工具目录，必要时按配置中的刷新时间和 TTL 补拉一次。
        viewModelScope.launch {
            refreshCredentialSummary(card.id)
            ensureFresh(card.id)
        }
    }

    /** 关闭详情页返回列表。 */
    fun onDetailBack() {
        selectedServerId.value = null
        _oauthFlow.value = McpOAuthFlowState.Idle
        cancelOAuthFlow()
    }

    /**
     * 更新名称输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onNameChange(value: String) {
        _editor.value = _editor.value?.copy(name = value)
        _editorError.value = null
    }

    /**
     * 更新地址输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onUrlChange(value: String) {
        _editor.value = _editor.value?.copy(url = value)
        _editorError.value = null
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新协议模式。
     *
     * @param value 协议模式取值
     * @author Joker.X
     */
    fun onProtocolModeChange(value: String) {
        _editor.value = _editor.value?.copy(protocolMode = McpProtocolMode.normalize(value))
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新认证方式，切换到 OAuth 时重置授权流程状态。
     *
     * @param value 认证方式取值
     * @author Joker.X
     */
    fun onAuthorizationTypeChange(value: String) {
        val mode = McpAuthorizationType.normalize(value)
        _editor.value = _editor.value?.copy(authorizationType = mode)
        _testState.value = McpServerTestState.Idle
        _oauthFlow.value = McpOAuthFlowState.Idle
        if (mode != McpAuthorizationType.OAUTH) _oauthAdvancedExpanded.value = false
    }

    /**
     * 更新 Token 输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onTokenChange(value: String) {
        _editor.value = _editor.value?.copy(token = value)
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新 OAuth 预注册 Client ID。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthClientIdChange(value: String) {
        _editor.value = _editor.value?.copy(oauthClientId = value)
    }

    /**
     * 更新 OAuth 预注册 Client Secret。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthClientSecretChange(value: String) {
        _editor.value = _editor.value?.copy(oauthClientSecret = value)
    }

    /**
     * 更新 OAuth Scope 覆盖。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthScopeChange(value: String) {
        _editor.value = _editor.value?.copy(oauthScope = value)
    }

    /** 切换 OAuth 高级选项区展开状态。 */
    fun onOAuthAdvancedToggle() {
        _oauthAdvancedExpanded.value = !_oauthAdvancedExpanded.value
    }

    /** 添加一行请求头。 */
    fun onHeaderAdd() {
        val draft = _editor.value ?: return
        _editor.value = draft.copy(headers = draft.headers + com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader("", ""))
    }

    /**
     * 删除指定请求头。
     *
     * @param index 请求头下标
     * @author Joker.X
     */
    fun onHeaderRemove(index: Int) {
        val draft = _editor.value ?: return
        if (index !in draft.headers.indices) return
        val headers = draft.headers.toMutableList()
        headers.removeAt(index)
        _editor.value = draft.copy(headers = headers)
        _editorError.value = null
    }

    /**
     * 更新请求头名称。
     *
     * @param index 请求头下标
     * @param value 输入内容
     * @author Joker.X
     */
    fun onHeaderNameChange(index: Int, value: String) {
        updateHeader(index) { header -> header.copy(name = value) }
    }

    /**
     * 更新请求头取值。
     *
     * @param index 请求头下标
     * @param value 输入内容
     * @author Joker.X
     */
    fun onHeaderValueChange(index: Int, value: String) {
        updateHeader(index) { header -> header.copy(value = value) }
    }

    /** 测试当前草稿的连接可用性。 */
    fun onTestConnection() {
        val draft = _editor.value ?: return
        val error = validateMcpEditorDraft(draft)
        if (error != null) {
            _editorError.value = error
            return
        }
        val config = draft.toConfig(base = repository.servers.value.firstOrNull { it.id == draft.serverId })
        viewModelScope.launch {
            _testState.value = McpServerTestState.Running
            val result = when (draft.authorizationType) {
                McpAuthorizationType.BEARER -> manager.testConnection(config, draftBearerToken = draft.token)
                else -> manager.testConnection(config)
            }
            _testState.value = when (result) {
                is McpConnectionTest.Success -> McpServerTestState.Success(
                    protocolVersion = result.protocolVersion,
                    serverName = result.serverName,
                    toolCount = result.toolCount,
                    truncated = result.truncated,
                )

                is McpConnectionTest.Failure -> McpServerTestState.Failure(
                    code = result.code,
                    detail = result.detail,
                    oauthDetected = result.oauthChallenge != null,
                )
            }
        }
    }

    /** 校验并保存新增或编辑的服务器；OAuth 认证先完成浏览器授权。 */
    fun onSave() {
        val draft = _editor.value ?: return
        if (_saving.value) return
        val error = validateMcpEditorDraft(draft)
        if (error != null) {
            _editorError.value = error
            return
        }
        viewModelScope.launch {
            _saving.value = true
            try {
                val base = repository.servers.value.firstOrNull { it.id == draft.serverId }
                val config = draft.toConfig(base)
                when (draft.authorizationType) {
                    McpAuthorizationType.OAUTH -> saveWithOAuth(draft, config, base)
                    McpAuthorizationType.BEARER -> saveBearer(draft, config, base)
                    else -> saveWithoutSecret(config, base)
                }
            } finally {
                _saving.value = false
            }
        }
    }

    /**
     * 以 OAuth 授权完成后保存新增或编辑配置。
     *
     * @param draft 草稿
     * @param config 草稿配置
     * @param base 编辑前配置
     * @author Joker.X
     */
    private suspend fun saveWithOAuth(draft: McpServerEditorDraft, config: McpServerConfig, base: McpServerConfig?) {
        if (config.id.isEmpty()) {
            // 新增服务器尚未分配标识，授权凭据保存在本次授权结果中，发现成功后随配置一并落库。
            val credential = authorizeDraft(draft, config.url) ?: return
            val saved = manager.addServer(config, oauthCredential = credential)
            onEditorSaved(saved, config)
        } else if (base?.authorizationType == McpAuthorizationType.OAUTH &&
            repository.oauthCredential(config.id)?.isAuthorized == true
        ) {
            // 已授权服务器仅修改名称、地址或协议时沿用既有凭据刷新目录，不强制重新授权。
            onEditorSaved(manager.refreshWithCredentials(config), config)
        } else {
            val credential = authorizeDraft(draft, config.url) ?: return
            val result = manager.completeOAuthAuthorization(config, credential)
            onEditorSaved(result, config)
        }
    }

    /**
     * 以 Bearer 或无认证保存配置并刷新工具目录。
     *
     * @param draft 草稿
     * @param config 草稿配置
     * @param base 编辑前配置
     * @author Joker.X
     */
    private suspend fun saveBearer(draft: McpServerEditorDraft, config: McpServerConfig, base: McpServerConfig?) {
        val token = draft.token.trim()
        if (base == null) {
            val result = manager.addServer(
                config.copy(authorizationType = if (token.isBlank()) McpAuthorizationType.NONE else McpAuthorizationType.BEARER),
                bearerToken = token,
            )
            onEditorSaved(result, config)
        } else {
            val keepStoredToken = token.isBlank() && base.authorizationType == McpAuthorizationType.BEARER
            val result = manager.refreshWithCredentials(
                config = config,
                bearerToken = if (keepStoredToken) null else token,
            )
            onEditorSaved(result, config)
        }
    }

    /**
     * 以无凭据变更保存配置。
     *
     * @param config 草稿配置
     * @param base 编辑前配置
     * @author Joker.X
     */
    private suspend fun saveWithoutSecret(config: McpServerConfig, base: McpServerConfig?) {
        if (base == null) {
            onEditorSaved(manager.addServer(config), config)
        } else {
            val changed = base.copy(
                name = config.name,
                url = config.url,
                protocolMode = config.protocolMode,
                authorizationType = config.authorizationType,
                enabled = config.enabled,
                customHeaders = config.customHeaders,
            )
            val saved = repository.updateServer(changed)
            if (saved.isSuccess) {
                onEditorSaved(manager.refreshWithCredentials(changed), config)
            } else {
                _testState.value = McpServerTestState.Idle
                _notice.value = McpServersNotice.SAVE_FAILED
            }
        }
    }

    /**
     * 记录保存结果并关闭编辑弹层。
     *
     * @param result 服务器发现与保存结果
     * @param config 草稿配置
     * @author Joker.X
     */
    private suspend fun onEditorSaved(result: Result<McpServerConfig>, config: McpServerConfig) {
        result.onSuccess { stored ->
            _editor.value = null
            _editorError.value = null
            _testState.value = McpServerTestState.Idle
            _oauthFlow.value = McpOAuthFlowState.Idle
            _notice.value = McpServersNotice.SAVED
            refreshCredentialSummary(stored.id)
            if (!stored.enabled) manager.scheduleRelease(stored.id)
        }.onFailure { failure ->
            val draft = _editor.value
            val detected = draft != null && draft.authorizationType == McpAuthorizationType.NONE &&
                failure is com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure.HttpStatus &&
                failure.statusCode == 401 &&
                failure.wwwAuthenticate?.lines()?.let { lines ->
                    com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient.parseBearerChallenge(lines)
                } != null
            if (detected) {
                // 无认证草稿被 401 Bearer 挑战拒绝时自动切换到 OAuth，并提示用户发起授权。
                _editor.value = draft!!.copy(authorizationType = McpAuthorizationType.OAUTH)
                _testState.value = McpServerTestState.Failure(
                    code = McpFailureCode.HTTP_STATUS,
                    detail = "检测到 OAuth 授权要求",
                    oauthDetected = true,
                )
                _notice.value = McpServersNotice.OAUTH_DETECTED
            } else if (failure is McpOAuthException && failure.code == "mcp_oauth_cancelled") {
                // 用户取消授权：保留草稿，不写入配置。
            } else {
                _testState.value = McpServerTestState.Failure(
                    code = failure.toFailureCode(),
                    detail = failure.message ?: "保存服务器失败",
                )
                _notice.value = McpServersNotice.SAVE_FAILED
            }
        }
    }

    /**
     * 执行浏览器 OAuth 授权并把授权地址状态发布给界面。
     *
     * @param draft 草稿
     * @param serverUrl 服务器地址
     * @return 授权凭据，取消或失败时为 null
     * @author Joker.X
     */
    private suspend fun authorizeDraft(draft: McpServerEditorDraft, serverUrl: String): McpOAuthCredential? {
        cancelOAuthFlow()
        val cancellation = McpOAuthCancellation()
        authCancellation = cancellation
        _oauthFlow.value = McpOAuthFlowState.Discovering
        return try {
            val credential = oauthManager.authorize(
                serverUrl = serverUrl,
                overrides = McpOAuthClientOverrides(
                    clientId = draft.oauthClientId,
                    clientSecret = draft.oauthClientSecret,
                    scope = draft.oauthScope,
                ),
                cancellation = cancellation,
                onAuthorizationUrl = { url ->
                    // 授权流程在 IO 调度器运行，浏览器启动与界面状态切换回到主线程执行。
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        _oauthFlow.value = McpOAuthFlowState.WaitingForBrowser(url)
                        openMcpOAuthBrowser(appContext(), url)?.let { error ->
                            _oauthFlow.value = McpOAuthFlowState.Failed(error)
                        }
                    }
                },
            )
            if (cancellation.isCancelled) null else credential
        } catch (failure: McpOAuthException) {
            if (failure.code == "mcp_oauth_cancelled") {
                _oauthFlow.value = McpOAuthFlowState.Idle
            } else {
                _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "OAuth 授权失败")
            }
            null
        } catch (failure: Exception) {
            _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "OAuth 授权失败")
            null
        } finally {
            if (authCancellation === cancellation) authCancellation = null
        }
    }

    /** 取消进行中的浏览器授权。 */
    fun cancelOAuthFlow() {
        authCancellation?.cancel()
        authCancellation = null
        if (_oauthFlow.value !is McpOAuthFlowState.Failed) _oauthFlow.value = McpOAuthFlowState.Idle
    }

    /** 重新打开当前等待中的浏览器授权地址。 */
    fun onOpenOAuthBrowser() {
        val state = _oauthFlow.value as? McpOAuthFlowState.WaitingForBrowser ?: return
        openMcpOAuthBrowser(appContext(), state.authorizationUrl)?.let { message ->
            _oauthFlow.value = McpOAuthFlowState.Failed(message)
        }
    }

    /**
     * 切换服务器启用状态。
     *
     * @param card 列表条目
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onEnabledChange(card: McpServerCard, enabled: Boolean) {
        viewModelScope.launch {
            repository.setServerEnabled(card.id, enabled)
                .onSuccess {
                    if (enabled) manager.scheduleRefresh(card.id) else manager.scheduleRelease(card.id)
                }
                .onFailure { _notice.value = McpServersNotice.TOGGLE_FAILED }
        }
    }

    /** 刷新详情中服务器的工具目录。 */
    fun onRefreshTools() {
        val current = selectedServerId.value ?: return
        if (_saving.value) return
        viewModelScope.launch {
            _saving.value = true
            try {
                val result = manager.refresh(current)
                refreshCredentialSummary(current)
                result.onSuccess { refreshed ->
                    _notice.value = if (refreshed.toolsTruncationReason != null) {
                        McpServersNotice.REFRESHED_TRUNCATED
                    } else {
                        McpServersNotice.REFRESHED
                    }
                }.onFailure { _notice.value = McpServersNotice.REFRESH_FAILED }
            } finally {
                _saving.value = false
            }
        }
    }

    /**
     * 启用或停用单个工具。
     *
     * @param toolName 远端工具名
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onToolEnabledChange(toolName: String, enabled: Boolean) {
        val current = selectedServerId.value ?: return
        viewModelScope.launch {
            repository.setToolEnabled(current, toolName, enabled)
                .onFailure { _notice.value = McpServersNotice.TOGGLE_FAILED }
        }
    }

    /**
     * 批量启用或停用当前服务器的全部工具。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onAllToolsEnabledChange(enabled: Boolean) {
        val current = selectedServerId.value ?: return
        viewModelScope.launch {
            repository.setAllToolsEnabled(current, enabled)
                .onFailure { _notice.value = McpServersNotice.TOGGLE_FAILED }
        }
    }

    /**
     * 批量启用或停用所有服务器的全部工具。
     *
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun onAllServersToolsEnabledChange(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAllServersToolsEnabled(enabled)
                .onFailure { _notice.value = McpServersNotice.TOGGLE_FAILED }
        }
    }

    /**
     * 请求删除服务器，先进入确认状态。
     *
     * @param card 列表条目
     * @author Joker.X
     */
    fun onDeleteRequest(card: McpServerCard) {
        _editor.value = null
        _pendingDelete.value = card
    }

    /** 取消删除。 */
    fun onDeleteCancel() {
        _pendingDelete.value = null
    }

    /** 确认删除服务器，清除凭据并尽力撤销 OAuth 令牌。 */
    fun onDeleteConfirm() {
        val card = _pendingDelete.value ?: return
        _pendingDelete.value = null
        viewModelScope.launch {
            val credential = repository.oauthCredential(card.id)
            repository.deleteServer(card.id)
                .onSuccess {
                    manager.scheduleRelease(card.id)
                    oauthManager.revokeBestEffort(credential)
                    credentialSummaries.value = credentialSummaries.value - card.id
                    if (selectedServerId.value == card.id) selectedServerId.value = null
                    _notice.value = McpServersNotice.DELETED
                }
                .onFailure { _notice.value = McpServersNotice.DELETE_FAILED }
        }
    }

    /** 消费操作提示。 */
    fun onNoticeConsumed() {
        _notice.value = null
    }

    /**
     * 详情页更新名称或地址。
     *
     * @param name 新名称
     * @param url 新地址
     * @author Joker.X
     */
    fun onDetailProfileChange(name: String, url: String) {
        val current = detail.value?.config ?: return
        val trimmedName = name.trim()
        val trimmedUrl = url.trim()
        if (trimmedName.isEmpty() || !McpServerConfig.isValidHttpEndpoint(trimmedUrl)) return
        if (trimmedName == current.name && trimmedUrl == current.url) return
        viewModelScope.launch {
            val urlChanged = trimmedUrl != current.url
            val updated = if (urlChanged) {
                current.copy(name = trimmedName, url = trimmedUrl, lastProtocolVersion = null, toolsExpireAt = null)
            } else {
                current.copy(name = trimmedName)
            }
            repository.updateServer(updated)
                .onSuccess {
                    _notice.value = McpServersNotice.PROFILE_SAVED
                    if (urlChanged && updated.enabled) manager.scheduleRefresh(current.id)
                }
                .onFailure { _notice.value = McpServersNotice.SAVE_FAILED }
        }
    }

    /**
     * 详情页切换协议模式。
     *
     * @param protocolMode 新的协议模式
     * @author Joker.X
     */
    fun onDetailProtocolModeChange(protocolMode: String) {
        val current = detail.value?.config ?: return
        val normalized = McpProtocolMode.normalize(protocolMode)
        if (normalized == current.protocolMode) return
        viewModelScope.launch {
            val updated = current.copy(protocolMode = normalized, lastProtocolVersion = null, toolsExpireAt = null)
            repository.updateServer(updated)
                .onSuccess {
                    _notice.value = McpServersNotice.PROFILE_SAVED
                    if (updated.enabled) manager.scheduleRefresh(current.id)
                }
                .onFailure { _notice.value = McpServersNotice.SAVE_FAILED }
        }
    }

    /**
     * 详情页切换认证方式。
     *
     * @param authorizationType 新认证方式
     * @author Joker.X
     */
    fun onDetailAuthorizationTypeChange(authorizationType: String) {
        val current = detail.value?.config ?: return
        val target = McpAuthorizationType.normalize(authorizationType)
        if (target == current.authorizationType) return
        val previousOAuth = credentialSummaries.value[current.id]
        viewModelScope.launch {
            val oldCredential = if (current.authorizationType == McpAuthorizationType.OAUTH) repository.oauthCredential(current.id) else null
            repository.updateServer(current.copy(authorizationType = target))
                .onSuccess {
                    if (previousOAuth != null || target != McpAuthorizationType.OAUTH) {
                        credentialSummaries.value = credentialSummaries.value - current.id
                    }
                    if (target != McpAuthorizationType.OAUTH) oauthManager.revokeBestEffort(oldCredential)
                    if (target == McpAuthorizationType.BEARER) {
                        _notice.value = McpServersNotice.TOKEN_UPDATE_REQUIRED
                    }
                }
                .onFailure { _notice.value = McpServersNotice.SAVE_FAILED }
        }
    }

    /**
     * 详情页更新 Bearer 令牌；空白令牌表示清除令牌并切换为无认证。
     *
     * @param token 新令牌
     * @author Joker.X
     */
    fun onBearerTokenSubmit(token: String) {
        val current = detail.value?.config ?: return
        val normalized = token.trim()
        viewModelScope.launch {
            val target = current.copy(
                authorizationType = if (normalized.isBlank()) McpAuthorizationType.NONE else McpAuthorizationType.BEARER,
            )
            val oldOAuth = if (current.authorizationType == McpAuthorizationType.OAUTH) repository.oauthCredential(current.id) else null
            repository.updateServer(target, bearerToken = normalized)
                .onSuccess {
                    _notice.value = McpServersNotice.TOKEN_UPDATED
                    oauthManager.revokeBestEffort(oldOAuth)
                    if (target.enabled) manager.scheduleRefresh(current.id)
                }
                .onFailure { _notice.value = McpServersNotice.SAVE_FAILED }
        }
    }

    /** 启动详情页的 OAuth 浏览器授权并保存结果。 */
    fun onDetailAuthorize() {
        val current = detail.value?.config ?: return
        if (_saving.value || _oauthFlow.value is McpOAuthFlowState.WaitingForBrowser || _oauthFlow.value is McpOAuthFlowState.Discovering) return
        viewModelScope.launch {
            _saving.value = true
            try {
                val cancellation = McpOAuthCancellation()
                authCancellation = cancellation
                _oauthFlow.value = McpOAuthFlowState.Discovering
                val overrides = McpOAuthClientOverrides(
                    clientId = current.id.let { credentialSummaries.value[it]?.customClientId.orEmpty() },
                    clientSecret = withContext(Dispatchers.IO) {
                        repository.oauthCredential(current.id)?.customClientSecret.orEmpty()
                    },
                    scope = credentialSummaries.value[current.id]?.customScope.orEmpty(),
                )
                val credential = try {
                    oauthManager.authorize(
                        serverUrl = current.url,
                        overrides = overrides,
                        cancellation = cancellation,
                        onAuthorizationUrl = { url ->
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                _oauthFlow.value = McpOAuthFlowState.WaitingForBrowser(url)
                                openMcpOAuthBrowser(appContext(), url)?.let { error ->
                                    _oauthFlow.value = McpOAuthFlowState.Failed(error)
                                }
                            }
                        },
                    )
                } catch (failure: McpOAuthException) {
                    if (failure.code == "mcp_oauth_cancelled") {
                        _oauthFlow.value = McpOAuthFlowState.Idle
                    } else {
                        _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "OAuth 授权失败")
                    }
                    return@launch
                } catch (failure: Exception) {
                    _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "OAuth 授权失败")
                    return@launch
                } finally {
                    if (authCancellation === cancellation) authCancellation = null
                }
                if (cancellation.isCancelled) return@launch
                val result = manager.completeOAuthAuthorization(current, credential)
                result.onSuccess {
                    _oauthFlow.value = McpOAuthFlowState.Idle
                    _notice.value = McpServersNotice.OAUTH_AUTHORIZED
                    refreshCredentialSummary(current.id)
                }.onFailure { failure ->
                    _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "MCP 工具发现失败")
                }
            } finally {
                _saving.value = false
            }
        }
    }

    /** 清除当前服务器的 OAuth 令牌并尽力撤销。 */
    fun onDetailClearOAuth() {
        val current = detail.value?.config ?: return
        viewModelScope.launch {
            val existing = repository.oauthCredential(current.id)
            val cleared = existing?.withoutTokens(needsReauth = false)
            val keepOverrides = cleared != null && (
                cleared.customClientId.isNotBlank() || cleared.customClientSecret.isNotBlank() || cleared.customScope.isNotBlank()
                )
            if (keepOverrides) {
                repository.saveOAuthCredential(current.id, cleared!!)
            } else {
                repository.clearOAuthCredential(current.id)
            }
            oauthManager.revokeBestEffort(existing)
            credentialSummaries.value = credentialSummaries.value + (current.id to summaryOf(if (keepOverrides) cleared else null))
            _notice.value = McpServersNotice.OAUTH_CLEARED
        }
    }

    /**
     * 保存 OAuth 高级覆盖项，保留既有令牌。
     *
     * @param clientId 预注册 Client ID
     * @param clientSecret 预注册 Client Secret
     * @param scope Scope 覆盖
     * @author Joker.X
     */
    fun onDetailOAuthOptionsSubmit(clientId: String, clientSecret: String, scope: String) {
        val current = detail.value?.config ?: return
        viewModelScope.launch {
            val previous = withContext(Dispatchers.IO) { repository.oauthCredential(current.id) }
            val updated = (previous ?: McpOAuthCredential()).copy(
                customClientId = clientId.trim(),
                customClientSecret = clientSecret.trim(),
                customScope = scope.trim(),
            )
            repository.saveOAuthCredential(current.id, updated).onSuccess {
                refreshCredentialSummary(current.id)
                _notice.value = McpServersNotice.OAUTH_OPTIONS_SAVED
            }.onFailure { _notice.value = McpServersNotice.SAVE_FAILED }
        }
    }

    /**
     * 更新指定下标的请求头。
     *
     * @param index 请求头下标
     * @param transform 请求头变换
     * @author Joker.X
     */
    private fun updateHeader(index: Int, transform: (com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader) -> com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader) {
        val draft = _editor.value ?: return
        if (index !in draft.headers.indices) return
        val headers = draft.headers.toMutableList()
        headers[index] = transform(headers[index])
        _editor.value = draft.copy(headers = headers)
        _editorError.value = null
    }

    /**
     * 按配置状态补拉目录：缺少协议版本或现代协议目录已过期时刷新。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    private suspend fun ensureFresh(serverId: String) {
        val config = repository.servers.value.firstOrNull { it.id == serverId } ?: return
        if (!config.enabled || !config.ready) return
        val now = System.currentTimeMillis()
        val expireAt = config.toolsExpireAt
        val needsRefresh = config.lastProtocolVersion == null ||
            (config.lastProtocolVersion == McpProtocolMode.LATEST &&
                (expireAt == null || expireAt <= now))
        if (needsRefresh) manager.refresh(serverId)
    }

    /**
     * 读取 OAuth 凭据的非敏感摘要。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    private suspend fun refreshCredentialSummary(serverId: String) {
        val credential = withContext(Dispatchers.IO) { runCatching { repository.oauthCredential(serverId) }.getOrNull() }
        credentialSummaries.value = if (credential == null) {
            credentialSummaries.value - serverId
        } else {
            credentialSummaries.value + (serverId to summaryOf(credential))
        }
    }

    /** 读取持久化配置并进入对应页面阶段。 */
    private fun load() {
        viewModelScope.launch {
            _uiState.value = McpServersUiState.Loading
            manager.start()
            val result = repository.reload()
            if (result.isSuccess) {
                _uiState.value = McpServersUiState.Success
                // 读取完成后补全 OAuth 授权摘要，摘要只包含状态与高级选项。
                result.getOrDefault(emptyList()).forEach { server ->
                    if (server.authorizationType == McpAuthorizationType.OAUTH) refreshCredentialSummary(server.id)
                }
            } else {
                _uiState.value = McpServersUiState.Error
            }
        }
    }

    /**
     * 将 OAuth 凭据收敛为展示摘要。
     *
     * @param credential 凭据快照
     * @return 非敏感摘要
     * @author Joker.X
     */
    private fun summaryOf(credential: McpOAuthCredential?): McpOAuthCredentialSummary =
        if (credential == null) {
            McpOAuthCredentialSummary(needsReauthorization = false)
        } else {
            McpOAuthCredentialSummary(
                isAuthorized = credential.isAuthorized,
                needsReauthorization = credential.needsReauthorization,
                scope = credential.scope,
                customClientId = credential.customClientId,
                customScope = credential.customScope,
                hasCustomClientSecret = credential.customClientSecret.isNotBlank(),
            )
        }

    /** 获取应用上下文用于打开系统浏览器。 */
    private fun appContext(): android.content.Context =
        com.joker.defthand.core.foundation.context.AppRuntimeContext.application.applicationContext

    /**
     * 把异常映射为连接失败类别。
     *
     * @return 失败类别
     * @author Joker.X
     */
    private fun Throwable.toFailureCode(): McpFailureCode = when (this) {
        is com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure -> code
        is McpOAuthException -> McpFailureCode.OAUTH_REAUTH_REQUIRED
        else -> McpFailureCode.UNKNOWN
    }

    private companion object {

        /** 页面不可见后保留状态的等待时长。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
