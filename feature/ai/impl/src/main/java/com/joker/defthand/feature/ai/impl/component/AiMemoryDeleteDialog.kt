package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiMemoryConfirmation
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 删除确认弹层。
 *
 * 清空全部与删除单个作用域共用同一弹层形态，标题、说明与确认文案按目标切换。
 *
 * @param confirmation 待确认的删除操作
 * @param isSaving 是否正在写入记忆，写入过程中禁止确认
 * @param onConfirm 确认回调
 * @param onDismiss 取消回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryDeleteConfirmDialog(
    confirmation: AiMemoryConfirmation,
    isSaving: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title: String
    val summary: String
    val confirmText: String
    when (confirmation) {
        AiMemoryConfirmation.ClearAll -> {
            title = stringResource(AiImplRes.string.ai_memory_clear_all)
            summary = stringResource(AiImplRes.string.ai_memory_clear_all_summary)
            confirmText = stringResource(AiImplRes.string.ai_memory_clear_all_action)
        }

        is AiMemoryConfirmation.DeleteScope -> {
            title = stringResource(AiImplRes.string.ai_memory_delete_scope)
            summary = stringResource(
                AiImplRes.string.ai_memory_delete_scope_summary,
                memoryScopeTitle(confirmation.kind, confirmation.label),
            )
            confirmText = stringResource(AiImplRes.string.ai_memory_delete_action)
        }
    }
    AppConfirmDialog(
        show = true,
        title = title,
        summary = summary,
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_memory_cancel),
                enabled = !isSaving,
                onClick = onDismiss,
            ),
            AppDialogAction(
                text = confirmText,
                enabled = !isSaving,
                onClick = onConfirm,
            ),
        ),
        destructive = true,
        onDismissRequest = onDismiss,
    )
}

/**
 * 删除确认弹层浅色与深色预览：清空全部记忆。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryDeleteConfirmDialogPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AiMemoryDeleteConfirmDialog(
                confirmation = AiMemoryConfirmation.ClearAll,
                isSaving = false,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}
