package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 文档视图切换控件。
 *
 * @param editing 是否处于编辑视图
 * @param enabled 是否允许切换，写入过程中禁止切换
 * @param onEditingChange 视图切换回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryModeSwitch(
    editing: Boolean,
    enabled: Boolean,
    onEditingChange: (Boolean) -> Unit,
) {
    AppRow(
        modifier = Modifier
            .background(AppColors.surfaceContainerHigh, ShapeMedium)
            .padding(SpacePaddingXSmall),
        fillMaxWidth = false,
    ) {
        AiMemoryModeOption(
            text = stringResource(AiImplRes.string.ai_memory_mode_preview),
            selected = !editing,
            enabled = enabled,
            onClick = { onEditingChange(false) },
        )
        AiMemoryModeOption(
            text = stringResource(AiImplRes.string.ai_memory_mode_edit),
            selected = editing,
            enabled = enabled,
            onClick = { onEditingChange(true) },
        )
    }
}

/**
 * 文档视图切换选项。
 *
 * @param text 选项文本
 * @param selected 是否为当前视图
 * @param enabled 是否允许点击
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun AiMemoryModeOption(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .background(if (selected) AppColors.surface else Color.Transparent, ShapeSmall)
            .clickable(enabled = enabled && !selected, onClick = onClick)
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpacePaddingXSmall),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = text,
            level = AppTextLevel.CAPTION,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) AppColors.onSurface else AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 视图切换浅色与深色预览：编辑视图选中。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryModeSwitchPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemoryModeSwitch(
                editing = true,
                enabled = true,
                onEditingChange = {},
            )
        }
    }
}
