package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerClientConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.state.McpServerCallsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 本地 MCP 服务调用记录页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载，调用记录作为独立只读状态流暴露；读取时只保留最近 24 小时的记录，
 * 记录内容仅包含工具名、客户端名称、结果码与耗时等允许的元信息。
 *
 * @author Joker.X
 */
@HiltViewModel
internal class McpServerCallsViewModel @Inject constructor() : BaseViewModel() {

    /** 页面阶段状态源。 */
    private val _uiState = MutableStateFlow<McpServerCallsUiState>(McpServerCallsUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<McpServerCallsUiState> = _uiState.asStateFlow()

    /** 最近 24 小时内的调用记录，按时间倒序。 */
    private val _calls = MutableStateFlow<List<McpServerCallRecord>>(emptyList())

    /** 对外暴露的最近 24 小时调用记录。 */
    val calls: StateFlow<List<McpServerCallRecord>> = _calls.asStateFlow()

    /**
     * 刷新最近 24 小时的调用记录。
     *
     * @param nowMs 当前时间毫秒数
     */
    fun refresh(nowMs: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            runCatching {
                McpServerClientConfig.recentCalls(McpServerHost.recentCalls.value, nowMs)
            }.onSuccess { records ->
                _calls.value = records
                _uiState.value = McpServerCallsUiState.Success
            }.onFailure {
                _uiState.value = McpServerCallsUiState.Error
            }
        }
    }

    /** 重新加载调用记录。 */
    fun retry() {
        _uiState.value = McpServerCallsUiState.Loading
        refresh()
    }
}
