package com.joker.defthand.feature.record.impl.service

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.base.RuleToast

/** 录制窗口的故障范围。 */
internal enum class RecordWindowFailure {
    /** 管理球、面板和录制条共用的控制窗口。 */
    CONTROL,
    /** 全部宏按键的宿主。 */
    BUTTONS,
    /** 单个宏的按键。 */
    KEY,
    /** 触摸采集服务。 */
    CAPTURE,
    /** 仅提供视觉反馈的轨迹层。 */
    TRACK,
}

/**
 * 计算需要回退的用户开关，后台启动受限或运行权限被撤销时保留偏好。
 * @param ready 当前仍具备录制权限
 * @param foreground 应用是否在前台
 * @param attachedAttempt 服务是否已进入创建或挂载阶段
 * @return 仅管理窗口和单个按键拥有可由用户重新打开的对应开关
 */
internal fun RecordWindowFailure.shouldRollback(
    ready: Boolean,
    foreground: Boolean,
    attachedAttempt: Boolean,
): Boolean = ready && (foreground || attachedAttempt) &&
    (this == RecordWindowFailure.CONTROL || this == RecordWindowFailure.KEY)

/**
 * 处理窗口启动失败，撤权和系统后台启动限制保留用户偏好。
 *
 * @param failure 失败的窗口或服务
 * @param error 服务创建或窗口挂载异常
 * @param macroId 单个按键对应的宏标识
 * @return 是否已处理失败
 */
internal fun handleRecordWindowFailure(
    failure: RecordWindowFailure,
    error: RuntimeException? = null,
    macroId: String? = null,
): Boolean {
    if (error != null) AppLogger.d("录制窗口启动失败：$failure", error)
    val foreground = WindowRuntime.appForegroundFlow.value
    val ready = CapabilityState.isReady(PermissionMode.RECORD)
    // 未提交成功的后台请求由前台恢复逻辑重试。
    val rollback = failure.shouldRollback(ready, foreground, error != null)
    val message = when (failure) {
        RecordWindowFailure.CONTROL -> {
            RecordMacroState.interruptRecording()
            RecordMacroState.setPanelExpanded(false)
            RecordPlayer.cancel()
            RecordTrackOverlay.release()
            if (rollback) RecordMacroState.setServiceEnabled(false)
            R.string.record_control_failed
        }
        // 按键宿主失败不覆盖各宏偏好，回到前台时重试。
        RecordWindowFailure.BUTTONS -> R.string.record_buttons_failed
        RecordWindowFailure.KEY -> {
            if (rollback && macroId != null) RecordMacroState.setMacroEnabled(macroId, false)
            R.string.record_key_failed
        }
        RecordWindowFailure.CAPTURE -> {
            RecordMacroState.interruptRecording()
            R.string.record_capture_unavailable
        }
        RecordWindowFailure.TRACK -> {
            RecordTrackOverlay.release()
            R.string.record_track_failed
        }
    }
    // 控制窗口失败时没有可承载说明的面板，其他窗口的失败不影响面板使用。
    if (failure != RecordWindowFailure.CONTROL) RecordOverlayController.reportFailure(message)
    if (foreground) AppSnackbar.show(message)
    else RuleToast.show(AppRuntimeContext.application.getString(message))
    return true
}
