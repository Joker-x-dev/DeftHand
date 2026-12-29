package com.joker.defthand.core.ui.component.floating

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium

/** 悬浮窗可见内容到屏幕边缘的统一间距（dp）。 */
val FLOATING_EDGE_MARGIN_DP = SpacePaddingMedium.value

/** 悬浮窗可见内容到屏幕边缘的统一间距。 */
val FloatingEdgeMargin = SpacePaddingMedium

/**
 * 悬浮窗松手策略。坐标以可移动区域左上角为原点，速度单位为像素每秒。
 */
enum class FloatingDock {
    /** 停留在松手处。 */
    Free,

    /** 靠近最近的水平边缘。 */
    Nearest,

    /** 根据松手方向和速度选择边缘。 */
    Inertia,
}

/**
 * 计算窗口左上角的落点，纵向惯性最多移动可用高度的四分之一。
 * @param position 松手位置
 * @param velocity 松手速度
 * @param limit 扣除窗口尺寸和安全间距后的最大位移
 * @return 安全区域内的目标位置
 */
fun FloatingDock.destination(position: Offset, velocity: Offset, limit: Offset): Offset {
    val origin = position.boundedBy(limit)
    if (this == FloatingDock.Free) return origin
    val drift = if (this == FloatingDock.Inertia) velocity * 0.12f else Offset.Zero
    val verticalLimit = limit.y / 4
    return Offset(
        x = if (origin.x + drift.x < limit.x / 2) 0f else limit.x,
        y = (origin.y + drift.y.coerceIn(-verticalLimit, verticalLimit)).coerceIn(0f, limit.y),
    )
}

/**
 * 限制窗口在可移动范围内。
 * @param limit 各轴最大位移
 * @return 限制后的坐标
 */
internal fun Offset.boundedBy(limit: Offset): Offset =
    Offset(x.coerceIn(0f, limit.x), y.coerceIn(0f, limit.y))

/** 独立系统窗口承接停靠策略与半隐藏进度，页面舞台直接在布局内定位。 */
val LocalFloatingWindowMotion = staticCompositionLocalOf<((FloatingDock, Float) -> Unit)?> { null }

/**
 * 贴边后沿水平方向收起半个窗口，未贴边的窗口保持原位。
 * @param origin 完全可见时的窗口横坐标
 * @param width 包含左右对称阴影留白的窗口宽度
 * @param screenWidth 屏幕宽度
 * @param margin 窗口安全边距
 * @param progress 半隐藏进度
 * @return 系统窗口绘制横坐标，不参与位置持久化
 */
fun tuckedWindowX(origin: Int, width: Int, screenWidth: Int, margin: Int, progress: Float): Int {
    val right = screenWidth - width - margin
    if (width <= 0 || right <= margin) return origin
    val target = when (origin) {
        margin -> -width / 2
        right -> screenWidth - width / 2
        else -> return origin
    }
    return origin + ((target - origin) * progress.coerceIn(0f, 1f)).toInt()
}
