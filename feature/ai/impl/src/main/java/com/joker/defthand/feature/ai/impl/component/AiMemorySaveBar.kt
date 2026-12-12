package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 保存栏。
 *
 * 左侧展示未保存状态或超出容量提示，右侧提供放弃与保存动作。
 *
 * @param draftByteSize 草稿的 UTF-8 字节数
 * @param maxByteSize 单作用域容量上限（字节）
 * @param isSaving 是否正在写入记忆
 * @param canSave 是否允许保存
 * @param onDiscard 放弃草稿回调
 * @param onSave 保存草稿回调
 * @author Joker.X
 */
@Composable
internal fun AiMemorySaveBar(
    draftByteSize: Int,
    maxByteSize: Int,
    isSaving: Boolean,
    canSave: Boolean,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
) {
    // 草稿超过容量上限时提示语与状态点使用错误色。
    val overLimit = draftByteSize > maxByteSize
    AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
        AppRow(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (overLimit) AppColors.error else AppColors.primary, ShapeCircle),
            )
            SpaceHorizontalSmall()
            AppText(
                text = stringResource(
                    if (overLimit) AiImplRes.string.ai_memory_over_limit else AiImplRes.string.ai_memory_dirty,
                ),
                level = AppTextLevel.CAPTION,
                color = if (overLimit) AppColors.error else AppColors.onSurfaceVariantSummary,
            )
        }
        AppTextButton(
            text = stringResource(AiImplRes.string.ai_memory_discard),
            onClick = onDiscard,
            enabled = !isSaving,
            tone = AppTextButtonTone.FILLED,
        )
        AppTextButton(
            text = stringResource(
                if (isSaving) AiImplRes.string.ai_memory_saving else AiImplRes.string.ai_memory_save
            ),
            onClick = onSave,
            enabled = canSave,
            tone = AppTextButtonTone.PRIMARY,
        )
    }
}

/**
 * 保存栏浅色与深色预览：未保存改动。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemorySaveBarPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemorySaveBar(
                draftByteSize = 1_248,
                maxByteSize = 64 * 1_024,
                isSaving = false,
                canSave = true,
                onDiscard = {},
                onSave = {},
            )
        }
    }
}
