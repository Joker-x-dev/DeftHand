package com.joker.defthand.feature.record.impl.service

import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.automation.input.TouchPhase
import com.joker.defthand.core.automation.input.TouchPoint

/**
 * 录制手势装配器。
 *
 * 把特权通道读取到的触摸采样按触点装配成一次完整手势：以第一个落点为主触点，
 * 记录它的移动路径直到抬起，期间实时推送路径用于跟手轨迹；多指与落在自家悬浮窗上的操作不记录。
 *
 * 实时路径不做节流：每个采样点立即推送，重绘由 Compose 按帧合并，保证轨迹跟手不延迟。
 *
 * @param isIgnoredStart 判断落点是否属于不应记录的区域（如自家悬浮窗）
 * @param onLivePath 手势进行中的实时路径回调
 * @param onGesture 手势完成回调，给出完整路径与起止时间
 * @author Joker.X
 */
class RecordGestureRecorder(
    private val isIgnoredStart: (Float, Float) -> Boolean,
    private val onLivePath: (List<Offset>) -> Unit,
    private val onGesture: (points: List<Offset>, startMillis: Long, endMillis: Long) -> Unit,
) {

    private var primaryId: Int? = null

    private var ignoredId: Int? = null

    private var startMillis = 0L

    private var endMillis = 0L

    private val points = mutableListOf<Offset>()

    /**
     * 消费一批触摸采样。
     *
     * @param samples 同一同步点输出的触摸采样
     * @author Joker.X
     */
    fun feed(samples: List<TouchPoint>) {
        samples.forEach { sample ->
            when (sample.phase) {
                TouchPhase.DOWN -> onDown(sample)
                TouchPhase.MOVE -> onMove(sample)
                TouchPhase.UP -> onUp(sample)
            }
        }
    }

    /** 丢弃当前未完成的手势。 */
    fun reset() {
        primaryId = null
        ignoredId = null
        points.clear()
    }

    /** 处理按下。 */
    private fun onDown(sample: TouchPoint) {
        if (primaryId != null || ignoredId != null) return
        if (isIgnoredStart(sample.x, sample.y)) {
            ignoredId = sample.pointerId
            return
        }
        primaryId = sample.pointerId
        startMillis = sample.timeMillis
        endMillis = sample.timeMillis
        points.clear()
        points += Offset(sample.x, sample.y)
        onLivePath(points.toList())
    }

    /** 处理移动。 */
    private fun onMove(sample: TouchPoint) {
        if (sample.pointerId != primaryId) return
        endMillis = sample.timeMillis
        points += Offset(sample.x, sample.y)
        onLivePath(points.toList())
    }

    /** 处理抬起。 */
    private fun onUp(sample: TouchPoint) {
        if (sample.pointerId == ignoredId) {
            ignoredId = null
            return
        }
        if (sample.pointerId != primaryId) return
        endMillis = sample.timeMillis
        points += Offset(sample.x, sample.y)
        val snapshot = points.toList()
        primaryId = null
        points.clear()
        if (snapshot.isNotEmpty()) onGesture(snapshot, startMillis, endMillis)
    }
}

