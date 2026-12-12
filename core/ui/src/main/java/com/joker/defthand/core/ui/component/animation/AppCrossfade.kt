package com.joker.defthand.core.ui.component.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.text.AppText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * 内容交叉淡入淡出容器，可同时对尺寸做过渡。
 *
 * 与 [androidx.compose.animation.AnimatedContent] 不同，透明度由
 * [CompositingStrategy.ModulateAlpha] 逐帧混合并自行测量布局，不生成离屏层：COUI 材质面板的
 * 滤镜必须与底下的页面内容混合，包进离屏层会因为没有底色而退化成灰色。凡是淡入淡出中包含
 * 材质按钮，都应使用该容器。
 *
 * 尺寸过渡按上一个内容与当前内容的测量尺寸插值，因此切换时容器宽高平滑变化，不会像固定尺寸
 * 容器那样瞬间跳变；过渡期间两个内容都不裁剪，材质投影不会被切掉。
 *
 * @param targetState 当前目标状态
 * @param modifier 修饰符
 * @param durationMillis 淡入淡出与尺寸过渡时长
 * @param animateSize 是否在淡入淡出同时插值容器宽高
 * @param enterScale 当前内容的入场起始缩放，1 表示只做淡入
 * @param contentAlignment 内容在容器内的对齐方式
 * @param content 按状态渲染内容
 * @author Joker.X
 */
@Composable
fun <T> AppCrossfade(
    targetState: T,
    modifier: Modifier = Modifier,
    durationMillis: Int = 160,
    animateSize: Boolean = false,
    enterScale: Float = 1f,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable (T) -> Unit,
) {
    // 当前状态与上一个状态同时参与组合：上一个状态逐渐淡出，当前状态逐渐淡入。
    var current by remember { mutableStateOf(targetState) }
    var previous by remember { mutableStateOf<T?>(null) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(targetState) {
        if (targetState != current) {
            previous = current
            current = targetState
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis))
            previous = null
        }
    }

    Layout(
        modifier = modifier,
        content = {
            previous?.let { exited ->
                // 淡出内容按进度缩回，与入场缩放对称。
                val shrink = 1f - (1f - enterScale) * progress.value
                FadeLayer(alpha = 1f - progress.value, scale = shrink) { content(exited) }
            }
            val grow = enterScale + (1f - enterScale) * progress.value
            FadeLayer(alpha = progress.value, scale = grow) { content(current) }
        },
    ) { measurables, constraints ->
        // 两个内容按自然尺寸测量，尺寸过渡在各自的测量结果之间插值。
        val placeables = measurables.map { measurable ->
            measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        }
        val target = placeables.last()
        val source = if (placeables.size > 1) placeables.first() else target
        val fraction = if (animateSize) progress.value else 1f
        val width = (source.width + (target.width - source.width) * fraction).roundToInt()
        val height = (source.height + (target.height - source.height) * fraction).roundToInt()
        layout(width, height) {
            placeables.forEach { placeable ->
                val x = when {
                    contentAlignment == Alignment.CenterEnd -> width - placeable.width
                    contentAlignment == Alignment.Center -> (width - placeable.width) / 2
                    else -> 0
                }
                val y = when {
                    contentAlignment == Alignment.CenterVertically ||
                        contentAlignment == Alignment.Center -> (height - placeable.height) / 2
                    contentAlignment == Alignment.BottomStart ||
                        contentAlignment == Alignment.BottomEnd ||
                        contentAlignment == Alignment.BottomCenter -> height - placeable.height
                    else -> 0
                }
                placeable.placeRelative(x, y)
            }
        }
    }
}

/**
 * 单层淡入淡出包装：透明度逐帧混合，不生成离屏层。
 *
 * @param alpha 当前透明度
 * @param scale 当前缩放
 * @param content 内容
 * @author Joker.X
 */
@Composable
private fun FadeLayer(alpha: Float, scale: Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) {
        content()
    }
}

/**
 * 交叉淡入淡出浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppCrossfadePreview() {
    AppTheme {
        var expanded by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1200)
                expanded = !expanded
            }
        }
        AppCrossfade(
            targetState = expanded,
            animateSize = true,
            modifier = Modifier.padding(16.dp),
        ) { state ->
            AppText(text = if (state) "展开后的内容" else "收起")
        }
    }
}
