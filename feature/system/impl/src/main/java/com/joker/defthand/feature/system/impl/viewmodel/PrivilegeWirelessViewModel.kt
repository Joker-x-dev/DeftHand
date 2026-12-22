package com.joker.defthand.feature.system.impl.viewmodel

import android.os.Build
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.system.impl.pairing.PairingChannelHealth
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingCoordinator
import com.joker.defthand.feature.system.impl.pairing.WirelessPairingStatus
import com.joker.defthand.feature.system.impl.pairing.notification.WirelessPairingNotifier
import com.joker.defthand.feature.system.impl.pairing.setup.AssistedDeveloperSetup
import com.joker.defthand.feature.system.impl.pairing.setup.AssistedDeveloperSetup.AssistOutcome
import com.joker.defthand.feature.system.impl.pairing.setup.PairingSettingsLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 无线调试子标签 ViewModel。
 *
 * 聚合配对会话状态、通知权限与通知渠道状态，并承接一键协助、重试和跳转系统设置等操作；
 * 配对码的自动读取、通知栏输入与自动返回由进程级配对协调器统一驱动。
 *
 * @author Joker.X
 */
@HiltViewModel
internal class PrivilegeWirelessViewModel @Inject constructor() : BaseViewModel() {

    /** 特权服务是否正在启动。 */
    val starting: StateFlow<Boolean> = PrivilegeState.uiState
        .map { it.starting }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 无线调试是否已连接。 */
    val connected: StateFlow<Boolean> = PrivilegeState.uiState
        .map { it.privilegeConnected }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 当前配对状态。 */
    val pairingStatus = WirelessPairingCoordinator.status

    /** 配对服务发现状态。 */
    val pairingDiscovery = WirelessPairingCoordinator.discovery

    /** 配对会话是否进行中。 */
    val pairingActive = WirelessPairingCoordinator.active

    /** 是否处于重新配对流程。 */
    val pairingRepairing = WirelessPairingCoordinator.repairing

    /** 通知权限是否已开启。 */
    val notificationsEnabled: StateFlow<Boolean> = CapabilityState.observe(listOf(Capability.NOTIFY))
        .map { it[Capability.NOTIFY] }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 无障碍通道是否可用。 */
    val accessibilityEnabled: StateFlow<Boolean> = A11yRuntime.windowRunning

    /** 配对通知渠道健康度，用于提示渠道被关闭或降级。 */
    private val _channelHealth = MutableStateFlow(PairingChannelHealth.Ready)

    /** 对外暴露的配对通知渠道健康度。 */
    val channelHealth: StateFlow<PairingChannelHealth> = _channelHealth.asStateFlow()

    /**
     * 刷新配对通知渠道健康度。
     *
     * 由页面在进入前台与通知权限变化时调用，读取渠道状态不创建或修改渠道。
     *
     * @author Joker.X
     */
    fun refreshChannelHealth() {
        viewModelScope.launch {
            _channelHealth.value = withContext(Dispatchers.IO) {
                WirelessPairingNotifier.channelHealth(AppRuntimeContext.application)
            }
        }
    }

    /**
     * 一键开始配对：通过无障碍自动完成开发者选项与无线调试引导，并启动配对会话。
     *
     * 无障碍不可用时回退为打开开发者选项并启动会话，由用户在系统配对弹窗出现后从通知栏输入配对码。
     *
     * @author Joker.X
     */
    fun onStartPairing() {
        if (!ensurePairingAvailable()) return
        viewModelScope.launch {
            // 已连接或已失败时先重置状态，使自动引导进入重新配对流程
            val status = WirelessPairingCoordinator.status.value
            if (status is WirelessPairingStatus.Running || status is WirelessPairingStatus.Failed) {
                WirelessPairingCoordinator.rePair()
            }
            runAssistedSetup()
        }
    }

    /** 取消当前配对会话。 */
    fun onCancelPairing() {
        WirelessPairingCoordinator.cancel()
    }

    /**
     * 重新配对：重置配对状态并再次执行自动引导。
     *
     * @author Joker.X
     */
    fun onRePair() {
        if (!ensurePairingAvailable()) return
        WirelessPairingCoordinator.rePair()
        viewModelScope.launch {
            runAssistedSetup()
        }
    }

    /**
     * 校验无线调试配对的前置条件。
     *
     * @return 满足 Android 11 且通知或无障碍至少一项可用时返回 true
     */
    private fun ensurePairingAvailable(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            AppSnackbar.show(SystemRes.string.privilege_wireless_requires_android11)
            return false
        }
        if (!notificationsEnabled.value && !accessibilityEnabled.value) {
            AppSnackbar.show(SystemRes.string.privilege_wireless_requires_notify_or_a11y)
            return false
        }
        return true
    }

    /** 执行自动引导并按结果处理回退流程。 */
    private suspend fun runAssistedSetup() {
        when (AssistedDeveloperSetup.run(AppRuntimeContext.application)) {
            AssistOutcome.Done -> Unit
            AssistOutcome.Stopped -> {
                PairingSettingsLauncher.openDeveloperSettings(AppRuntimeContext.application)
                WirelessPairingCoordinator.begin()
            }
            AssistOutcome.NeedsComputer -> AppSnackbar.show(SystemRes.string.privilege_wireless_needs_computer)
            AssistOutcome.Failed -> {
                PairingSettingsLauncher.openDeveloperSettings(AppRuntimeContext.application)
                WirelessPairingCoordinator.begin()
                AppSnackbar.show(SystemRes.string.privilege_wireless_assist_failed)
            }
        }
    }
}
