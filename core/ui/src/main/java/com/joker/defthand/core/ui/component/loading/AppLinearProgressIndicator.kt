package com.joker.defthand.core.ui.component.loading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceIndicator
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator
import io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults

/**
 * 应用统一线性进度指示器。
 *
 * 轨道、圆头裁剪与进度绘制由 COUI [LinearProgressIndicator] 负责；前景取主色、轨道取分隔线色，
 * 高度默认沿用项目指示器高度 [SpaceIndicator]，调用方只传入 0f 到 1f 的进度值。
 *
 * @param progress 当前进度，0f 到 1f，超出范围按端点截断
 * @param modifier 修饰符
 * @param height 指示器高度，默认 [SpaceIndicator]
 * @author Joker.X
 */
@Composable
fun AppLinearProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = SpaceIndicator,
) {
    val colors = ProgressIndicatorDefaults.progressIndicatorColors(
        foregroundColor = AppColors.primary,
        backgroundColor = AppColors.dividerLine,
    )
    LinearProgressIndicator(
        progress = progress.coerceIn(0f, 1f),
        modifier = modifier,
        height = height,
        colors = colors,
    )
}

/**
 * 线性进度指示器浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppLinearProgressIndicatorPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppLinearProgressIndicator(progress = 0.42f, modifier = Modifier.fillMaxWidth())
            AppLinearProgressIndicator(progress = 1f, modifier = Modifier.fillMaxWidth())
        }
    }
}
