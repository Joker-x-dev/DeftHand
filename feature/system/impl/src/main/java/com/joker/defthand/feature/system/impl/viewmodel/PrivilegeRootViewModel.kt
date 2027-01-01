package com.joker.defthand.feature.system.impl.viewmodel

import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.permission.PermissionGate
import kotlinx.coroutines.withTimeoutOrNull
import com.joker.defthand.feature.system.impl.R as ImplRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes

/**
 * Root 分组 ViewModel。
 *
 * 展示 Root 探测状态，并在用户确认后以 Root 拉起特权服务。
 *
 * @author Joker.X
 */
@HiltViewModel
class PrivilegeRootViewModel @Inject constructor() : BaseViewModel() {
    /** 与本次导航绑定的授权复检，配置变化时由 ViewModel 保留。 */
    private val onPrivilegeReturn = PermissionGate.takePrivilegeReturn()

    /** 连接页退出后恢复原入口的授权检查。 */
    override fun onCleared() {
        super.onCleared()
        onPrivilegeReturn?.invoke()
    }


    /** 确认中断当前连接，避免误停正在执行的规则或录制。 */
    fun confirmDisconnect() {
        val expected = privilegeContextFlow.value ?: return
        if (uiState.value.starting) return
        val title = AppDialogState.resolveString(ImplRes.string.impl_service_disconnect)
        AppDialogState.confirm(
            title = title,
            summary = AppDialogState.resolveString(ImplRes.string.impl_service_disconnect_warning),
            confirmText = title,
            cancelText = AppDialogState.resolveString(CoreRes.string.action_cancel),
            destructive = true,
            onConfirm = {
                PrivilegeState.disconnect(expected) {
                    AppSnackbar.show(ImplRes.string.impl_service_disconnect_failed)
                }
            },
        )
    }

    /** 只展示当前高级服务实例的提交结果，切换时取消观察旧服务。 */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val touchSubmission: StateFlow<Boolean?> = privilegeContextFlow
        .flatMapLatest { it?.lastTouchSubmission ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 防止重复提交 Shizuku 授权请求。 */
    private var requesting = false

    /** 从系统设置或 Shizuku 返回时刷新连接条件。 */
    fun refreshShizuku() {
        PrivilegeState.refreshShizuku()
        PrivilegeState.refreshAccessibilityPermission()
    }

    /** 仅响应主动点击，授权成功后通过原连接方式启动服务。 */
    fun connectShizuku() {
        if (requesting || uiState.value.starting || uiState.value.privilegeConnected) return
        requesting = true
        viewModelScope.launch {
            try {
                if (!uiState.value.shizuku.authorized &&
                    withTimeoutOrNull(SHIZUKU_AUTH_TIMEOUT_MS) { PrivilegeState.requestShizukuPermission() } != true
                ) {
                    AppSnackbar.show(ImplRes.string.impl_shizuku_denied)
                    return@launch
                }
                if (!uiState.value.privilegeConnected) {
                    PrivilegeState.startByShizuku().onFailure { error ->
                        AppSnackbar.show(AppSnackbar.resolveString(CoreRes.string.system_privilege_start_failed, error.message.orEmpty()))
                    }
                }
            } finally {
                requesting = false
                refreshShizuku()
            }
        }
    }

    private companion object {
        /** 授权界面等待上限。 */
        const val SHIZUKU_AUTH_TIMEOUT_MS = 60_000L
    }

    /** 全局执行通道状态，提供 su 文件可见性与启动中标记。 */
    val uiState: StateFlow<PrivilegeUiState> = PrivilegeState.uiState

    /**
     * 重新探测设备的 su 文件可见性。
     *
     * @author Joker.X
     */
    fun refresh() {
        PrivilegeState.refreshRoot()
    }

    /**
     * 通过 Root 启动特权服务。
     *
     * @author Joker.X
     */
    fun startByRoot() {
        viewModelScope.launch {
            PrivilegeState.startByRoot().onFailure { error ->
                AppSnackbar.show(
                    AppSnackbar.resolveString(CoreRes.string.system_privilege_start_failed, error.message.orEmpty()),
                )
            }
        }
    }
}
