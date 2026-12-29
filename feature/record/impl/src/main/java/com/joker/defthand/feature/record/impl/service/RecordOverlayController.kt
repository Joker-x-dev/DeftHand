package com.joker.defthand.feature.record.impl.service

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

    /**
     * 监听录制状态并同步各悬浮窗服务。
     *
     * @author Joker.X
     */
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
            ) { enabled, keysVisible, macroState, recording ->
                val (macros, panelExpanded) = macroState
                RecordOverlayFlags(
                    ball = enabled,
                    // 悬浮键总开关只影响宏按键显隐，不改动悬浮球与各宏的启用状态；
                    // 面板展开时宏按键停用，避免按键窗口压在面板之上
                    buttons = enabled && keysVisible && macros.any { it.enabled } && !panelExpanded,
                    capture = recording != null,
                )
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
        apply(
            RecordOverlayFlags(
                ball = RecordMacroState.serviceEnabledFlow.value,
                buttons = RecordMacroState.serviceEnabledFlow.value &&
                    RecordMacroState.keysVisibleFlow.value &&
                    RecordMacroState.hasEnabledMacro &&
                    !RecordMacroState.panelExpandedFlow.value,
                capture = RecordMacroState.recordingFlow.value != null,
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
        WindowController.sync(flags.ball, RecordOverlayWindowService::class.java)
        WindowController.sync(flags.buttons, RecordMacroButtonWindowService::class.java)
        WindowController.sync(flags.capture, RecordCaptureService::class.java)
    }
}

/**
 * 录制悬浮窗开关组合。
 *
 * 合并为单一状态便于以 `distinctUntilChanged` 过滤重复变化。
 *
 * @param ball 是否展示悬浮球与面板
 * @param buttons 是否展示宏悬浮按键
 * @param capture 是否运行录制采集服务
 * @author Joker.X
 */
private data class RecordOverlayFlags(
    val ball: Boolean,
    val buttons: Boolean,
    val capture: Boolean,
)
