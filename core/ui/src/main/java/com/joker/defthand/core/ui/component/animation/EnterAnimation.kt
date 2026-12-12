package com.joker.defthand.core.ui.component.animation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.text.AppText
import kotlinx.coroutines.delay

/** 相邻条目入场动画的启动间隔，形成自上而下的依次出现。 */
private const val EnterStepMillis = 40L

/** 单块内容的入场动画时长。 */
private const val EnterDurationMillis = 320

/**
 * 内容入场动画容器。
 *
 * 以淡入叠加轻微上移呈现，纵向位移在首帧后收敛为 0，不改变最终布局；
 * 通过 [index] 递增启动延迟，同屏多块内容自上而下依次出现。
 *
 * 只在进入组合时播放一次，页面切换或重新进入时重新播放。
 *
 * @param index 同屏内该内容块的顺序，从 0 开始
 * @param modifier 修饰符
 * @param offset 入场时的纵向位移距离，越大越明显
 * @param content 内容
 * @author Joker.X
 */
@Composable
fun EnterAnimation(
    index: Int = 0,
    modifier: Modifier = Modifier,
    offset: Dp = SpaceVerticalMedium,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val offsetPx = with(LocalDensity.current) { offset.toPx() }

    LaunchedEffect(Unit) {
        // 首块内容不等待，后续内容按顺序依次启动。
        if (index > 0) delay(index * EnterStepMillis)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(EnterDurationMillis, easing = FastOutSlowInEasing),
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            // 位移与透明度取自同一条进度，两段观感一致。
            alpha = progress.value
            translationY = (1f - progress.value) * offsetPx
        },
    ) {
        content()
    }
}

/**
 * 入场动画浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun EnterAnimationPreview() {
    AppTheme {
        EnterAnimation(index = 1) {
            AppText(text = "依次出现的内容块")
        }
    }
}