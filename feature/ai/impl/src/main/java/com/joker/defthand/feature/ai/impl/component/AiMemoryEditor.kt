package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewData

/**
 * 文档编辑区。
 *
 * 使用无边框编辑区还原文档形态：点击任意位置聚焦输入，未输入内容时展示占位文案。
 *
 * @param value 当前草稿
 * @param enabled 是否允许编辑
 * @param onValueChange 草稿变更回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryEditor(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null) { focusRequester.requestFocus() }
            .padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium),
    ) {
        if (value.isEmpty()) {
            AppText(
                text = stringResource(AiImplRes.string.ai_memory_editor_placeholder),
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            textStyle = AppTextStyles.body2.copy(color = AppColors.onSurface),
            cursorBrush = SolidColor(AppColors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
    }
}

/**
 * 文档只读视图。
 *
 * @param content 记忆文本
 * @author Joker.X
 */
@Composable
internal fun AiMemoryPreview(content: String) {
    AppText(
        text = content,
        level = AppTextLevel.SECONDARY,
        color = AppColors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacePaddingLarge, vertical = SpacePaddingMedium),
    )
}

/**
 * 文档空态。
 *
 * 点击任意位置进入编辑视图，与空记忆时直接开始记录的行为一致。
 *
 * @param onStartEditing 进入编辑视图回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryEmptyDocument(onStartEditing: () -> Unit) {
    AppColumn(
        modifier = Modifier
            .clickable(onClick = onStartEditing)
            .padding(SpacePaddingLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppText(
            text = stringResource(AiImplRes.string.ai_memory_empty_title),
            level = AppTextLevel.BODY,
            fontWeight = FontWeight.Medium,
            color = AppColors.onSurface,
        )
        SpaceVerticalSmall()
        AppText(
            text = stringResource(AiImplRes.string.ai_memory_empty_summary),
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 文档编辑区浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryEditorPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemoryEditor(
                value = AiMemoryPreviewData.GLOBAL_CONTENT,
                enabled = true,
                onValueChange = {},
            )
        }
    }
}

/**
 * 文档空态浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryEmptyDocumentPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemoryEmptyDocument(onStartEditing = {})
        }
    }
}
