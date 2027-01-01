package com.joker.defthand.feature.ai.impl.viewmodel

import android.app.NotificationManager
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpExposureTier
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpLocalNetworkPermission
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerCallRecord
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHost
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHostDependencies
import com.joker.defthand.feature.ai.impl.runtime.mcp.server.McpServerHostSettings
import com.joker.defthand.feature.ai.impl.state.McpServerHostUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 本地 MCP 服务设置页 ViewModel。
 *
 * 页面阶段由 [uiState] 承载；服务配置、运行状态、明文访问令牌、当前可用分级、通知权限与
 * 本地网络权限都是独立业务状态。配置变更经仓库持久化后立即应用到服务宿主；访问令牌只在内存中
 * 保留，页面销毁后由系统回收。
 *
 * @param dependencies 本地 MCP 服务运行期依赖
 * @author Joker.X
 */
@HiltViewModel
internal class McpServerHostViewModel @Inject constructor(
    private val dependencies: McpServerHostDependencies,
) : BaseViewModel() {

    /** 页面阶段状态源。 */
    private val _uiState = MutableStateFlow<McpServerHostUiState>(McpServerHostUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<McpServerHostUiState> = _uiState.asStateFlow()

    /** 对外暴露的服务配置，直接来自持久化仓库。 */
    val settings: StateFlow<McpServerHostSettings> = dependencies.settingsRepository.settings

    /** 对外暴露的服务运行状态。 */
    val status: StateFlow<McpServerHost.Status> = McpServerHost.status

    /** 对外暴露的内存调用记录，按时间倒序。 */
    val recentCalls: StateFlow<List<McpServerCallRecord>> = McpServerHost.recentCalls

    /** 明文访问令牌状态源，null 表示尚未读取。 */
    private val _token = MutableStateFlow<String?>(null)

    /** 对外暴露的明文访问令牌，仅用于设置页展示与复制。 */
    val token: StateFlow<String?> = _token.asStateFlow()

    /** 当前设备存在可用对外工具的分级；null 表示尚未计算完成。 */
    private val _availableTiers = MutableStateFlow<Set<McpExposureTier>?>(null)

    /** 对外暴露的当前可用分级。 */
    val availableTiers: StateFlow<Set<McpExposureTier>?> = _availableTiers.asStateFlow()

    /** 系统通知是否可用。 */
    private val _notificationsEnabled = MutableStateFlow(isNotificationsEnabled())

    /** 对外暴露的系统通知可用状态。 */
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    /** 本地网络权限是否已具备。 */
    private val _localNetworkGranted = MutableStateFlow(McpLocalNetworkPermission.isGranted(dependencies.context))

    /** 对外暴露的本地网络权限状态。 */
    val localNetworkGranted: StateFlow<Boolean> = _localNetworkGranted.asStateFlow()

    /** 设备当前是否具备可用的 Root 能力，用于允许 Root 开关的可交互状态。 */
    val rootAvailable: StateFlow<Boolean> = dependencies.capabilityState.capabilities
        .map { capabilities -> capabilities.rootAvailable }
        .stateIn(viewModelScope, SharingStarted.Eagerly, dependencies.capabilityState.capabilities.value.rootAvailable)

    /** 服务已连接且实际身份为 Shell。 */
    val shellAvailable: StateFlow<Boolean> = dependencies.capabilityState.capabilities
        .map { it.shellAvailable }
        .stateIn(viewModelScope, SharingStarted.Eagerly, dependencies.capabilityState.capabilities.value.shellAvailable)

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { dependencies.settingsRepository.token() } }
            loaded.onSuccess { value -> _token.value = value }
                .onFailure { failure ->
                    AppLogger.d("本地 MCP 令牌读取失败", "type=" + failure.javaClass.simpleName)
                    _uiState.value = McpServerHostUiState.Error
                    return@launch
                }
            refreshAvailability()
            _uiState.value = McpServerHostUiState.Success
        }
    }

    /** 页面回到前台时重新读取权限并刷新可用分级。 */
    fun onPageResumed() {
        dependencies.capabilityState.refresh()
        _notificationsEnabled.value = isNotificationsEnabled()
        _localNetworkGranted.value = McpLocalNetworkPermission.isGranted(dependencies.context)
        if (_uiState.value == McpServerHostUiState.Success) {
            refreshAvailability()
        }
    }

    /**
     * 读取失败后的重试入口：重新加载令牌并恢复页面阶段。
     *
     * @author Joker.X
     */
    fun retry() {
        _uiState.value = McpServerHostUiState.Loading
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { dependencies.settingsRepository.token() } }
            loaded.onSuccess { value ->
                _token.value = value
                refreshAvailability()
                _uiState.value = McpServerHostUiState.Success
            }.onFailure {
                _uiState.value = McpServerHostUiState.Error
            }
        }
    }

    /** 重新计算当前设备与配置下存在可用工具的分级。 */
    private fun refreshAvailability() {
        viewModelScope.launch {
            _availableTiers.value = withContext(Dispatchers.IO) {
                val settings = dependencies.settingsRepository.settings.value
                runCatching { dependencies.catalogAvailability.availableTiers(settings) }.getOrNull()
            }
        }
    }

    /** 判断系统通知当前是否可用。 */
    private fun isNotificationsEnabled(): Boolean = runCatching {
        dependencies.context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }.getOrDefault(false)

    /**
     * 持久化配置变更并立即应用到服务宿主。
     *
     * @param transform 旧配置到新配置的转换
     */
    private fun update(transform: (McpServerHostSettings) -> McpServerHostSettings) {
        viewModelScope.launch(Dispatchers.IO) {
            val previous = dependencies.settingsRepository.settings.value
            dependencies.settingsRepository.update(transform)
            McpServerHost.applySettings(dependencies.context)
            val current = dependencies.settingsRepository.settings.value
            if (current.allowRoot != previous.allowRoot || current.allowShell != previous.allowShell) {
                refreshAvailability()
            }
        }
    }

    /**
     * 切换服务总开关。
     *
     * @param enabled 是否启用
     */
    fun onEnabledChange(enabled: Boolean) {
        update { it.copy(enabled = enabled) }
    }

    /**
     * 切换局域网访问。
     *
     * @param enabled 是否允许局域网访问
     */
    fun onLanEnabledChange(enabled: Boolean) {
        update { it.copy(lanEnabled = enabled) }
        if (enabled) _localNetworkGranted.value = McpLocalNetworkPermission.isGranted(dependencies.context)
    }

    /**
     * 更新首选监听端口；端口变化会重新绑定监听。
     *
     * @param port 合法端口号
     */
    fun onPortChange(port: Int) {
        update { it.copy(port = port.coerceIn(1024, 65535)) }
    }

    /**
     * 切换单个开放分级。
     *
     * @param tier 目标分级
     * @param enabled 是否开放
     */
    fun onTierEnabledChange(tier: McpExposureTier, enabled: Boolean) {
        update { next ->
            next.copy(tiers = if (enabled) next.tiers + tier else next.tiers - tier)
        }
    }

    /**
     * 切换允许 Root 能力。
     *
     * @param enabled 是否允许
     */
    fun onAllowRootChange(enabled: Boolean) {
        if (!enabled || dependencies.capabilityState.snapshot().rootAvailable) {
            update { it.copy(allowRoot = enabled) }
        }
    }

    /**
     * 外部 Shell 调用需独立确认，断连时仍可关闭。
     * @param enabled 是否允许外部 Shell 调用
     */
    fun onAllowShellChange(enabled: Boolean) {
        if (!enabled || dependencies.capabilityState.snapshot().shellAvailable) {
            update { it.copy(allowShell = enabled) }
        }
    }

    /**
     * 切换敏感调用确认开关。
     *
     * @param enabled 是否开启确认
     */
    fun onConfirmSensitiveChange(enabled: Boolean) {
        update { it.copy(confirmSensitive = enabled) }
    }

    /** 重新生成访问令牌，旧令牌立即失效并撤销临时授权。 */
    fun regenerateToken() {
        viewModelScope.launch {
            val value = withContext(Dispatchers.IO) { McpServerHost.regenerateToken(dependencies.context) }
            _token.value = value
        }
    }
}
