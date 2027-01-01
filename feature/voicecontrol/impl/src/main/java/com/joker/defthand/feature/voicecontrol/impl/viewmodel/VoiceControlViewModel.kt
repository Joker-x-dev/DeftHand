package com.joker.defthand.feature.voicecontrol.impl.viewmodel

import androidx.lifecycle.viewModelScope
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import com.joker.defthand.core.automation.privilege.PrivilegeState
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.permission.CapabilityRequest
import com.joker.defthand.core.permission.PermissionGate
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlPermissions
import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import com.joker.defthand.feature.voicecontrol.api.repository.VoiceControlPreferencesRepository
import com.joker.defthand.feature.voicecontrol.impl.data.VoiceControlTargetAppRepository
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlAuthRepository
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlLoginError
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlLoginResult
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlAccessibilityStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlAccountStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlNotice
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlPrimaryAction
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlPrivilegeStatus
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlTargetApp
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlSessionError
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlSessionController
import com.joker.defthand.feature.voicecontrol.impl.service.VoiceControlSessionService
import com.joker.defthand.feature.voicecontrol.impl.runtime.VoiceControlSessionPhase
import com.joker.defthand.feature.voicecontrol.impl.model.resolveVoiceControlPrimaryAction
import com.joker.defthand.feature.voicecontrol.impl.state.VoiceControlUiState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 语音操控页面 ViewModel。
 *
 * 观察账号、权限、目标应用与独立偏好，推导主按钮动作并把用户操作写入偏好仓库；
 * 页面只接收状态快照与回调，不直接访问仓库或特权服务。
 *
 * @param preferencesRepository 语音操控偏好仓库
 * @param targetAppRepository 目标应用仓库
 * @param authRepository ChatGPT 账号仓库
 * @param sessionController 语音会话控制器
 * @param context 应用上下文，用于创建屏幕采集授权 Intent
 * @author Joker.X
 */
@HiltViewModel
internal class VoiceControlViewModel @Inject constructor(
    private val preferencesRepository: VoiceControlPreferencesRepository,
    private val targetAppRepository: VoiceControlTargetAppRepository,
    private val authRepository: VoiceControlAuthRepository,
    private val sessionController: VoiceControlSessionController,
    @ApplicationContext private val context: Context,
) : BaseViewModel() {

    /** 页面阶段，恢复登录会话完成后进入就绪态。 */
    private val mutableUiState = MutableStateFlow<VoiceControlUiState>(VoiceControlUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<VoiceControlUiState> = mutableUiState.asStateFlow()

    /** 账号状态，已持有加密会话时为已登录，否则为未登录。 */
    val accountStatus: StateFlow<VoiceControlAccountStatus> = authRepository.signedIn
        .map { signedIn ->
            if (signedIn) VoiceControlAccountStatus.SIGNED_IN else VoiceControlAccountStatus.NOT_LOGGED_IN
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = VoiceControlAccountStatus.NOT_LOGGED_IN,
        )

    /** 无障碍服务状态，来源为全局执行通道快照。 */
    val accessibilityStatus: StateFlow<VoiceControlAccessibilityStatus> = PrivilegeState.uiState
        .map { state ->
            when {
                state.a11yRunning -> VoiceControlAccessibilityStatus.CONNECTED
                state.a11yEnabled -> VoiceControlAccessibilityStatus.DISCONNECTED
                else -> VoiceControlAccessibilityStatus.DISABLED
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = VoiceControlAccessibilityStatus.DISABLED,
        )

    /** 高级权限状态，来源为全局执行通道快照。 */
    val privilegeStatus: StateFlow<VoiceControlPrivilegeStatus> = PrivilegeState.uiState
        .map { state ->
            when {
                state.privilegedExecution -> VoiceControlPrivilegeStatus.CONNECTED
                state.starting && !state.disconnecting -> VoiceControlPrivilegeStatus.CONNECTING
                else -> VoiceControlPrivilegeStatus.UNAVAILABLE
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = VoiceControlPrivilegeStatus.UNAVAILABLE,
        )

    /** 语音操控本地偏好。 */
    val preferences: StateFlow<VoiceControlPreferences> = preferencesRepository.preferences

    /** 可选目标应用列表，按名称排序并过滤不可启动应用。 */
    val targetApps: StateFlow<List<VoiceControlTargetApp>> = targetAppRepository.targetApps
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** 当前生效的目标应用，未选择或应用已卸载时为 null。 */
    val targetApp: StateFlow<VoiceControlTargetApp?> = combine(
        preferences,
        targetApps,
    ) { currentPreferences, apps ->
        apps.firstOrNull { app -> app.packageName == currentPreferences.targetAppPackage }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    /** 主按钮当前应执行的动作，按账号到目标应用的优先级推导。 */
    val primaryAction: StateFlow<VoiceControlPrimaryAction> = combine(
        accountStatus,
        accessibilityStatus,
        privilegeStatus,
        preferences,
        targetApp,
    ) { account, accessibility, privilege, currentPreferences, app ->
        resolveVoiceControlPrimaryAction(
            accountStatus = account,
            accessibilityStatus = accessibility,
            privilegeStatus = privilege,
            preferences = currentPreferences,
            targetApp = app,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VoiceControlPrimaryAction.VIEW_REASON,
    )

    /** 当前需要展示的原因提示。 */
    private val mutableNotice = MutableStateFlow<VoiceControlNotice?>(null)

    /** 对外暴露的原因提示，非空时展示提示对话框。 */
    val notice: StateFlow<VoiceControlNotice?> = mutableNotice.asStateFlow()

    /** 目标应用选择器是否显示。 */
    private val mutableTargetSelectorVisible = MutableStateFlow(false)

    /** 对外暴露的目标应用选择器显示状态。 */
    val targetSelectorVisible: StateFlow<Boolean> = mutableTargetSelectorVisible.asStateFlow()

    /** 登录流程是否进行中。 */
    private val mutableLoggingIn = MutableStateFlow(false)

    /** 对外暴露的登录进行状态。 */
    val isLoggingIn: StateFlow<Boolean> = mutableLoggingIn.asStateFlow()

    /** 最近一次登录失败原因。 */
    private val mutableLoginError = MutableStateFlow<VoiceControlLoginError?>(null)

    /** 对外暴露的登录失败原因，非空时展示错误提示。 */
    val loginError: StateFlow<VoiceControlLoginError?> = mutableLoginError.asStateFlow()

    /** 语音会话阶段。 */
    val sessionPhase: StateFlow<VoiceControlSessionPhase> = sessionController.phase

    /** 最近一次语音会话错误。 */
    val sessionError: StateFlow<VoiceControlSessionError?> = sessionController.error

    /** 一次性请求打开的屏幕采集授权 Intent 状态源。 */
    private val mutableCaptureRequest = MutableStateFlow<android.content.Intent?>(null)

    /** 对外暴露的屏幕采集授权 Intent，页面消费后清空。 */
    val captureRequest: StateFlow<android.content.Intent?> = mutableCaptureRequest.asStateFlow()

    /** 账号操作菜单是否显示。 */
    private val mutableAccountMenuVisible = MutableStateFlow(false)

    /** 对外暴露的账号操作菜单显示状态。 */
    val accountMenuVisible: StateFlow<Boolean> = mutableAccountMenuVisible.asStateFlow()

    /** 主屏采集结果只允许当前页面请求消费一次。 */
    private var awaitingCapture = false

    init {
        // 从加密存储恢复登录状态，完成后放开页面内容。
        viewModelScope.launch {
            authRepository.restoreSession()
            mutableUiState.value = VoiceControlUiState.Ready
        }
    }

    /** 点击主按钮。 */
    fun onPrimaryActionClick() {
        if (mutableLoggingIn.value) return
        when (primaryAction.value) {
            VoiceControlPrimaryAction.VIEW_REASON ->
                mutableNotice.value = VoiceControlNotice.ACCOUNT_UNAVAILABLE

            VoiceControlPrimaryAction.LOGIN,
            VoiceControlPrimaryAction.RE_LOGIN,
            -> startLogin(switching = false)

            VoiceControlPrimaryAction.SWITCH_ACCOUNT -> startLogin(switching = true)

            VoiceControlPrimaryAction.REQUEST_ACCESSIBILITY,
            VoiceControlPrimaryAction.WAIT_ACCESSIBILITY,
            -> PermissionGate.ensure(PermissionMode.ACCESSIBILITY_OVERLAY) {}

            VoiceControlPrimaryAction.REQUEST_PRIVILEGE -> PermissionGate.ensure(PermissionMode.PIP) {}

            VoiceControlPrimaryAction.SELECT_TARGET_APP -> {
                mutableTargetSelectorVisible.value = true
            }

            VoiceControlPrimaryAction.START -> startSession()
        }
    }

    /** 账号与目标通过校验后再申请音频权限，避免授权返回时启动已切换的目标。 */
    private fun startSession() {
        if (sessionPhase.value != VoiceControlSessionPhase.IDLE || awaitingCapture) return
        val selected = preferences.value
        val request = CapabilityRequest.all(VoiceControlPermissions.required(selected.pipEnabled))
        PermissionGate.ensure(request) { granted ->
            if (!granted || preferences.value != selected || primaryAction.value != VoiceControlPrimaryAction.START ||
                sessionPhase.value != VoiceControlSessionPhase.IDLE || awaitingCapture
            ) return@ensure
            if (selected.pipEnabled) {
                startSessionService(null)
                return@ensure
            }
            val intent = sessionController.createScreenCaptureIntent()
            if (intent == null) {
                mutableNotice.value = VoiceControlNotice.CAPTURE_UNAVAILABLE
                return@ensure
            }
            awaitingCapture = true
            mutableCaptureRequest.value = intent
        }
    }

    /**
     * 消费主屏授权，取消、重复回调和模式变化均不得启动服务。
     * @param resultCode 系统授权结果码
     * @param data 一次性投屏令牌
     */
    fun onScreenCaptureResult(resultCode: Int, data: android.content.Intent?) {
        if (!awaitingCapture) return
        awaitingCapture = false
        if (resultCode != android.app.Activity.RESULT_OK || data == null) {
            sessionController.rejectStart(VoiceControlSessionError.CAPTURE_DENIED)
            return
        }
        if (preferences.value.pipEnabled || primaryAction.value != VoiceControlPrimaryAction.START) return
        startSessionService(data)
    }

    /** 页面消费屏幕采集授权 Intent 后清空。 */
    fun onCaptureRequestConsumed() {
        mutableCaptureRequest.value = null
    }

    /**
     * 前台服务启动前再次校验权限。
     * @param data 主屏采集授权，小窗模式为空
     */
    private fun startSessionService(data: android.content.Intent?) {
        if (sessionPhase.value != VoiceControlSessionPhase.IDLE) return
        if (!VoiceControlPermissions.ready(data == null) || !VoiceControlSessionService.start(context, resultData = data)) {
            sessionController.rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
        }
    }

    /** 停止当前语音会话。 */
    fun onStopSessionClick() {
        awaitingCapture = false
        mutableCaptureRequest.value = null
        sessionController.stop()
    }

    /** 清除会话错误提示。 */
    fun onSessionErrorDismiss() {
        sessionController.clearError()
    }

    /** 点击账号行：已登录打开账号操作菜单，未登录直接发起登录。 */
    fun onAccountClick() {
        if (mutableLoggingIn.value) return
        when (accountStatus.value) {
            VoiceControlAccountStatus.SIGNED_IN -> mutableAccountMenuVisible.value = true
            VoiceControlAccountStatus.UNAVAILABLE ->
                mutableNotice.value = VoiceControlNotice.ACCOUNT_UNAVAILABLE

            VoiceControlAccountStatus.NOT_LOGGED_IN,
            VoiceControlAccountStatus.EXPIRED,
            VoiceControlAccountStatus.INELIGIBLE,
            -> startLogin(switching = false)
        }
    }

    /** 关闭账号操作菜单。 */
    fun onAccountMenuDismiss() {
        mutableAccountMenuVisible.value = false
    }

    /** 在账号操作菜单中切换账号。 */
    fun onSwitchAccountClick() {
        mutableAccountMenuVisible.value = false
        startLogin(switching = true)
    }

    /** 在账号操作菜单中退出登录。 */
    fun onLogoutClick() {
        mutableAccountMenuVisible.value = false
        viewModelScope.launch {
            authRepository.logout()
            mutableNotice.value = null
        }
    }

    /** 关闭登录失败提示。 */
    fun onLoginErrorDismiss() {
        mutableLoginError.value = null
    }

    /**
     * 发起 ChatGPT 登录。
     *
     * @param switching 是否要求重新选择账号
     */
    private fun startLogin(switching: Boolean) {
        if (mutableLoggingIn.value) return
        mutableLoggingIn.value = true
        mutableLoginError.value = null
        viewModelScope.launch {
            val result = authRepository.login(switching)
            mutableLoggingIn.value = false
            when (result) {
                VoiceControlLoginResult.Success,
                VoiceControlLoginResult.Cancelled,
                -> Unit

                VoiceControlLoginResult.Timeout ->
                    mutableLoginError.value = VoiceControlLoginError.TIMEOUT

                VoiceControlLoginResult.BrowserUnavailable ->
                    mutableLoginError.value = VoiceControlLoginError.BROWSER_UNAVAILABLE

                VoiceControlLoginResult.PortUnavailable ->
                    mutableLoginError.value = VoiceControlLoginError.PORT_UNAVAILABLE

                VoiceControlLoginResult.NetworkError ->
                    mutableLoginError.value = VoiceControlLoginError.NETWORK

                is VoiceControlLoginResult.ExchangeFailed ->
                    mutableLoginError.value = VoiceControlLoginError.EXCHANGE_FAILED

                VoiceControlLoginResult.TokenInvalid ->
                    mutableLoginError.value = VoiceControlLoginError.TOKEN_INVALID
            }
        }
    }

    /**
     * 切换小窗打开开关。
     *
     * 开启前校验高级服务和悬浮窗，取消后保持关闭。
     *
     * @param enabled 目标开关状态
     */
    fun onPipEnabledChange(enabled: Boolean) {
        if (!enabled) {
            preferencesRepository.setPipEnabled(false)
            return
        }
        PermissionGate.ensure(PermissionMode.PIP) { granted ->
            if (granted) preferencesRepository.setPipEnabled(true)
        }
    }

    /** 点击目标应用行，打开应用选择器。 */
    fun onTargetAppRowClick() {
        mutableTargetSelectorVisible.value = true
    }

    /** 关闭目标应用选择器。 */
    fun onTargetSelectorDismiss() {
        mutableTargetSelectorVisible.value = false
    }

    /**
     * 确认选择目标应用。
     *
     * 仅接受当前可选列表中的应用，未安装或不可启动的应用保持原选择。
     *
     * @param packageName 选中的应用包名
     */
    fun onTargetAppSelected(packageName: String) {
        if (targetApps.value.none { app -> app.packageName == packageName }) return
        preferencesRepository.setTargetApp(packageName)
        mutableTargetSelectorVisible.value = false
    }

    /**
     * 切换允许在小窗内手动操作。
     *
     * @param enabled 是否允许手动操作
     */
    fun onManualOperateEnabledChange(enabled: Boolean) {
        preferencesRepository.setManualOperateEnabled(enabled)
    }

    /**
     * 切换操作反馈。
     *
     * @param enabled 是否启用操作反馈
     */
    fun onFeedbackEnabledChange(enabled: Boolean) {
        preferencesRepository.setFeedbackEnabled(enabled)
    }

    /** 关闭原因提示。 */
    fun onNoticeDismiss() {
        mutableNotice.value = null
    }
}
