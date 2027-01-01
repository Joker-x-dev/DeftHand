package com.joker.defthand.feature.voicecontrol.impl.runtime

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.view.KeyEvent
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayControls
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import com.joker.defthand.feature.ai.api.runtime.AutomationOwner
import com.joker.defthand.feature.ai.api.runtime.AutomationTargetGateway
import com.joker.defthand.feature.voicecontrol.api.repository.VoiceControlPreferencesRepository
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlAuthException
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlSessionError
import com.joker.defthand.feature.voicecontrol.impl.data.auth.VoiceControlAuthRepository
import com.joker.defthand.feature.voicecontrol.impl.runtime.transport.VoiceControlWebRtcPeer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 语音操控会话阶段。
 *
 * @author Joker.X
 */
internal enum class VoiceControlSessionPhase {

    /** 空闲。 */
    IDLE,

    /** 正在准备屏幕采集授权与媒体连接。 */
    PREPARING,

    /** 音频、视频与协议通道已就绪。 */
    READY,

    /** 已暂停或等待用户确认。 */
    PAUSED,

    /** 正在清理资源。 */
    STOPPING,
}

/**
 * 语音操控会话控制器。
 *
 * 管理单次语音会话的启动、屏幕授权结果、WebRTC 媒体连接、共享覆盖层状态与幂等清理；
 * 页面、服务与覆盖层只订阅状态流，不直接持有媒体或协议对象。
 *
 * @param context 应用上下文
 * @param authRepository 账号仓库
 * @param preferencesRepository 语音操控偏好仓库
 * @param targetGateway 自动化目标网关，小窗模式提供虚拟屏与目标应用
 * @author Joker.X
 */
@Singleton
internal class VoiceControlSessionController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val authRepository: VoiceControlAuthRepository,
    private val preferencesRepository: VoiceControlPreferencesRepository,
    private val targetGateway: AutomationTargetGateway,
) : AutoCloseable {

    private companion object {
        /** 日志标签。 */
        const val TAG = "VoiceControlSession"
    }

    /** 主线程处理器。 */
    private val main = Handler(Looper.getMainLooper())

    /** 会话级协程作用域。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 当前会话阶段。 */
    private val _phase = MutableStateFlow(VoiceControlSessionPhase.IDLE)

    /** 对外暴露的会话阶段。 */
    val phase: StateFlow<VoiceControlSessionPhase> = _phase.asStateFlow()

    /** 最近一次会话错误类型。 */
    private val _error = MutableStateFlow<VoiceControlSessionError?>(null)

    /** 对外暴露的最近一次错误类型。 */
    val error: StateFlow<VoiceControlSessionError?> = _error.asStateFlow()

    /** 当前媒体连接。 */
    private var peer: VoiceControlWebRtcPeer? = null

    /** 一次性屏幕采集授权结果，授权页返回时消费一次。 */
    private var pendingCaptureResult: Pair<Int, Intent?>? = null

    /** 一次性启动请求标识，授权结果只匹配最近一次请求。 */
    @Volatile
    private var startRequestId = 0L

    /** 仅由当前语音会话持有的虚拟屏需要在退出时释放。 */
    private var ownsWindow = false

    /** 串行化语音窗口申请和释放，旧会话的清理不得释放新的目标。 */
    private val windowMutex = Mutex()

    /** 当前启动流程的提供者，避免按钮重复触发。 */
    private var starting = false

    init {
        // 注册覆盖层控制回调，灵动岛与悬浮球操作路由到当前会话。
        AutomationOverlayGateway.registerControls(AutomationOwner.VOICE_CONTROL, object : AutomationOverlayControls {
            override fun requestStop() = stop("用户结束")
            override fun requestPause() = pause()
            override fun requestResume() = resume()
            override fun requestApproveConfirm() = Unit
            override fun requestRejectConfirm() = Unit
        })
    }

    /** 创建本次屏幕采集授权 Intent。 */
    fun createScreenCaptureIntent(): Intent? {
        val manager = context.getSystemService(MediaProjectionManager::class.java) ?: return null
        return manager.createScreenCaptureIntent()
    }

    /**
     * 接收屏幕采集授权结果。
     *
     * @param resultCode 授权结果码
     * @param data 授权数据
     */
    fun onScreenCaptureResult(resultCode: Int, data: Intent?) {
        pendingCaptureResult = resultCode to data
    }

    /**
     * 复核前台服务收到的通道与当前偏好，防止投屏结果跨模式使用。
     * @param pip 请求是否使用小窗
     * @return 通道匹配且所有必需权限可用时为真
     */
    fun canStart(pip: Boolean): Boolean =
        preferencesRepository.preferences.value.pipEnabled == pip && VoiceControlPermissions.ready(pip)

    /**
     * 记录尚未进入媒体连接阶段的启动失败。
     * @param error 页面可展示的失败原因
     */
    fun rejectStart(error: VoiceControlSessionError) {
        if (_phase.value == VoiceControlSessionPhase.IDLE) {
            pendingCaptureResult = null
            _error.value = error
        }
    }

    /** 启动语音会话，准备期间拒绝重复启动。 */
    fun begin() {
        if (starting || _phase.value != VoiceControlSessionPhase.IDLE) return
        // 普通 AI 任务正在执行时拒绝抢占设备输入，等待用户主动结束原任务。
        if (AutomationOverlayGateway.owner.value == AutomationOwner.AI &&
            AutomationOverlayGateway.state.value.running
        ) {
            _error.value = VoiceControlSessionError.OTHER_TASK_ACTIVE
            _phase.value = VoiceControlSessionPhase.IDLE
            return
        }
        starting = true
        _error.value = null
        _phase.value = VoiceControlSessionPhase.PREPARING
        publishOverlayStarting()
        val request = ++startRequestId
        val selected = preferencesRepository.preferences.value
        scope.launch(Dispatchers.Main.immediate) {
            // 校验账号令牌后再消费一次性授权结果。
            runCatching { authRepository.accessToken() }
                .onFailure { failure ->
                    if (request != startRequestId) return@onFailure
                    _error.value = when (failure) {
                        VoiceControlAuthException.NotLoggedIn -> VoiceControlSessionError.SIGN_IN_REQUIRED
                        else -> VoiceControlSessionError.SIGN_IN_EXPIRED
                    }
                    starting = false
                    pendingCaptureResult = null
                    _phase.value = VoiceControlSessionPhase.IDLE
                    clearOverlay()
                }
                .onSuccess {
                    if (request != startRequestId) return@onSuccess
                    if (selected != preferencesRepository.preferences.value) {
                        stop()
                        rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
                        return@onSuccess
                    }
                    consumeCaptureResult(request)
                }
        }
    }

    /** 消费授权结果并建立媒体连接。 */
    private suspend fun consumeCaptureResult(request: Long) {
        if (request != startRequestId) return
        starting = false
        val preferences = preferencesRepository.preferences.value
        // 小窗模式只上传虚拟屏与麦克风，不需要主屏投屏授权。
        val captureResult = pendingCaptureResult
        pendingCaptureResult = null
        if (!canStart(captureResult == null)) {
            stop()
            rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
            return
        }
        val targetPackage = if (preferences.pipEnabled) {
            val packageName = preferences.targetAppPackage
            if (packageName.isBlank()) {
                _error.value = VoiceControlSessionError.PIP_UNAVAILABLE
                _phase.value = VoiceControlSessionPhase.IDLE
                clearOverlay()
                return
            }
            val prepared = windowMutex.withLock {
                if (request != startRequestId) return
                val acquired = runCatching {
                    withContext(Dispatchers.Default) {
                        targetGateway.acquireForApp(packageName, preferences.manualOperateEnabled)
                    }
                }.getOrDefault(false)
                if (request != startRequestId) {
                    if (acquired) withContext(Dispatchers.Default) { targetGateway.release() }
                    return
                }
                ownsWindow = acquired
                acquired
            }
            if (!prepared) {
                _error.value = VoiceControlSessionError.PIP_UNAVAILABLE
                _phase.value = VoiceControlSessionPhase.IDLE
                clearOverlay()
                return
            }
            packageName
        } else {
            null
        }
        val resultData = if (preferences.pipEnabled) {
            null
        } else {
            val (resultCode, data) = captureResult ?: run {
                _error.value = VoiceControlSessionError.CAPTURE_DENIED
                _phase.value = VoiceControlSessionPhase.IDLE
                clearOverlay()
                return
            }
            if (resultCode != android.app.Activity.RESULT_OK || data == null) {
                _error.value = VoiceControlSessionError.CAPTURE_DENIED
                _phase.value = VoiceControlSessionPhase.IDLE
                clearOverlay()
                return
            }
            data
        }
        // 主屏模式先回到桌面，让远端看到真实的主屏界面，避免操作 DeftHand 自身界面；小窗模式禁止切主屏。
        if (!preferences.pipEnabled) {
            goHome()
            kotlinx.coroutines.delay(300L)
        }
        if (request != startRequestId) return
        if (!canStart(preferences.pipEnabled) ||
            (targetPackage != null && preferencesRepository.preferences.value.targetAppPackage != targetPackage)
        ) {
            stop()
            rejectStart(VoiceControlSessionError.PERMISSION_UNAVAILABLE)
            return
        }
        closePeer()
        val media = VoiceControlWebRtcPeer(
            context = context,
            voice = true,
            task = "",
            ink = true,
            permission = resultData,
            targetGateway = if (targetPackage != null) targetGateway else null,
            targetPackage = targetPackage,
            authRepository = authRepository,
            onConnected = { if (request == startRequestId) onConnected() },
            onEnd = { reason, denied -> finish(request, reason, denied) },
        )
        peer = media
        media.start()
    }
    /** 请求系统回到桌面；优先无障碍全局动作，无法执行时回退特权按键注入。 */
    private fun goHome() {
        runCatching {
            if (A11yRuntime.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) return
            if (CapabilityState.isGranted(Capability.PRIVILEGE)) {
                privilegeContextFlow.value?.keyevent(KeyEvent.KEYCODE_HOME)
            }
        }
    }

    /** 连接就绪后的状态与覆盖层更新。 */
    private fun onConnected() {
        _phase.value = VoiceControlSessionPhase.READY
        _error.value = null
        AutomationOverlayGateway.publish(
            AutomationOwner.VOICE_CONTROL,
            AiRunSnapshot(
                running = true,
                task = "语音操控",
                message = "正在聆听",
                currentTool = "voicecontrol_listen",
                currentToolRunning = false,
            ),
        )
        AutomationOverlayGateway.publishTaskActive(AutomationOwner.VOICE_CONTROL, true)
    }

    /** 准备阶段发布覆盖层快照。 */
    private fun publishOverlayStarting() {
        AutomationOverlayGateway.publish(
            AutomationOwner.VOICE_CONTROL,
            AiRunSnapshot(
                running = true,
                task = "语音操控",
                message = "正在连接",
                currentTool = "voicecontrol_connecting",
                currentToolRunning = true,
            ),
        )
        // 会话从准备开始即进入运行态，四边炫光与灵动岛“运行中”保持一致。
        AutomationOverlayGateway.publishTaskActive(AutomationOwner.VOICE_CONTROL, true)
    }

    /** 暂停会话并停止发送与执行。 */
    fun pause() {
        if (_phase.value != VoiceControlSessionPhase.READY) return
        _phase.value = VoiceControlSessionPhase.PAUSED
        AutomationOverlayGateway.publish(
            AutomationOwner.VOICE_CONTROL,
            AiRunSnapshot(
                running = true,
                paused = true,
                task = "语音操控",
                message = "已暂停",
                currentTool = "voicecontrol_listen",
                currentToolRunning = false,
            ),
        )
        // 暂停后停止执行光效，继续时再恢复。
        AutomationOverlayGateway.publishTaskActive(AutomationOwner.VOICE_CONTROL, false)
    }

    /** 继续已暂停的会话。 */
    fun resume() {
        if (_phase.value != VoiceControlSessionPhase.PAUSED) return
        _phase.value = VoiceControlSessionPhase.READY
        AutomationOverlayGateway.publish(
            AutomationOwner.VOICE_CONTROL,
            AiRunSnapshot(
                running = true,
                task = "语音操控",
                message = "正在聆听",
                currentTool = "voicecontrol_listen",
                currentToolRunning = false,
            ),
        )
        AutomationOverlayGateway.publishTaskActive(AutomationOwner.VOICE_CONTROL, true)
    }

    /**
     * 结束会话并幂等清理全部资源。
     *
     * @param reason 结束原因，正常结束为 null
     */
    fun stop(reason: String? = null) {
        startRequestId++
        if (_phase.value == VoiceControlSessionPhase.IDLE) {
            starting = false
            pendingCaptureResult = null
            return
        }
        starting = false
        pendingCaptureResult = null
        _phase.value = VoiceControlSessionPhase.STOPPING
        closePeer()
        if (ownsWindow) {
            ownsWindow = false
            scope.launch(Dispatchers.Main.immediate) {
                windowMutex.withLock {
                    withContext(Dispatchers.Default) { targetGateway.release() }
                }
            }
        }
        clearOverlay()
        _phase.value = VoiceControlSessionPhase.IDLE
    }

    /**
     * 远端或媒体异常结束时仅清理原请求。
     * @param request 启动请求标识
     * @param reason 结束原因
     * @param accessDenied 远端是否拒绝访问
     */
    private fun finish(request: Long, reason: String?, accessDenied: Boolean = false) {
        main.post {
            if (request != startRequestId) return@post
            stop(reason)
            if (reason != null) {
                _error.value = when {
                    accessDenied -> VoiceControlSessionError.SIGN_IN_EXPIRED
                    reason.contains("capture", ignoreCase = true) ||
                        reason.contains("Video", ignoreCase = true) ->
                        VoiceControlSessionError.SCREEN_CAPTURE_FAILED
                    else -> VoiceControlSessionError.CONNECTION_FAILED
                }
                Log.w(TAG, "Session ended: $reason")
            }
        }
    }

    /** 关闭媒体连接并释放资源。 */
    private fun closePeer() {
        peer?.close()
        peer = null
    }

    /** 清除最近一次会话错误。 */
    fun clearError() {
        _error.value = null
    }

    /** 清理共享覆盖层中当前语音会话的数据。 */
    private fun clearOverlay() {
        AutomationOverlayGateway.clear(AutomationOwner.VOICE_CONTROL)
    }

    /** 释放控制器及全部资源。 */
    override fun close() {
        stop("Session released")
        AutomationOverlayGateway.unregisterControls(AutomationOwner.VOICE_CONTROL)
        scope.cancel()
    }
}
