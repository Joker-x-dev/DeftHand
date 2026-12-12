package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.isInDarkTheme

/**
 * 底部极光渐变背景。
 *
 * 三团径向渐变分别位于左下、中下与右下，颜色随深浅色切换。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiAuroraBackground(modifier: Modifier = Modifier) {
    val isDark = isInDarkTheme()
    val blue = AppColors.auroraBlue
    val pink = AppColors.auroraPink
    val peach = AppColors.auroraPeach
    val alpha = if (isDark) 0.35f else 0.5f
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(300.dp),
    ) {
        val width = size.width
        val height = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blue.copy(alpha = alpha), Color.Transparent),
                center = Offset(width * 0.10f, height),
                radius = width * 0.85f,
            ),
            radius = width * 0.85f,
            center = Offset(width * 0.10f, height),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(pink.copy(alpha = alpha), Color.Transparent),
                center = Offset(width * 0.50f, height * 1.05f),
                radius = width * 0.90f,
            ),
            radius = width * 0.90f,
            center = Offset(width * 0.50f, height * 1.05f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(peach.copy(alpha = alpha), Color.Transparent),
                center = Offset(width * 0.92f, height * 0.98f),
                radius = width * 0.80f,
            ),
            radius = width * 0.80f,
            center = Offset(width * 0.92f, height * 0.98f),
        )
    }
}

/** 输入区凝光向输入框上方额外延伸的高度（dp）。 */
internal val AI_CHAT_HAZE_EXTRA_HEIGHT = 40.dp

/** 极光背景预览高度。 */
private val AuroraPreviewHeight = 300.dp

/**
 * 底部极光背景浅色/深色预览。
 *
 * 只绘制渐变，预览验证光团位置与深浅色取值。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiChatBackdropPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(AuroraPreviewHeight),
        ) {
            AiAuroraBackground(modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}
