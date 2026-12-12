package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 子代理档案删除确认弹窗。
 *
 * 删除只作用于自定义档案，内置档案在进入前已被拦截；确认按钮落在 COUI 按钮栏的 neutral 位
 * 并使用错误色，与取消区分。
 *
 * @param profile 待确认删除的档案，null 表示弹窗关闭
 * @param onConfirm 确认回调
 * @param onDismiss 取消回调
 * @author Joker.X
 */
@Composable
internal fun SubagentDeleteDialog(
    profile: SubagentProfile?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmDialog(
        show = profile != null,
        title = stringResource(AiImplRes.string.ai_subagent_delete_title),
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_subagent_cancel),
                onClick = onDismiss,
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_subagent_delete),
                onClick = onConfirm,
            ),
        ),
        destructive = true,
        onDismissRequest = onDismiss,
        customContent = {
            // 关闭后退场动画期间档案已置空，主体内容不再展示。
            profile?.let { current ->
                AppText(
                    text = stringResource(AiImplRes.string.ai_subagent_delete_message, current.name),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurface,
                )
            }
        },
    )
}
