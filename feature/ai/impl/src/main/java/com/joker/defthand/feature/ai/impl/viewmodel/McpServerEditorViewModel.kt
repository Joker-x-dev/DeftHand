package com.joker.defthand.feature.ai.impl.viewmodel

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionController
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.component.openMcpOAuthBrowser
import com.joker.defthand.feature.ai.impl.model.McpEditorField
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.model.validateMcpEditorDraft
import com.joker.defthand.feature.ai.impl.model.withEditedOAuthOverrides
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClientOverrides
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthException
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionTest
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpServerManager
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MCP 服务器编辑页，独立管理连接草稿、校验、测试与授权。
 * @param navKey 编辑目标，新增时不携带服务器标识
 * @param repository 配置与凭据仓库
 * @param manager 连接测试与工具发现服务
 * @param oauthManager OAuth 授权协调器
 */
@HiltViewModel(assistedFactory = McpServerEditorViewModel.Factory::class)
internal class McpServerEditorViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.McpServerEditor,
    private val repository: McpServerRepository,
    private val manager: McpServerManager,
    private val oauthManager: McpOAuthManager,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<McpServersUiState>(McpServersUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<McpServersUiState> = _uiState.asStateFlow()

    /** 测试允许匿名探测端点，保存时需检查旧令牌的适用范围。 */
    private var validatingSave = false

    /** 授权取消和发现失败均需保留编辑基线，仅在仓库确认成功后接纳草稿。 */
    private val form = FormController(McpServerEditorDraft()) { draft ->
        val base = if (validatingSave) repository.servers.value.firstOrNull { it.id == draft.serverId } else null
        validateMcpEditorDraft(draft, base)
    }

    /** 连接测试与表单提交互斥，OAuth 提交由授权流程持有。 */
    private val tests = FormActionController(viewModelScope) {
        saving.value || confirmation.value != FormConfirmation.None
    }

    /** 当前草稿。 */
    val editor = form.value

    /** 按校验顺序定位的字段错误。 */
    val errors = form.errors

    /** 相对载入配置的修改状态。 */
    val dirty = form.isDirty

    /** 当前等待确认的重置或放弃操作。 */
    val confirmation = form.confirmation

    /** 高级授权选项展开状态。 */
    private val _oauthAdvancedExpanded = MutableStateFlow(false)

    /** 对外暴露的 OAuth 高级选项区展开状态。 */
    val oauthAdvancedExpanded: StateFlow<Boolean> = _oauthAdvancedExpanded.asStateFlow()

    /** 连接测试状态可变状态源。 */
    private val _testState = MutableStateFlow<McpServerTestState>(McpServerTestState.Idle)

    /** 对外暴露的连接测试状态。 */
    val testState: StateFlow<McpServerTestState> = _testState.asStateFlow()

    /** 提交锁覆盖凭据写入、浏览器授权和工具发现。 */
    val saving = form.isSubmitting

    /** OAuth 授权流程状态。 */
    private val _oauthFlow = MutableStateFlow<McpOAuthFlowState>(McpOAuthFlowState.Idle)

    /** 对外暴露的 OAuth 授权流程状态。 */
    val oauthFlow: StateFlow<McpOAuthFlowState> = _oauthFlow.asStateFlow()

    /** 当前授权流程取消信号。 */
    private var authCancellation: McpOAuthCancellation? = null


    /** 按编辑路由创建页面实例。 */
    @AssistedFactory
    interface Factory {
        /**
         * 创建编辑页状态持有者。
         * @param navKey 编辑路由
         * @return 当前导航条目对应的编辑页状态持有者
         */
        fun create(navKey: AiRoutes.McpServerEditor): McpServerEditorViewModel
    }

    /** 保存完成后由当前编辑页执行一次返回。 */
    private val _saved = MutableStateFlow(false)

    /** 配置已持久化且工具发现完成。 */
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    init {
        load()
    }

    /** 按路由重新读取配置，失效标识不能创建新服务器。 */
    fun load() {
        val id = navKey.serverId
        if (id == null) {
            form.load(McpServerEditorDraft())
            _uiState.value = McpServersUiState.Success
            return
        }
        viewModelScope.launch {
            _uiState.value = McpServersUiState.Loading
            val config = repository.reload().getOrNull()?.firstOrNull { it.id == id }
            if (config == null) {
                _uiState.value = McpServersUiState.Error
                return@launch
            }
            // 仅回填可展示的 OAuth 选项，授权令牌与客户端密钥不进入输入框。
            val credential = if (config.authorizationType == McpAuthorizationType.OAUTH) {
                repository.oauthCredential(id)
            } else {
                null
            }
            form.load(
                McpServerEditorDraft.from(config).copy(
                    oauthClientId = credential?.customClientId.orEmpty(),
                    oauthScope = credential?.customScope.orEmpty(),
                ),
            )
            _uiState.value = McpServersUiState.Success
        }
    }

    /** 导航条目出栈时释放浏览器授权等待。 */
    override fun onCleared() {
        cancelOAuthFlow()
    }

    /**
     * 更新名称输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onNameChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(name = value))
    }

    /**
     * 更新地址输入。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onUrlChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(url = value))
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新协议模式。
     *
     * @param value 协议模式取值
     * @author Joker.X
     */
    fun onProtocolModeChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(protocolMode = McpProtocolMode.normalize(value)))
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新认证方式，切换到 OAuth 时重置授权流程状态。
     *
     * @param value 认证方式取值
     * @author Joker.X
     */
    fun onAuthorizationTypeChange(value: String) {
        if (saving.value || tests.running.value) return
        val mode = McpAuthorizationType.normalize(value)
        form.update(editor.value.copy(authorizationType = mode))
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
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(token = value))
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 更新 OAuth 预注册 Client ID。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthClientIdChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(oauthClientId = value))
    }

    /**
     * 更新 OAuth 预注册 Client Secret。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthClientSecretChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(oauthClientSecret = value))
    }

    /**
     * 更新 OAuth Scope 覆盖。
     *
     * @param value 输入内容
     * @author Joker.X
     */
    fun onOAuthScopeChange(value: String) {
        if (saving.value || tests.running.value) return
        form.update(editor.value.copy(oauthScope = value))
    }

    /** 切换 OAuth 高级选项区展开状态。 */
    fun onOAuthAdvancedToggle() {
        if (saving.value || tests.running.value) return
        _oauthAdvancedExpanded.value = !_oauthAdvancedExpanded.value
    }

    /** 载入的请求头从零编号，新增行使用独立的负数序列，删除后不复用。 */
    private var nextHeaderId = -1

    /**
     * 一次合并通过弹层校验的名称与取值，保留原行顺序。
     * @param id 行标识，新增时为空
     * @param header 已确认的请求头
     */
    fun onHeaderConfirm(id: Int?, header: ProviderCustomHeader) {
        if (saving.value || tests.running.value) return
        val draft = editor.value
        if (id != null && id !in draft.headers) return
        val key = id ?: nextHeaderId--
        form.update(draft.copy(headers = draft.headers + (key to header)))
        _testState.value = McpServerTestState.Idle
    }

    /**
     * 删除指定请求头。
     *
     * @param id 请求头行标识
     * @author Joker.X
     */
    fun onHeaderRemove(id: Int) {
        if (saving.value || tests.running.value) return
        val draft = editor.value
        if (id !in draft.headers) return
        form.update(draft.copy(headers = draft.headers - id))
        _testState.value = McpServerTestState.Idle
    }

    /** 测试当前草稿的连接可用性。 */
    fun onTestConnection() {
        if (saving.value || _testState.value == McpServerTestState.Running) return
        val draft = editor.value
        validatingSave = false
        if (form.validate() != null) return
        val base = repository.servers.value.firstOrNull { it.id == draft.serverId }
        val config = draft.toConfig(base)
        // 新端点按未保存的服务器测试，避免通过旧标识读取其他地址的授权凭据。
        val testConfig = if (base?.url == config.url) config else config.copy(id = "")
        tests.start {
            _testState.value = McpServerTestState.Running
            val result = try {
                when (draft.authorizationType) {
                    // 编辑已保存令牌的 Bearer 服务器时令牌框留空，测试沿用安全存储中的既有令牌。
                    McpAuthorizationType.BEARER -> manager.testConnection(
                        testConfig,
                        draftBearerToken = draft.token.trim().takeIf(String::isNotEmpty),
                    )
                    else -> manager.testConnection(testConfig)
                }
            } catch (cancelled: CancellationException) {
                currentCoroutineContext().ensureActive()
                _testState.value = McpServerTestState.Idle
                throw cancelled
            } catch (error: Exception) {
                McpConnectionTest.Failure(code = error.toFailureCode(), detail = "")
            }
            currentCoroutineContext().ensureActive()
            _testState.value = when (result) {
                is McpConnectionTest.Success -> McpServerTestState.Success(
                    protocolVersion = result.protocolVersion,
                    serverName = result.serverName,
                    toolCount = result.toolCount,
                    truncated = result.truncated,
                )

                is McpConnectionTest.Failure -> {
                    // 只有无认证草稿收到 Bearer 挑战才视为需要 OAuth；Bearer 令牌被拒属于普通认证失败。
                    val detected = result.oauthChallenge != null && draft.authorizationType == McpAuthorizationType.NONE
                    val current = editor.value
                    if (detected && current.serverId == draft.serverId &&
                        current.authorizationType == McpAuthorizationType.NONE
                    ) {
                        form.update(current.copy(authorizationType = McpAuthorizationType.OAUTH))
                        _oauthFlow.value = McpOAuthFlowState.Idle
                    }
                    McpServerTestState.Failure(
                        code = result.code,
                        detail = result.detail,
                        oauthDetected = detected,
                    )
                }
            }
        }
    }

    /** 取消测试并忽略晚到的连接响应。 */
    fun cancelTest() {
        tests.cancel()
        if (_testState.value == McpServerTestState.Running) _testState.value = McpServerTestState.Idle
    }

    /** 返回先终止连接测试，再处理未保存修改。 */
    fun requestBack() {
        cancelTest()
        if (saving.value ||
            confirmation.value != FormConfirmation.None
        ) {
            return
        }
        if (dirty.value) {
            form.requestDiscard()
        } else {
            navigateBack()
        }
    }

    /** 连接测试或提交期间禁止重置。 */
    fun requestReset() {
        if (saving.value || _testState.value == McpServerTestState.Running ||
            confirmation.value != FormConfirmation.None
        ) {
            return
        }
        form.requestReset()
    }

    /** 关闭当前确认框。 */
    fun dismissConfirmation() {
        form.dismissConfirmation()
    }

    /** 确认放弃修改并返回上一页。 */
    fun confirmDiscard() {
        if (saving.value || _testState.value == McpServerTestState.Running) return
        if (form.confirmDiscard()) navigateBack()
    }

    /** 确认重置表单，同时清除旧草稿的测试与授权反馈。 */
    fun confirmReset() {
        if (saving.value || _testState.value == McpServerTestState.Running) return
        if (form.confirmReset()) restore()
    }

    /** 恢复载入的配置，清除仅适用于旧草稿的测试与授权反馈。 */
    fun restore() {
        if (saving.value || _testState.value == McpServerTestState.Running) return
        form.reset()
        _testState.value = McpServerTestState.Idle
        _oauthFlow.value = McpOAuthFlowState.Idle
        _oauthAdvancedExpanded.value = false
    }

    /**
     * 校验并发起保存，浏览器授权未结束时禁止重复提交。
     * @return 首个错误字段，校验成功或正在提交时返回 null
     */
    fun onSave(): McpEditorField? {
        if (saving.value || _saved.value || _testState.value == McpServerTestState.Running) return null
        validatingSave = true
        _oauthFlow.value = McpOAuthFlowState.Idle
        return form.submit(viewModelScope, ::persistDraft, ::onEditorSaved)
    }

    /**
     * 按认证方式提交同一份草稿，持久化成功后仅回填可展示的配置。
     * @param draft 通过校验的提交快照
     * @return 仓库保存的配置对应的编辑基线
     */
    private suspend fun persistDraft(draft: McpServerEditorDraft): McpServerEditorDraft {
        val base = repository.servers.value.firstOrNull { it.id == draft.serverId }
        if (!draft.isNew && base == null) {
            // 编辑目标失效时停止提交，禁止按新增流程写入。
            _uiState.value = McpServersUiState.Error
            throw CancellationException("MCP 服务器已失效")
        }
        val config = draft.toConfig(base)
        val stored = when (draft.authorizationType) {
            McpAuthorizationType.OAUTH -> saveWithOAuth(draft, config, base)
            McpAuthorizationType.BEARER -> saveBearer(draft, config, base)
            else -> saveWithoutSecret(config, base)
        }
        if (!stored.enabled) manager.scheduleRelease(stored.id)
        val saved = McpServerEditorDraft.from(stored)
        return if (stored.authorizationType == McpAuthorizationType.OAUTH) {
            saved.copy(oauthClientId = draft.oauthClientId, oauthScope = draft.oauthScope)
        } else saved
    }

    /**
     * 以 OAuth 授权完成后保存新增或编辑配置。
     *
     * @param draft 草稿
     * @param config 草稿配置
     * @param base 编辑前配置
     * @return 已保存的服务器配置
     * @author Joker.X
     */
    private suspend fun saveWithOAuth(draft: McpServerEditorDraft, config: McpServerConfig, base: McpServerConfig?): McpServerConfig {
        if (config.id.isEmpty()) {
            // 新增服务器尚未分配标识，授权凭据保存在本次授权结果中，发现成功后随配置一并落库。
            val credential = authorizeDraft(draft, config.url)
            return manager.addServer(config, oauthCredential = credential).getOrThrow()
        } else if (base?.authorizationType == McpAuthorizationType.OAUTH && base.url == config.url) {
            val existing = repository.oauthCredential(config.id)
            if (existing != null && existing.isAuthorized) {
                // 已授权服务器沿用既有令牌刷新目录，只更新用户填写的高级覆盖项；Secret 留空保留原值。
                val updatedCredential = existing.withEditedOAuthOverrides(
                    clientId = draft.oauthClientId,
                    clientSecret = draft.oauthClientSecret,
                    scope = draft.oauthScope,
                )
                if (updatedCredential != existing) {
                    repository.saveOAuthCredential(config.id, updatedCredential).getOrThrow()
                }
                return manager.refreshWithCredentials(config).getOrThrow()
            } else {
                val credential = authorizeDraft(draft, config.url)
                return manager.completeOAuthAuthorization(config, credential).getOrThrow()
            }
        } else {
            val previousOAuth = repository.oauthCredential(config.id)
            val credential = authorizeDraft(draft, config.url)
            val result = manager.completeOAuthAuthorization(config, credential)
            // 重新授权后旧令牌已被替换，尽力撤销旧刷新令牌与访问令牌。
            if (result.isSuccess) oauthManager.revokeBestEffort(previousOAuth)
            return result.getOrThrow()
        }
    }

    /**
     * 以 Bearer 或无认证保存配置并刷新工具目录。
     *
     * @param draft 草稿
     * @param config 草稿配置
     * @param base 编辑前配置
     * @return 已保存的服务器配置
     * @author Joker.X
     */
    private suspend fun saveBearer(draft: McpServerEditorDraft, config: McpServerConfig, base: McpServerConfig?): McpServerConfig {
        val token = draft.token.trim()
        val previousOAuth = if (base?.authorizationType == McpAuthorizationType.OAUTH) {
            repository.oauthCredential(base.id)
        } else {
            null
        }
        if (base == null) {
            val result = manager.addServer(
                config.copy(authorizationType = if (token.isBlank()) McpAuthorizationType.NONE else McpAuthorizationType.BEARER),
                bearerToken = token,
            )
            return result.getOrThrow()
        } else {
            val keepStoredToken = token.isBlank() && base.url == config.url && base.authorizationType == McpAuthorizationType.BEARER
            val result = manager.refreshWithCredentials(
                config = config,
                bearerToken = if (keepStoredToken) null else token,
            )
            // 从 OAuth 切换到其他认证成功后，旧授权令牌已被清理，尽力撤销旧令牌。
            if (result.isSuccess) oauthManager.revokeBestEffort(previousOAuth)
            return result.getOrThrow()
        }
    }

    /**
     * 以无凭据变更保存配置。
     *
     * @param config 草稿配置
     * @param base 编辑前配置
     * @return 已保存的服务器配置
     * @author Joker.X
     */
    private suspend fun saveWithoutSecret(config: McpServerConfig, base: McpServerConfig?): McpServerConfig {
        if (base == null) {
            return manager.addServer(config).getOrThrow()
        } else {
            val endpointChanged = base.url != config.url
            val changed = base.copy(
                name = config.name,
                url = config.url,
                protocolMode = config.protocolMode,
                authorizationType = config.authorizationType,
                enabled = config.enabled,
                customHeaders = config.customHeaders,
                // 地址变化后旧目录不再属于该端点，清空工具与发现元数据等待新端点重新发现。
                tools = if (endpointChanged) emptyList() else base.tools,
                enabledToolNames = if (endpointChanged) emptySet() else base.enabledToolNames,
                lastRefreshedAt = if (endpointChanged) null else base.lastRefreshedAt,
                lastProtocolVersion = if (endpointChanged) null else base.lastProtocolVersion,
                toolsExpireAt = if (endpointChanged) null else base.toolsExpireAt,
                toolsTruncationReason = if (endpointChanged) null else base.toolsTruncationReason,
            )
            val previousOAuth = if (base.authorizationType == McpAuthorizationType.OAUTH) {
                repository.oauthCredential(base.id)
            } else {
                null
            }
            repository.updateServer(changed).getOrThrow()
            oauthManager.revokeBestEffort(previousOAuth)
            return manager.refreshWithCredentials(changed).getOrThrow()
        }
    }

    /**
     * 记录保存结果并返回来源页。
     *
     * @param result 服务器发现与保存结果
     * @author Joker.X
     */
    private fun onEditorSaved(result: Result<McpServerEditorDraft>) {
        result.onSuccess {
            _testState.value = McpServerTestState.Idle
            _oauthFlow.value = McpOAuthFlowState.Idle
            _saved.value = true
        }.onFailure { failure ->
            // 浏览器授权失败由授权卡片反馈，避免重复显示为工具发现失败。
            if (_oauthFlow.value is McpOAuthFlowState.Failed) return@onFailure
            val draft = editor.value
            val detected = draft.authorizationType == McpAuthorizationType.NONE &&
                failure is McpFailure.HttpStatus &&
                failure.statusCode == 401 &&
                failure.wwwAuthenticate?.lines()?.let { lines ->
                    McpOAuthClient.parseBearerChallenge(lines)
                } != null
            if (detected) {
                // 无认证草稿被 401 Bearer 挑战拒绝时自动切换到 OAuth，并提示用户发起授权。
                form.update(draft.copy(authorizationType = McpAuthorizationType.OAUTH))
                _testState.value = McpServerTestState.Failure(
                    code = McpFailureCode.HTTP_STATUS,
                    detail = "检测到 OAuth 授权要求",
                    oauthDetected = true,
                )
            } else if (failure !is McpOAuthException || failure.code != "mcp_oauth_cancelled") {
                _testState.value = McpServerTestState.Failure(
                    code = failure.toFailureCode(),
                    detail = failure.message ?: "保存服务器失败",
                )
            }
        }
    }

    /**
     * 执行浏览器 OAuth 授权并把授权地址状态发布给界面。
     *
     * @param draft 草稿
     * @param serverUrl 服务器地址
     * @return 成功完成授权的凭据
     * @throws CancellationException 授权取消时终止提交并保留草稿
     * @author Joker.X
     */
    private suspend fun authorizeDraft(draft: McpServerEditorDraft, serverUrl: String): McpOAuthCredential {
        cancelOAuthFlow()
        val cancellation = McpOAuthCancellation()
        authCancellation = cancellation
        _oauthFlow.value = McpOAuthFlowState.Discovering
        return try {
            // 编辑既有 OAuth 服务器时密码框留空，重新授权沿用安全存储中的 Client Secret。
            val sameEndpoint = repository.servers.value.any { it.id == draft.serverId && it.url == serverUrl }
            val storedSecret = if (draft.oauthClientSecret.isBlank() && sameEndpoint) {
                withContext(Dispatchers.IO) { repository.oauthCredential(draft.serverId)?.customClientSecret.orEmpty() }
            } else {
                ""
            }
            val credential = oauthManager.authorize(
                serverUrl = serverUrl,
                overrides = McpOAuthClientOverrides(
                    clientId = draft.oauthClientId,
                    clientSecret = draft.oauthClientSecret.ifBlank { storedSecret },
                    scope = draft.oauthScope,
                ),
                cancellation = cancellation,
                onAuthorizationUrl = { url ->
                    // 授权流程在 IO 调度器运行，浏览器启动与界面状态切换回到主线程执行。
                    Handler(Looper.getMainLooper()).post {
                        if (authCancellation !== cancellation || cancellation.isCancelled) return@post
                        _oauthFlow.value = McpOAuthFlowState.WaitingForBrowser(url)
                        openMcpOAuthBrowser(appContext(), url)?.let { error ->
                            _oauthFlow.value = McpOAuthFlowState.Failed(error)
                        }
                    }
                },
            )
            if (cancellation.isCancelled) throw CancellationException("OAuth 授权已取消")
            // 授权结束后即使工具发现失败，也不再显示失效的浏览器链接。
            _oauthFlow.value = McpOAuthFlowState.Idle
            credential
        } catch (cancelled: CancellationException) {
            _oauthFlow.value = McpOAuthFlowState.Idle
            throw cancelled
        } catch (failure: Exception) {
            if (cancellation.isCancelled || (failure is McpOAuthException && failure.code == "mcp_oauth_cancelled")) {
                _oauthFlow.value = McpOAuthFlowState.Idle
                throw CancellationException("OAuth 授权已取消", failure)
            }
            _oauthFlow.value = McpOAuthFlowState.Failed(failure.message ?: "OAuth 授权失败")
            throw failure
        } finally {
            if (authCancellation === cancellation) authCancellation = null
        }
    }

    /** 取消进行中的浏览器授权。 */
    fun cancelOAuthFlow() {
        authCancellation?.cancel()
        authCancellation = null
        _oauthFlow.value = McpOAuthFlowState.Idle
    }

    /** 重新打开当前等待中的浏览器授权地址。 */
    fun onOpenOAuthBrowser() {
        val state = _oauthFlow.value as? McpOAuthFlowState.WaitingForBrowser ?: return
        openMcpOAuthBrowser(appContext(), state.authorizationUrl)?.let { message ->
            _oauthFlow.value = McpOAuthFlowState.Failed(message)
        }
    }

    /** 获取应用上下文用于打开系统浏览器。 */
    private fun appContext(): Context =
        AppRuntimeContext.application.applicationContext

    /**
     * 把异常映射为连接失败类别。
     *
     * @return 失败类别
     * @author Joker.X
     */
    private fun Throwable.toFailureCode(): McpFailureCode = when (this) {
        is McpFailure -> code
        is McpOAuthException -> McpFailureCode.OAUTH_REAUTH_REQUIRED
        else -> McpFailureCode.UNKNOWN
    }
}
