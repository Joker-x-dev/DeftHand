package com.joker.defthand.feature.record.impl.service

import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.PermissionMode
import com.joker.defthand.core.service.window.WindowController
import com.joker.defthand.feature.record.api.model.RecordStep

/**
 * 操作轨迹入口。
 *
 * 录制与回放时按需拉起轨迹层，标记只在手指松开后短暂停留，不长期占用屏幕；
 * 轨迹层若已在运行则沿用，仅由本模块拉起时才在本模块结束时关闭。
 *
 * @author Joker.X
 */
object RecordTrackOverlay {

    private var startedByRecord = false

    /**
     * 确保轨迹层已运行。
     *
     * @author Joker.X
     */
    fun ensure() {
        if (RecordTrackOverlayService.isRunning.value) return
        if (!RecordMacroState.serviceEnabledFlow.value || !CapabilityState.isReady(PermissionMode.RECORD)) return
        startedByRecord = WindowController.sync(true, RecordTrackOverlayService::class.java)
        if (!startedByRecord) handleRecordWindowFailure(RecordWindowFailure.TRACK)
    }

    /**
     * 释放本模块拉起的轨迹层。
     *
     * @author Joker.X
     */
    fun release() {
        if (!startedByRecord) return
        startedByRecord = false
        runCatching { WindowController.sync(false, RecordTrackOverlayService::class.java) }
    }

    /**
     * 展示一个操作轨迹（回放时按起终点还原）。
     *
     * @param step 操作步骤
     * @param index 操作序号
     * @author Joker.X
     */
    fun show(step: RecordStep, index: Int) {
        RecordTrackOverlayService.show(step, index)
    }

    /**
     * 按真实采样路径展示一个操作轨迹。
     *
     * @param points 屏幕坐标下的完整路径点
     * @param index 操作序号
     * @author Joker.X
     */
    fun showPath(points: List<androidx.compose.ui.geometry.Offset>, index: Int) {
        RecordTrackOverlayService.showPath(points, index)
    }

    /**
     * 更新进行中手势的实时路径，实现跟手轨迹。
     *
     * @param points 屏幕坐标下的实时路径点
     * @param index 操作序号
     * @author Joker.X
     */
    fun showLivePath(points: List<androidx.compose.ui.geometry.Offset>, index: Int) {
        RecordTrackOverlayService.showLivePath(points, index)
    }

    /**
     * 结束实时路径并转为短暂残留的标记。
     *
     * @param points 屏幕坐标下的完整路径点
     * @param index 操作序号
     * @author Joker.X
     */
    fun commitPath(points: List<androidx.compose.ui.geometry.Offset>, index: Int) {
        RecordTrackOverlayService.commitLivePath(points, index)
    }

    /**
     * 清空全部轨迹标记与进行中的实时路径。
     *
     * @author Joker.X
     */
    fun clear() {
        RecordTrackOverlayService.clear()
    }
}
