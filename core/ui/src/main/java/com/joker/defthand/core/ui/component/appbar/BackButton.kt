package com.joker.defthand.core.ui.component.appbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 回退按钮组件
 *
 * @param modifier 修饰符，用于自定义组件样式
 * @param tint 图标颜色，默认使用Unspecified颜色
 * @param onClick 点击回调函数
 * @author Joker.X
 */
@Composable
fun BackButton(
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit = {}
) {
    // 进入页面时图标带一次旋转回正，替代静态直接出现。
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(BackIconDrawMillis, easing = FastOutSlowInEasing),
        )
    }

    AppIconButton(
        painter = painterResource(CoreRes.drawable.ic_tabler_chevron_left),
        contentDescription = null,
        onClick = onClick,
        modifier = modifier,
        iconModifier = Modifier.graphicsLayer {
            // 旋转与淡入同源，收起时观感一致。
            alpha = progress.value
            rotationZ = (1f - progress.value) * -90f
            scaleX = 0.82f + 0.18f * progress.value
            scaleY = 0.82f + 0.18f * progress.value
        },
    )
}

/** 返回图标入场动画时长。 */
private const val BackIconDrawMillis = 280

/**
 * 回退按钮预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun BackButtonPreview() {
    AppTheme {
        BackButton()
    }
}