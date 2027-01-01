package com.joker.defthand.feature.record.impl.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.service.window.WindowController
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.record.api.state.RecordMacroState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 录制悬浮窗服务控制器。
 *
 * 汇总录制服务开关、悬浮键总开关、宏列表与录制状态，按需启停管理窗口、宏按键与采集服务；
 * 前台服务在后台启动会被系统限制，失败时由 [com.joker.defthand.MainActivity] 回到前台后再次同步。
 *
 * @author Joker.X
 */
object RecordOverlayController {

    private var initialized = false

    /** 后台通知受限时，管理面板保留最近一次失败原因。 */
    private val windowFailure = MutableStateFlow<Int?>(null)

    /** 重新发起录制或关闭服务时清除窗口提示。 */
    internal val failureMessage = windowFailure.asStateFlow()

    /**
     * 在管理面板保留失败说明，不保存触摸数据或宏内容。
     * @param message 窗口失败说明资源
     */
    internal fun reportFailure(@androidx.annotation.StringRes message: Int) {
        windowFailure.value = message
    }

    /** 用户主动开始新的采集会话。 */
    internal fun startCapture() {
        windowFailure.value = null
        RecordMacroState.startRecording()
    }

    /**
     * 监听录制状态并同步各悬浮窗服务。
     *
     * @author Joker.X
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun initialize() {
        if (initialized) return
        initialized = true
        appScope.launch {
            combine(
                RecordMacroState.serviceEnabledFlow,
                RecordMacroState.keysVisibleFlow,
                combine(
                    RecordMacroState.macrosFlow,
                    RecordMacroState.panelExpandedFlow,
                ) { macros, panelExpanded -> macros to panelExpanded },
                RecordMacroState.recordingFlow,
                // 录制服务关闭期间停止轮询系统授权。
                RecordMacroState.serviceEnabledFlow.flatMapLatest { enabled ->
                    if (enabled) {
                        CapabilityState.observe(PermissionMode.RECORD.required)
                            .map { it.isReady(PermissionMode.RECORD.required) }
                    } else {
                        flowOf(false)
                    }
                },
            ) { requested, keysVisible, macroState, recording, granted ->
                val (macros, panelExpanded) = macroState
                recordOverlayFlags(requested, granted, keysVisible, macros.any { it.enabled }, panelExpanded, recording != null)
            }
                .distinctUntilChanged()
                .collect { flags -> apply(flags) }
        }
    }

    /**
     * 按当前状态立即同步一次，供应用回到前台后重新拉起被系统拦截的前台服务。
     *
     * @author Joker.X
     */
    fun syncNow() {
        val requested = RecordMacroState.serviceEnabledFlow.value
        apply(
            recordOverlayFlags(
                requested = requested,
                granted = requested && CapabilityState.isReady(PermissionMode.RECORD),
                keysVisible = RecordMacroState.keysVisibleFlow.value,
                hasEnabledMacro = RecordMacroState.hasEnabledMacro,
                panelExpanded = RecordMacroState.panelExpandedFlow.value,
                recording = RecordMacroState.recordingFlow.value != null,
            ),
        )
    }

    /**
     * 应用一组悬浮窗开关。
     *
     * @param flags 悬浮窗开关组合
     * @author Joker.X
     */
    private fun apply(flags: RecordOverlayFlags) {
        // 撤权时终止采集，避免服务恢复后继续记录未确认的触摸。
        if (flags.interrupted) RecordMacroState.interruptRecording()
        if (!flags.ball) {
            windowFailure.value = null
            RecordPlayer.cancel()
            RecordTrackOverlay.release()
        }
        val accepted = WindowController.sync(flags.ball, RecordOverlayWindowService::class.java)
        if (flags.ball && !accepted) handleRecordWindowFailure(RecordWindowFailure.CONTROL)
        // 控制窗口不可用时不允许继续采集或回放。
        val buttons = accepted && flags.buttons
        val capture = accepted && flags.capture && RecordMacroState.recordingFlow.value != null
        if (!WindowController.sync(buttons, RecordMacroButtonWindowService::class.java) && buttons) {
            handleRecordWindowFailure(RecordWindowFailure.BUTTONS)
        }
        if (!WindowController.sync(capture, RecordCaptureService::class.java) && capture) {
            handleRecordWindowFailure(RecordWindowFailure.CAPTURE)
        }
    }
}

/**
 * 录制悬浮窗开关组合。
 *
 * 合并为单一状态便于以 `distinctUntilChanged` 过滤重复变化。
 *
 * @param ball 是否展示悬浮球与面板
 * @param buttons 是否展示宏悬浮按键
 * @param interrupted 录制过程中失去运行条件
 * @param capture 是否运行录制采集服务
 * @author Joker.X
 */
internal data class RecordOverlayFlags(
    val ball: Boolean,
    val buttons: Boolean,
    val capture: Boolean,
    val interrupted: Boolean,
)

/**
 * 计算前台恢复与状态监听共用的窗口开关。
 *
 * @param requested 录制服务总开关
 * @param granted 当前运行条件是否满足
 * @param keysVisible 宏按键总开关
 * @param hasEnabledMacro 是否存在已启用的宏
 * @param panelExpanded 管理面板是否展开
 * @param recording 是否处于采集会话
 * @return 窗口与采集服务的目标状态
 */
internal fun recordOverlayFlags(
    requested: Boolean,
    granted: Boolean,
    keysVisible: Boolean,
    hasEnabledMacro: Boolean,
    panelExpanded: Boolean,
    recording: Boolean,
): RecordOverlayFlags {
    val enabled = requested && granted
    return RecordOverlayFlags(
        ball = enabled,
        buttons = enabled && keysVisible && hasEnabledMacro && !panelExpanded,
        capture = enabled && recording,
        interrupted = recording && !enabled,
    )
}
