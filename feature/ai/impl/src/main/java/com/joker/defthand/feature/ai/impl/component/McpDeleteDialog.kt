package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.model.McpServerCard
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP 服务器删除确认弹窗。
 *
 * 删除会同时注销该服务器的远端工具，因此需要用户在弹窗中再次确认；
 * 确认按钮落在 COUI 按钮栏的 neutral 位并使用错误色，与被动的取消操作区分开。
 *
 * @param card 待确认删除的服务器，null 表示弹窗关闭
 * @param onConfirm 确认回调
 * @param onDismiss 取消回调
 * @author Joker.X
 */
@Composable
internal fun McpDeleteDialog(
    card: McpServerCard?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmDialog(
        show = card != null,
        title = stringResource(AiImplRes.string.ai_mcp_delete_title),
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_mcp_cancel),
                onClick = onDismiss,
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_mcp_delete),
                onClick = onConfirm,
            ),
        ),
        destructive = true,
        onDismissRequest = onDismiss,
        customContent = {
            // 关闭后退场动画期间条目已置空，主体内容不再展示。
            card?.let { current ->
                AppText(
                    text = stringResource(AiImplRes.string.ai_mcp_delete_message, current.name),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurface,
                )
            }
        },
    )
}
