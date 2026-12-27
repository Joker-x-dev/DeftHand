package com.joker.defthand.feature.launch.impl.view

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 浣熊从左下方探头，在问候落笔时轻轻摆正。
 * @param image 透明标志资源
 * @param lead 与手写问候共用的入场等待时间
 * @param modifier 标志尺寸
 */
@Composable
internal fun GuideLogo(@DrawableRes image: Int, lead: Long, modifier: Modifier) {
    val preview = LocalInspectionMode.current
    val reveal = remember { Animatable(if (preview) 1f else 0f) }
    val tilt = remember { Animatable(if (preview) 0f else -9f) }
    LaunchedEffect(Unit) {
        if (preview) return@LaunchedEffect
        delay(lead + 120)
        launch { reveal.animateTo(1f, tween(420)) }
        // 身体先停稳，头部稍晚回正，避免与书写动作争夺视线。
        delay(310)
        tilt.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 150f))
    }
    Image(
        painter = painterResource(image),
        contentDescription = null,
        modifier = modifier.graphicsLayer {
            val remaining = 1f - reveal.value
            translationX = -size.width * 0.09f * remaining
            translationY = size.height * 0.18f * remaining
            rotationZ = tilt.value
            alpha = (reveal.value * 1.5f).coerceAtMost(1f)
        },
    )
}
