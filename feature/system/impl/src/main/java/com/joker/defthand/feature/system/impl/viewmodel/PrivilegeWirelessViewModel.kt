package com.joker.defthand.feature.system.impl.viewmodel

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.automation.privilege.adb.WirelessAdbDiscovery
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.foundation.util.log.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 无线调试子标签 ViewModel。
 *
 * 负责发现系统配对服务、提交配对码、发现连接服务并拉起特权服务；
 * 全部依赖系统无线调试，无需安装第三方应用。
 *
 * @author Joker.X
 */
@HiltViewModel
class PrivilegeWirelessViewModel @Inject constructor() : BaseViewModel() {

    /** 特权服务是否正在启动。 */
    val starting: StateFlow<Boolean> = PrivilegeState.uiState
        .map { it.starting }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 无线调试是否已在本会话完成配对。 */
    private val _adbPaired = MutableStateFlow(false)

    /** 对外暴露的无线调试配对状态。 */
    val adbPaired: StateFlow<Boolean> = _adbPaired.asStateFlow()

    /**
     * 无线调试连接：自动发现系统配对服务，再弹出配对码输入。
     *
     * 配对服务只有在系统「使用配对码配对设备」弹层打开时才会广播，因此用户需先打开该弹层。
     *
     * @author Joker.X
     */
    fun onConnectWireless() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            AppSnackbar.show(SystemRes.string.privilege_wireless_requires_android11)
            return
        }
        viewModelScope.launch {
            AppSnackbar.show(SystemRes.string.privilege_wireless_searching)
            val pairing = WirelessAdbDiscovery.discover(WirelessAdbDiscovery.TLS_PAIRING)
            if (pairing == null) {
                AppSnackbar.show(SystemRes.string.privilege_wireless_pairing_service_not_found)
                return@launch
            }
            AppDialogState.input(
                title = AppDialogState.resolveString(SystemRes.string.privilege_wireless_pair_title),
                summary = AppDialogState.resolveString(SystemRes.string.privilege_wireless_pair_summary),
                label = AppDialogState.resolveString(SystemRes.string.privilege_wireless_pair_code_label),
                maxLength = 6,
                onConfirm = { code -> onPairingCodeSubmit(code, pairing.second) },
            )
        }
    }

    /**
     * 提交配对码：配对成功后发现连接服务并连接。
     *
     * @param code 系统「使用配对码配对设备」显示的配对码
     * @param pairingPort 发现到的配对端口
     * @author Joker.X
     */
    private fun onPairingCodeSubmit(code: String, pairingPort: Int) {
        viewModelScope.launch {
            PrivilegeState.pairAdb(code, pairingPort)
                .onSuccess { _adbPaired.value = true }
                .onFailure { error ->
                    AppSnackbar.show(
                        AppSnackbar.resolveString(
                            SystemRes.string.privilege_wireless_pair_failed,
                            error.message.orEmpty(),
                        ),
                    )
                    return@launch
                }
            connectWireless()
        }
    }

    /**
     * 发现无线调试连接服务并拉起特权服务。
     *
     * @author Joker.X
     */
    private suspend fun connectWireless() {
        val connect = WirelessAdbDiscovery.discover(WirelessAdbDiscovery.TLS_CONNECT)
        if (connect == null) {
            AppSnackbar.show(SystemRes.string.privilege_wireless_connect_service_not_found)
            return
        }
        PrivilegeState.startByAdb(connect.second).onFailure { error ->
            AppSnackbar.show(
                AppSnackbar.resolveString(CoreRes.string.system_privilege_start_failed, error.message.orEmpty()),
            )
        }
    }

    /**
     * 打开系统开发者选项页面，供用户开启无线调试。
     *
     * @author Joker.X
     */
    fun onOpenDeveloperSettings() {
        runCatching {
            AppRuntimeContext.application.startActivity(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { AppLogger.d("打开开发者选项失败", it) }
    }
}
