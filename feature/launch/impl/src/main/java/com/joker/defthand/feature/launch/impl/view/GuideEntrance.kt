package com.joker.defthand.feature.launch.impl.view

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import com.joker.defthand.core.designsystem.theme.SpaceGuideGreeting
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 欢迎页标志、标题和说明共用的入场时间轴，进度仅在绘制与图层阶段读取。
 * @param entry 线性归一化时间
 */
internal class GuideEntrance(private val entry: Animatable<Float, *>) {
    /**
     * 计算指定时间段内的缓入缓出进度。
     * @param start 起始毫秒数
     * @param duration 持续毫秒数
     * @return 当前段的动画进度
     */
    private fun progress(start: Int, duration: Int): Float =
        FastOutSlowInEasing.transform(((entry.value * DURATION - start) / duration).coerceIn(0f, 1f))

    /**
     * 旋转柔边遮罩，沿标志上缘向右逐渐揭开完整图形。
     * @return 标志入场修饰符
     */
    fun logo(): Modifier = Modifier.graphicsLayer {
        compositingStrategy = if (progress(80, 1100) < 1f) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }.drawWithContent {
        val reveal = progress(80, 1100)
        if (reveal <= 0f) return@drawWithContent
        drawContent()
        if (reveal < 1f) {
            // 渐变方向随进度顺时针转动，图形自身始终保持正向。
            val angle = PI * (reveal - 0.75)
            val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat()) * size.minDimension
            // 柔边从外接圆外侧扫过中心，结束时完整覆盖透明标志的四角。
            val edge = center + axis * (0.72f - 1.72f * reveal)
            val mask = Brush.linearGradient(
                colors = listOf(Color.Transparent, Color.Black),
                start = edge,
                end = edge + axis * 0.28f,
            )
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

    /**
     * 标题先以主题色展开，再由原始文字颜色覆盖。
     * @param accent 标题初显颜色
     * @return 标题入场修饰符
     */
    fun title(accent: Color): Modifier = Modifier.graphicsLayer {
        translationX = SpaceGuideGreeting.toPx() * (1f - progress(80, 1100))
        compositingStrategy = if (entry.value < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        val reveal = progress(80, 1100)
        val settle = progress(380, 1100)
        if (reveal > 0f) {
            drawContent()
            // 仅对字形着色，避免叠放两份标题产生重复朗读。
            if (settle < 1f) {
                drawRect(sweep(settle, 0.5f, Color.Transparent, accent), blendMode = BlendMode.SrcAtop)
            }
            if (reveal < 1f) {
                drawRect(sweep(reveal, 0.5f, Color.Black, Color.Transparent), blendMode = BlendMode.DstIn)
            }
        }
    }

    /**
     * 说明文字在标题展开期间从下方淡入。
     * @return 说明入场修饰符
     */
    fun description(): Modifier = Modifier.graphicsLayer {
        alpha = progress(480, 700)
        translationY = SpaceVerticalLarge.toPx() * (1f - alpha)
    }

    /**
     * 沿内容对角线移动渐变边缘。
     * @param progress 扫过比例
     * @param edge 柔边相对宽度
     * @param before 已扫过区域颜色
     * @param after 待显现区域颜色
     * @return 两端延伸的渐变画刷
     */
    private fun DrawScope.sweep(
        progress: Float,
        edge: Float,
        before: Color,
        after: Color,
    ): Brush {
        val end = (1f + edge) * progress
        val diagonal = Offset(size.width, size.height)
        return Brush.linearGradient(listOf(before, after), diagonal * (end - edge), diagonal * end)
    }

    companion object {
        /** 标题显色结束时刻，单位为毫秒。 */
        const val DURATION = 1480
    }
}
