package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import com.joker.defthand.feature.ai.api.model.AiFloatingBallSide
import com.joker.defthand.core.ui.component.floating.FloatingEdgeMargin
import kotlin.math.roundToInt

/**
 * 悬浮球在屏幕上的像素矩形。
 *
 * @param left 左边缘像素
 * @param top 上边缘像素
 * @param size 球的宽高像素（正方形）
 * @author Joker.X
 */
internal data class AiFloatingBallBounds(
    val left: Int,
    val top: Int,
    val size: Int,
) {
    /** 右边缘像素。 */
    val right: Int get() = left + size

    /** 下边缘像素。 */
    val bottom: Int get() = top + size

    /** 水平中心像素。 */
    val centerX: Float get() = left + size / 2f

    /** 竖直中心像素。 */
    val centerY: Float get() = top + size / 2f
}

/**
 * 悬浮球停靠布局计算。
 *
 * 纯几何计算，不依赖 Android 视图与屏幕状态，便于单元测试覆盖边缘吸附与旋转还原。
 *
 * @author Joker.X
 */
internal object AiFloatingBallLayout {

    /** 左右边距（dp），与悬浮窗统一边缘间距一致。 */
    val HORIZONTAL_MARGIN_DP = FloatingEdgeMargin.value

    /** 顶部安全边距（dp），避开状态栏与挖孔区域。 */
    const val TOP_MARGIN_DP = 48f

    /** 底部安全边距（dp），避开导航栏与手势区。 */
    const val BOTTOM_MARGIN_DP = 72f

    /**
     * 按停靠位置计算球的屏幕矩形。
     *
     * @param position 停靠位置
     * @param screenWidthPx 屏幕宽度（像素）
     * @param screenHeightPx 屏幕高度（像素）
     * @param sizePx 球的边长（像素）
     * @param density 屏幕密度
     * @param topInsetPx 顶部系统栏安全区高度（像素）
     * @param bottomInsetPx 底部系统栏安全区高度（像素）
     * @return 球的屏幕矩形
     */
    fun bounds(
        position: AiFloatingBallPosition,
        screenWidthPx: Int,
        screenHeightPx: Int,
        sizePx: Int,
        density: Float,
        topInsetPx: Int = 0,
        bottomInsetPx: Int = 0,
    ): AiFloatingBallBounds {
        val horizontal = (HORIZONTAL_MARGIN_DP * density).roundToInt()
        val minTop = minTop(screenHeightPx, sizePx, density, topInsetPx)
        val maxTop = maxTop(screenHeightPx, sizePx, density, minTop, bottomInsetPx)
        val available = (maxTop - minTop).coerceAtLeast(0)
        val top = (minTop + available * position.verticalFraction.coerceIn(0f, 1f)).roundToInt()
        val maxLeft = (screenWidthPx - sizePx - horizontal).coerceAtLeast(horizontal)
        val left = when (position.side) {
            AiFloatingBallSide.LEFT -> horizontal.coerceAtMost(maxLeft)
            AiFloatingBallSide.RIGHT -> maxLeft
        }
        return AiFloatingBallBounds(
            left = left.coerceIn(0, (screenWidthPx - sizePx).coerceAtLeast(0)),
            top = top.coerceIn(minTop, maxTop),
            size = sizePx,
        )
    }

    /**
     * 由球的屏幕矩形反算停靠位置。
     *
     * @param bounds 球的屏幕矩形
     * @param screenWidthPx 屏幕宽度（像素）
     * @param screenHeightPx 屏幕高度（像素）
     * @param sizePx 球的边长（像素）
     * @param density 屏幕密度
     * @param topInsetPx 顶部系统栏安全区高度（像素）
     * @param bottomInsetPx 底部系统栏安全区高度（像素）
     * @return 归一化后的停靠位置
     */
    fun position(
        bounds: AiFloatingBallBounds,
        screenWidthPx: Int,
        screenHeightPx: Int,
        sizePx: Int,
        density: Float,
        topInsetPx: Int = 0,
        bottomInsetPx: Int = 0,
    ): AiFloatingBallPosition {
        val side = if (bounds.centerX < screenWidthPx / 2f) AiFloatingBallSide.LEFT else AiFloatingBallSide.RIGHT
        val minTop = minTop(screenHeightPx, sizePx, density, topInsetPx)
        val maxTop = maxTop(screenHeightPx, sizePx, density, minTop, bottomInsetPx)
        val available = maxTop - minTop
        val fraction = if (available > 0) {
            ((bounds.top - minTop).toFloat() / available).coerceIn(0f, 1f)
        } else {
            AiFloatingBallPosition.DEFAULT_VERTICAL_FRACTION
        }
        return AiFloatingBallPosition(side = side, verticalFraction = fraction).normalized()
    }

    /**
     * 约束拖拽中的球位置。
     *
     * 水平方向限制在屏幕内，竖直方向保留顶部与底部安全边距，避免球被拖出可操作区域。
     *
     * @param left 期望左边缘（像素）
     * @param top 期望上边缘（像素）
     * @param screenWidthPx 屏幕宽度（像素）
     * @param screenHeightPx 屏幕高度（像素）
     * @param sizePx 球的边长（像素）
     * @param density 屏幕密度
     * @param topInsetPx 顶部系统栏安全区高度（像素）
     * @param bottomInsetPx 底部系统栏安全区高度（像素）
     * @return 约束后的左右像素坐标
     */
    fun clamp(
        left: Int,
        top: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        sizePx: Int,
        density: Float,
        topInsetPx: Int = 0,
        bottomInsetPx: Int = 0,
    ): Pair<Int, Int> {
        val horizontal = (HORIZONTAL_MARGIN_DP * density).roundToInt()
        val minTop = minTop(screenHeightPx, sizePx, density, topInsetPx)
        val maxTop = maxTop(screenHeightPx, sizePx, density, minTop, bottomInsetPx)
        val maxLeft = (screenWidthPx - sizePx - horizontal).coerceAtLeast(horizontal)
        return left.coerceIn(horizontal, maxLeft) to top.coerceIn(minTop, maxTop)
    }

    /** 最小可放置上边缘：优先取顶部安全边距，屏幕过矮时退化为 0。 */
    private fun minTop(screenHeightPx: Int, sizePx: Int, density: Float, topInsetPx: Int): Int {
        val safe = maxOf((TOP_MARGIN_DP * density).roundToInt(), topInsetPx)
        val maxAvailable = (screenHeightPx - sizePx).coerceAtLeast(0)
        return safe.coerceAtMost(maxAvailable)
    }

    /** 最大可放置上边缘：底部保留安全边距，屏幕过矮时不小于最小上边缘。 */
    private fun maxTop(screenHeightPx: Int, sizePx: Int, density: Float, minTop: Int, bottomInsetPx: Int): Int {
        val bottomSafe = maxOf((BOTTOM_MARGIN_DP * density).roundToInt(), bottomInsetPx)
        return (screenHeightPx - sizePx - bottomSafe).coerceAtLeast(minTop)
    }
}
