package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent

/** 状态配色渐变的时长：成功后转绿、失败后转红。 */
private const val GLOW_COLOR_MS = 600

/** 炫光描边的色标下标。 */
private val GLOW_STOP_INDEX = listOf(0, 1, 2, 3)

/**
 * 炫光层次。
 *
 * 由外向内宽度递减、亮度递增：最外层最宽最淡负责向内洇开的柔光，
 * 最内层最窄最亮负责贴住屏幕边缘的亮线。inset 取层宽一半，使每层外沿贴住屏幕边缘。
 */
private val GLOW_LAYERS = listOf(
    GlowLayer(widthDp = 18f, alpha = 0.10f),
    GlowLayer(widthDp = 14f, alpha = 0.14f),
    GlowLayer(widthDp = 10f, alpha = 0.20f),
    GlowLayer(widthDp = 6f, alpha = 0.38f),
    GlowLayer(widthDp = 2.5f, alpha = 0.95f),
)

/**
 * 单层炫光。
 *
 * @param widthDp 描边宽度，同时决定该层光晕向内扩散的深度
 * @param alpha 该层透明度
 * @author Joker.X
 */
private data class GlowLayer(val widthDp: Float, val alpha: Float)

/**
 * 在闭环色带上按位置取色。
 *
 * 首尾自动衔接，因此可把色标位置整体偏移来实现「颜色沿圈流动」，
 * 且始终只需少量色标，避免逐帧重建长色标数组。
 *
 * @param colors 闭环上的基准色
 * @param position 位置，超出 0..1 自动回绕
 * @return 采样得到的颜色
 * @author Joker.X
 */
private fun sampleGlowLoop(colors: List<Color>, position: Float): Color {
    val count = colors.size
    val scaled = ((position % 1f) + 1f) % 1f * count
    val index = scaled.toInt() % count
    return lerp(colors[index], colors[(index + 1) % count], scaled - scaled.toInt())
}

/**
 * 炫光状态。
 *
 * @author Joker.X
 */
enum class AiGlowState {
    /** 正常执行：原来的彩色炫光。 */
    NORMAL,

    /** 任务成功：渐变到绿色。 */
    SUCCESS,

    /** 任务失败：渐变到红色。 */
    FAILURE,
}

/**
 * AI 屏幕四周炫光。
 *
 * 屏幕四条边绘制渐变描边，提示当前屏幕正由 AI 操作；只绘制、不接收触摸。
 * 出现时淡入并轻微向外展开；任务结束时整圈颜色平滑渐变到绿/红。
 *
 * @param state 炫光状态（正常 / 成功 / 失败）
 * @author Joker.X
 */
@Composable
fun AiEdgeGlow(
    state: AiGlowState = AiGlowState.NORMAL,
    cornerRadius: Dp = 28.dp,
    layerScale: Float = 1f,
) {
    val accent = windowAccent()
    // 出现动画：淡入并轻微向外展开。
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) }
    // 基准色：正常为三色闭环，成功转绿、失败转红。状态过渡仍走颜色动画，保持不变。
    val baseColors = when (state) {
        AiGlowState.NORMAL -> listOf(accent, WindowPalette.glowViolet, WindowPalette.glowPink)
        AiGlowState.SUCCESS -> listOf(AppColors.success, AppColors.success, AppColors.success)
        AiGlowState.FAILURE -> listOf(WindowPalette.danger, WindowPalette.danger, WindowPalette.danger)
    }
    val animated0 by animateColorAsState(baseColors[0], tween(GLOW_COLOR_MS), label = "glow_c0")
    val animated1 by animateColorAsState(baseColors[1], tween(GLOW_COLOR_MS), label = "glow_c1")
    val animated2 by animateColorAsState(baseColors[2], tween(GLOW_COLOR_MS), label = "glow_c2")
    val animatedBase = listOf(animated0, animated1, animated2)
    // 色相流动：整圈颜色沿闭环缓慢换位，只在正常态生效。
    // 流动色不经过 animateColorAsState，否则会一直追逐目标导致明显滞后。
    val flow = rememberInfiniteTransition(label = "glow_flow").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "glow_flow_phase",
    )
    val colors = if (state == AiGlowState.NORMAL) {
        GLOW_STOP_INDEX.map { index ->
            val stopAlpha = if (index == 1 || index == 2) 0.7f else 0.85f
            sampleGlowLoop(animatedBase, index / (4 - 1f) + flow.value)
                .copy(alpha = stopAlpha)
        }
    } else {
        GLOW_STOP_INDEX.map { index ->
            val stopAlpha = when (index) {
                1 -> 0.5f
                2 -> 0.7f
                else -> 0.85f
            }
            animatedBase[0].copy(alpha = stopAlpha)
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        // 一次构建、多层复用，避免逐层新建渐变
        val brush = Brush.sweepGradient(colors)
        val corner = CornerRadius(cornerRadius.toPx())
        // 出现时描边从内向外推到屏幕边缘。
        val grow = (1f - appear.value) * 24.dp.toPx() * layerScale
        val appearAlpha = appear.value
        // 多层柔光：inset 取层宽的一半，使每层外沿贴住屏幕边缘、光晕只向内洇。
        GLOW_LAYERS.forEach { layer ->
            val strokeWidth = layer.widthDp.dp.toPx() * layerScale
            val inset = strokeWidth / 2f + grow
            drawRoundRect(
                brush = brush,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = corner,
                style = Stroke(width = strokeWidth),
                alpha = layer.alpha * appearAlpha,
            )
        }
    }
}

/**
 * 按运行快照与通知换算炫光状态。
 *
 * 运行中为彩色闭环，完成转绿、失败转红，供全屏炫光与小窗炫光共用同一份判断。
 *
 * @param running 任务是否运行中
 * @param success 任务是否以成功结束
 * @param failure 任务是否以失败结束
 * @return 炫光状态
 * @author Joker.X
 */
fun aiGlowStateOf(running: Boolean, success: Boolean, failure: Boolean): AiGlowState = when {
    running -> AiGlowState.NORMAL
    success -> AiGlowState.SUCCESS
    failure -> AiGlowState.FAILURE
    else -> AiGlowState.NORMAL
}

/**
 * 四周炫光浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiEdgeGlowPreview() {
    AppTheme {
        AiEdgeGlow()
    }
}