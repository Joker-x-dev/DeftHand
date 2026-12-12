package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.model.McpServersNotice
import com.joker.defthand.feature.ai.impl.model.validateMcpEditorDraft
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionStatus
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpConnectionTest
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.McpServerManager
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * MCP 服务器页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；服务器列表、编辑草稿、表单错误、连接测试结果、保存中标记、
 * 待确认删除项与操作提示都是独立业务状态。ViewModel 负责校验输入、读写仓库并驱动连接管理：
 * 保存启用中的服务器后立即刷新其工具，停用或删除后立即注销。
 *
 * @param repository 服务器配置仓库
 * @param manager 连接与工具登记管理
 * @author Joker.X
 */
@HiltViewModel
internal class McpServersViewModel @Inject constructor(
    private val repository: McpServerRepository,
    private val manager: McpServerManager,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<McpServersUiState>(McpServersUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<McpServersUiState> = _uiState.asStateFlow()

    /** 编辑草稿可变状态源，null 表示编辑弹层关闭。 */
    private val _editor = MutableStateFlow<McpServerEditorDraft?>(null)

    /** 对外暴露的编辑草稿。 */
    val editor: StateFlow<McpServerEditorDraft?> = _editor.asStateFlow()

    /** 表单校验错误可变状态源。 */
    private val _editorError = MutableStateFlow<McpEditorError?>(null)

    /** 对外暴露的表单校验错误。 */
    val editorError: StateFlow<McpEditorError?> = _editorError.asStateFlow()

    /** 连接测试状态可变状态源。 */
    private val _testState = MutableStateFlow<McpServerTestState>(McpServerTestState.Idle)

    /** 对外暴露的连接测试状态。 */
    val testState: StateFlow<McpServerTestState> = _testState.asStateFlow()

    /** 保存中标记可变状态源。 */
    private val _saving = MutableStateFlow(false)

    /** 对外暴露的保存中标记。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** 待确认删除的服务器可变状态源。 */
    private val _pendingDelete = MutableStateFlow<McpServerCard?>(null)

    /** 对外暴露的待确认删除服务器。 */
    val pendingDelete: StateFlow<McpServerCard?> = _pendingDelete.asStateFlow()

    /** 操作提示可变状态源。 */
    private val _notice = MutableStateFlow<McpServersNotice?>(null)

    /** 对外暴露的操作提示。 */
    val notice: StateFlow<McpServersNotice?> = _notice.asStateFlow()

    /** 对外暴露的服务器列表，配置与连接状态在合并层完成合并。 */
    val servers: StateFlow<List<McpServerCard>> = combine(
        repository.servers,
        manager.states,
    ) { servers, states ->
        servers.map { config ->
            val state = states[config.id]
            McpServerCard(
                id = config.id,
                name = config.name,
                url = config.url,
                enabled = config.enabled,
                status = state?.status ?: McpConnectionStatus.IDLE,
                protocolVersion = state?.protocolVersion.orEmpty(),
                toolCount = state?.toolCount ?: 0,
                registeredCount = state?.registeredCount ?: 0,
                conflictCount = state?.conflictCount ?: 0,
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
        _editor.value = McpServerEditorDraft.from(config)
    }

    /** 关闭编辑弹层。 */
    fun onEditorDismiss() {
        _editor.value = null
        _editorError.value = null
        _testState.value = McpServerTestState.Idle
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
        // 地址变化后旧的测试结果不再可信。
        _testState.value = McpServerTestState.Idle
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

    /** 添加一行请求头。 */
    fun onHeaderAdd() {
        val draft = _editor.value ?: return
        _editor.value = draft.copy(headers = draft.headers + ProviderCustomHeader("", ""))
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
        viewModelScope.launch {
            _testState.value = McpServerTestState.Running
            _testState.value = when (val result = manager.testConnection(draft.toConfig())) {
                is McpConnectionTest.Success -> McpServerTestState.Success(
                    protocolVersion = result.protocolVersion,
                    serverName = result.serverName,
                    toolCount = result.toolCount,
                    truncated = result.truncated,
                )

                is McpConnectionTest.Failure -> McpServerTestState.Failure(
                    code = result.code,
                    detail = result.detail,
                )
            }
        }
    }

    /** 校验并保存编辑草稿。 */
    fun onSave() {
        val draft = _editor.value ?: return
        val error = validateMcpEditorDraft(draft)
        if (error != null) {
            _editorError.value = error
            return
        }
        viewModelScope.launch {
            _saving.value = true
            val config = draft.toConfig()
            val saved = if (draft.isNew) {
                repository.addServer(config)
            } else {
                repository.updateServer(config).map { config }
            }
            _saving.value = false
            saved.onSuccess { stored ->
                _editor.value = null
                _editorError.value = null
                _testState.value = McpServerTestState.Idle
                _notice.value = McpServersNotice.SAVED
                // 启用状态决定是否需要重新发现工具；停用时确保旧工具被注销。
                if (stored.enabled) {
                    manager.scheduleRefresh(stored.id)
                } else {
                    manager.scheduleRelease(stored.id)
                }
            }.onFailure {
                _notice.value = McpServersNotice.SAVE_FAILED
            }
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
                    if (enabled) {
                        manager.scheduleRefresh(card.id)
                    } else {
                        manager.scheduleRelease(card.id)
                    }
                }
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

    /** 确认删除。 */
    fun onDeleteConfirm() {
        val card = _pendingDelete.value ?: return
        _pendingDelete.value = null
        viewModelScope.launch {
            repository.deleteServer(card.id)
                .onSuccess {
                    manager.scheduleRelease(card.id)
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
     * 更新指定下标的请求头。
     *
     * @param index 请求头下标
     * @param transform 请求头变换
     * @author Joker.X
     */
    private fun updateHeader(index: Int, transform: (ProviderCustomHeader) -> ProviderCustomHeader) {
        val draft = _editor.value ?: return
        if (index !in draft.headers.indices) return
        val headers = draft.headers.toMutableList()
        headers[index] = transform(headers[index])
        _editor.value = draft.copy(headers = headers)
        _editorError.value = null
    }

    /** 读取持久化配置并进入对应页面阶段。 */
    private fun load() {
        viewModelScope.launch {
            _uiState.value = McpServersUiState.Loading
            // 进入页面即按已保存配置发现工具，保证进程重启后模型目录同样可用。
            manager.start()
            _uiState.value = if (repository.reload().isSuccess) {
                McpServersUiState.Success
            } else {
                McpServersUiState.Error
            }
        }
    }

    private companion object {

        /** 页面不可见后保留状态的等待时长。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}