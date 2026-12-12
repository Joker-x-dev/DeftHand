package com.joker.defthand.feature.record.impl.service

import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.designsystem.util.screen.ScreenMetrics
import com.joker.defthand.feature.record.api.model.RecordStep
import com.joker.defthand.feature.record.api.model.RecordStepBounds
import com.joker.defthand.feature.record.api.model.RecordStepType

/**
 * 触摸手势处理。
 *
 * 把特权通道读到的手势按轨迹与时长还原为点击、长按或滑动步骤：
 * 滑动保留完整路径采样点，因此直线、弧线与圆圈都能原样记录；
 * 回放时由 [RecordPlayer] 按同一路径逐事件注入，保证落点与轨迹一致。
 *
 * @author Joker.X
 */
object RecordTouchRecorder {

    /** 长按判定阈值。 */
    private const val LONG_PRESS_THRESHOLD_MILLIS = 500L

    /** 触摸移动判定阈值（像素），用于区分点击与滑动。 */
    private const val MOVE_SLOP_PX = 24f

    /** 手势最短时长，避免下发 0 时长手势。 */
    private const val MIN_DURATION_MILLIS = 40L

    /** 滑动最短时长。 */
    private const val MIN_SWIPE_DURATION_MILLIS = 100L

    /** 单条滑动保留的最大路径点数，控制录制数据体积。 */
    private const val MAX_PATH_POINTS = 48

    /**
     * 把一次完整触摸手势还原为录制步骤。
     *
     * 滑动只保留起点与终点作为回放路径，完整采样点由轨迹层展示。
     *
     * @param points 屏幕坐标下的手势采样点，首个为按下位置
     * @param durationMillis 手势持续时长
     * @return 录制步骤，坐标无效时为 null
     * @author Joker.X
     */
    fun classify(points: List<Offset>, durationMillis: Long): RecordStep? {
        if (points.isEmpty()) return null
        val screenSize = ScreenMetrics.getScreenSize()
        if (screenSize.width <= 0 || screenSize.height <= 0) return null
        val start = points.first()
        val end = points.last()
        val moved = points.maxOf { (it - start).getDistance() }
        return when {
            moved >= MOVE_SLOP_PX -> RecordStep(
                type = RecordStepType.SWIPE,
                startX = (start.x / screenSize.width).coerceIn(0f, 1f),
                startY = (start.y / screenSize.height).coerceIn(0f, 1f),
                endX = (end.x / screenSize.width).coerceIn(0f, 1f),
                endY = (end.y / screenSize.height).coerceIn(0f, 1f),
                durationMs = RecordStepBounds.gestureDuration(
                    durationMillis,
                    MIN_SWIPE_DURATION_MILLIS,
                ),
                // 保留完整路径，弧线与圆圈回放时同样可以复现
                path = downsample(points, MAX_PATH_POINTS).flatMap {
                    listOf(
                        (it.x / screenSize.width).coerceIn(0f, 1f),
                        (it.y / screenSize.height).coerceIn(0f, 1f),
                    )
                },
            )

            durationMillis >= LONG_PRESS_THRESHOLD_MILLIS -> RecordStep(
                type = RecordStepType.LONG_PRESS,
                startX = (start.x / screenSize.width).coerceIn(0f, 1f),
                startY = (start.y / screenSize.height).coerceIn(0f, 1f),
                durationMs = RecordStepBounds.gestureDuration(
                    durationMillis,
                    LONG_PRESS_THRESHOLD_MILLIS,
                ),
            )

            else -> RecordStep(
                type = RecordStepType.CLICK,
                startX = (start.x / screenSize.width).coerceIn(0f, 1f),
                startY = (start.y / screenSize.height).coerceIn(0f, 1f),
                durationMs = durationMillis.coerceIn(
                    MIN_DURATION_MILLIS,
                    LONG_PRESS_THRESHOLD_MILLIS,
                ),
            )
        }
    }

    /**
     * 按最大点数对采样路径抽稀，保留首尾点。
     *
     * @param points 原始采样点
     * @param maxPoints 最大点数
     * @return 抽稀后的采样点
     * @author Joker.X
     */
    private fun downsample(points: List<Offset>, maxPoints: Int): List<Offset> {
        if (points.size <= maxPoints) return points
        val step = points.size.toFloat() / maxPoints
        val sampled = (0 until maxPoints).map { points[(it * step).toInt().coerceAtMost(points.lastIndex)] }
        return sampled + points.last()
    }
}
