package com.joker.defthand.feature.record.api.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/**
 * 可选标签。
 *
 * 应用内首页用于分类筛选，沿用设计系统的浅色语义。
 *
 * @param label 标签文案
 * @param selected 是否选中
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppText(
        text = label,
        level = AppTextLevel.CAPTION,
        color = if (selected) AppColors.onPrimary else AppColors.onSurfaceVariantSummary,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            // 平滑圆角填充：关闭平滑圆角时自动回退为圆弧圆角。
            .squircleSurface(
                color = if (selected) AppColors.primary else AppColors.surfaceContainerHigh,
                cornerRadius = RadiusSmall,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
    )
}

