package com.joker.defthand.feature.system.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes

/**
 * Root 子标签 ViewModel。
 *
 * 展示 Root 探测状态，并在用户确认后以 Root 拉起特权服务。
 *
 * @author Joker.X
 */
@HiltViewModel
class PrivilegeRootViewModel @Inject constructor() : BaseViewModel() {

    /** 全局执行通道状态，提供 Root 可用性与启动中标记。 */
    val uiState: StateFlow<PrivilegeUiState> = PrivilegeState.uiState

    init {
        refresh()
    }

    /**
     * 重新探测设备 Root 可用性。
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
