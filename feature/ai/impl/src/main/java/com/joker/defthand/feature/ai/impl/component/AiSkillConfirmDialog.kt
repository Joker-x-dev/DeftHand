package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.preview.AiSkillPreviewData
import com.joker.defthand.feature.ai.impl.model.PendingSkillImportReplacement
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 卸载技能确认弹窗。
 *
 * 卸载会删除应用私有目录中的技能文件且无法恢复，因此先确认再执行；内置技能没有卸载入口，
 * 不会进入本弹窗。
 *
 * @param skill 待确认卸载的技能，null 表示弹窗关闭
 * @param onConfirm 确认回调
 * @param onDismiss 取消回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillUninstallDialog(
    skill: AiSkillItem?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmDialog(
        show = skill != null,
        title = stringResource(AiImplRes.string.ai_skills_uninstall_title),
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_skills_install_cancel),
                onClick = onDismiss,
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_skills_uninstall),
                onClick = onConfirm,
            ),
        ),
        destructive = true,
        onDismissRequest = onDismiss,
        customContent = {
            // 关闭后退场动画期间技能已置空，主体内容不再展示。
            skill?.let { current ->
                AppText(
                    text = stringResource(AiImplRes.string.ai_skills_uninstall_message, current.display),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurface,
                )
            }
        },
    )
}

/**
 * 本地导入覆盖确认弹窗。
 *
 * 选中的技能包与已安装技能重名时先确认再覆盖：覆盖会替换对方全部文件，与卸载后再安装等价，
 * 因此需要一次显式确认；确认后按同一份技能包重试，覆盖语义仍由安装器统一判定。
 *
 * @param pending 待确认的本地导入，null 表示弹窗关闭
 * @param onConfirm 确认覆盖回调
 * @param onDismiss 放弃覆盖回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillImportReplaceDialog(
    pending: PendingSkillImportReplacement?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppConfirmDialog(
        show = pending != null,
        title = stringResource(AiImplRes.string.ai_skills_import_replace_title),
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_skills_install_keep),
                onClick = onDismiss,
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_skills_install_replace),
                isPrimary = true,
                onClick = onConfirm,
            ),
        ),
        onDismissRequest = onDismiss,
        customContent = {
            // 关闭后退场动画期间待覆盖项已置空，主体内容不再展示。
            pending?.let { current ->
                AppText(
                    text = stringResource(
                        AiImplRes.string.ai_skills_import_replace_prompt,
                        current.skillId,
                    ),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurface,
                )
            }
        },
    )
}

/**
 * 卸载技能确认弹窗浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSkillUninstallDialogPreview() {
    AppTheme {
        AiSkillUninstallDialog(
            skill = AiSkillPreviewData.installed,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

/**
 * 覆盖导入确认弹窗浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSkillImportReplaceDialogPreview() {
    AppTheme {
        AiSkillImportReplaceDialog(
            pending = PreviewPendingReplacement,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

/** 覆盖导入预览用的冲突技能。 */
private val PreviewPendingReplacement = PendingSkillImportReplacement(
    skillId = "pdf-toolkit",
    uri = "content://preview/skills/pdf-toolkit.zip",
)
