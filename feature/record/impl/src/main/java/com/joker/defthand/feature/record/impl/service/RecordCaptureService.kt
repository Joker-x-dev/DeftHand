package com.joker.defthand.feature.record.impl.service

import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.permission.CapabilityState
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.automation.input.PrivilegedTouchSource
import com.joker.defthand.core.automation.privilege.privilegeContextFlow
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.service.BaseService
import com.joker.defthand.core.service.startForegroundServiceNotification
import com.joker.defthand.core.service.usePresence
import com.joker.defthand.core.service.window.WindowBoundsRegistry
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.rule.api.base.RuleToast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * 录制采集服务。
 *
 * 录制不再铺全屏采集层：通过特权通道旁路读取内核触摸设备获得真实触摸采样，
 * 目标应用直接收到原生触摸，因此操作零延迟、天然穿透，也不会出现覆盖层带来的坐标偏移。
 *
 * 管理触摸采集与轨迹生命周期，交互界面由录制管理窗口持续承载。
 *
 * @author Joker.X
 */
class RecordCaptureService : BaseService() {
    /**
     * 回收启动失败的服务并同步对应录制状态。
     * @param error 前台启动或挂载异常
     * @return 是否已处理异常
     */
    override fun onStartupFailure(error: RuntimeException): Boolean =
        handleRecordWindowFailure(RecordWindowFailure.CAPTURE, error)


    private val mainHandler = Handler(Looper.getMainLooper())

    private val touchSource = PrivilegedTouchSource()

    /** 触摸采集是否已启动，避免重复订阅内核设备。 */
    private var capturing = false

    private val gestureRecorder = RecordGestureRecorder(
        isIgnoredStart = { x, y -> WindowBoundsRegistry.contains(x, y) },
        onLivePath = { points -> mainHandler.post { RecordTrackOverlay.showLivePath(points, nextStepIndex()) } },
        onGesture = { points, startMillis, endMillis ->
            mainHandler.post { finishGesture(points, startMillis, endMillis) }
        },
    )

    /**
     * 取当前录制即将记录的操作序号。
     *
     * @return 已记录操作数加一
     * @author Joker.X
     */
    private fun nextStepIndex(): Int = (RecordMacroState.recordingFlow.value?.steps?.size ?: 0) + 1

    /**
     * 完成一次手势：识别类型并写入录制，同时提交轨迹标记。
     *
     * @param points 屏幕坐标下的完整路径点
     * @param startMillis 手势开始时间
     * @param endMillis 手势结束时间
     * @author Joker.X
     */
    private fun finishGesture(points: List<Offset>, startMillis: Long, endMillis: Long) {
        val duration = (endMillis - startMillis).coerceAtLeast(1L)
        val step = RecordTouchRecorder.classify(points, duration) ?: return
        AppLogger.d(
            "录制手势 type=${step.type} points=${points.size} duration=$duration",
            "起点=(${points.first().x.toInt()},${points.first().y.toInt()})",
            "终点=(${points.last().x.toInt()},${points.last().y.toInt()})",
        )
        RecordMacroState.addStep(step, startMillis, endMillis)
        RecordTrackOverlay.commitPath(points, RecordMacroState.recordingFlow.value?.steps?.size ?: 1)
    }

    /**
     * 启动触摸采集。
     *
     * 录制依赖特权服务旁路读取内核触摸设备，未连接时提示用户先连接 Root 或 Shizuku，
     * 并立即结束本次录制，避免出现「看似在录、实际什么都没记」的假象。
     *
     * @author Joker.X
     */
    private fun startTouchCapture() {
        if (capturing) return
        capturing = true
        serviceScope.launch {
            if (!CapabilityState.isReady(PermissionMode.RECORD) || privilegeContextFlow.value == null) {
                capturing = false
                RuleToast.show(getString(RecordRes.string.record_need_privilege))
                RecordMacroState.interruptRecording()
                stopSelf()
                return@launch
            }
            touchSource.start(serviceScope, onFailure = {
                if (capturing && RecordMacroState.recordingFlow.value != null) {
                    capturing = false
                    handleRecordWindowFailure(RecordWindowFailure.CAPTURE)
                    stopSelf()
                }
            }) { samples -> gestureRecorder.feed(samples) }
        }
    }

    /**
     * 停止触摸采集。
     *
     * 进入命名阶段后不再采集，保存面板上的点击因此不会写入录制内容。
     *
     * @author Joker.X
     */
    private fun stopTouchCapture() {
        if (!capturing) return
        capturing = false
        touchSource.stop()
        gestureRecorder.reset()
    }

    /**
     * 按命名状态启停采集。
     *
     * 保存面板弹出期间停止采集并清空轨迹绘制，仅在录制仍有效时恢复采集。
     *
     * @author Joker.X
     */
    private fun observeNaming() {
        serviceScope.launch {
            RecordMacroState.namingFlow.collect { naming ->
                if (naming != null) {
                    stopTouchCapture()
                    RecordTrackOverlay.clear()
                } else if (RecordMacroState.recordingFlow.value != null) {
                    startTouchCapture()
                }
            }
        }
    }

    init {
        usePresence(isRunning)
        onCreated {
            // 录制期间显示操作轨迹
            RecordTrackOverlay.ensure()
            startForegroundServiceNotification(
                channelId = CHANNEL_ID,
                title = getString(RecordRes.string.record_recording_channel),
                text = getString(RecordRes.string.record_recording_channel_desc),
                notificationId = NOTIFICATION_ID,
            )
            startTouchCapture()
            observeNaming()
        }
        onDestroyed {
            touchSource.stop()
            capturing = false
            gestureRecorder.reset()
            RecordTrackOverlay.release()
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    companion object {
        private const val CHANNEL_ID = "record_recording_bar"
        private const val NOTIFICATION_ID = 1022

        private val runningFlow = MutableStateFlow(false)

        /** 录制采集服务是否正在运行。 */
        val isRunning: MutableStateFlow<Boolean>
            get() = runningFlow
    }
}
