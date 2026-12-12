package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.component.VerticalScroll
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXXLarge
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.SkillInstallSheetState
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import com.joker.defthand.feature.ai.impl.model.AiSkillCandidateItem

/**
 * 安装弹层候选列表的最大高度。
 *
 * 仓库可能包含很多技能，列表限制高度并内部滚动，保证输入框与操作按钮始终可见。
 */
private val CandidateListMaxHeight = SpaceVerticalXXLarge * 6

/**
 * 从 GitHub 安装技能的弹窗。
 *
 * 流程为「填仓库 → 检查 → 逐个安装」。检查与安装期间禁用入口，避免并发改动技能目录；
 * 目标已存在时不直接覆盖，而是在弹窗内展示覆盖确认，由用户决定。
 *
 * @param show 是否显示
 * @param repositoryInput 仓库地址输入
 * @param state 弹层阶段
 * @param pendingReplace 待确认覆盖的候选技能
 * @param onRepositoryInputChange 输入变化回调
 * @param onInspect 检查仓库回调
 * @param onInstall 安装选中候选回调
 * @param onReplaceConfirm 确认覆盖回调
 * @param onReplaceCancel 放弃覆盖回调
 * @param onDismiss 关闭回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillInstallDialog(
    show: Boolean,
    repositoryInput: String,
    state: SkillInstallSheetState,
    pendingReplace: AiSkillCandidateItem?,
    onRepositoryInputChange: (String) -> Unit,
    onInspect: () -> Unit,
    onInstall: (AiSkillCandidateItem) -> Unit,
    onReplaceConfirm: () -> Unit,
    onReplaceCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 检查与安装是不可中断的异步步骤，期间关闭弹窗会让结果落到已销毁的界面状态上。
    val busy = state is SkillInstallSheetState.Inspecting || state is SkillInstallSheetState.Installing
    AppDialog(
        show = show,
        title = stringResource(AiImplRes.string.ai_skills_install_title),
        summary = stringResource(AiImplRes.string.ai_skills_install_hint),
        onDismissRequest = { if (!busy) onDismiss() },
        customContent = {
            AppColumn {
                AppTextField(
                    value = repositoryInput,
                    onValueChange = onRepositoryInputChange,
                    label = stringResource(AiImplRes.string.ai_skills_install_hint),
                    singleLine = true,
                )
                SpaceVerticalMedium()
                when (state) {
                    SkillInstallSheetState.Idle -> Unit
                    SkillInstallSheetState.Inspecting -> StatusText(
                        text = stringResource(AiImplRes.string.ai_skills_install_inspecting),
                        color = AppColors.onSurfaceVariantSummary,
                    )

                    SkillInstallSheetState.Installing -> StatusText(
                        text = stringResource(AiImplRes.string.ai_skills_install_installing),
                        color = AppColors.onSurfaceVariantSummary,
                    )

                    is SkillInstallSheetState.Failed -> StatusText(
                        text = state.message,
                        color = AppColors.error,
                    )

                    is SkillInstallSheetState.Candidates -> {
                        SkillCandidateList(
                            items = state.items,
                            enabled = pendingReplace == null,
                            onInstall = onInstall,
                        )
                    }
                }
                if (pendingReplace != null) {
                    SpaceVerticalMedium()
                    AppText(
                        text = stringResource(
                            AiImplRes.string.ai_skills_install_replace_prompt,
                            pendingReplace.id,
                        ),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurface,
                    )
                    SpaceVerticalSmall()
                    DialogButtonBar(
                        negative = DialogButtonBarAction(
                            text = stringResource(AiImplRes.string.ai_skills_install_keep),
                            onClick = onReplaceCancel,
                        ),
                        positive = DialogButtonBarAction(
                            text = stringResource(AiImplRes.string.ai_skills_install_replace),
                            recommended = true,
                            onClick = onReplaceConfirm,
                        ),
                    )
                }
            }
        },
        content = {
            DialogButtonBar(
                negative = DialogButtonBarAction(
                    text = stringResource(AiImplRes.string.ai_skills_install_cancel),
                    enabled = !busy,
                    onClick = onDismiss,
                ),
                positive = DialogButtonBarAction(
                    text = stringResource(AiImplRes.string.ai_skills_install_check),
                    enabled = !busy,
                    recommended = true,
                    onClick = onInspect,
                ),
            )
        },
    )
}

/**
 * 安装弹层状态文案。
 *
 * @param text 文案
 * @param color 文字颜色
 * @author Joker.X
 */
@Composable
private fun StatusText(text: String, color: Color) {
    AppText(text = text, level = AppTextLevel.CAPTION, color = color)
}

/**
 * 候选技能列表。
 *
 * @param items 候选技能
 * @param enabled 是否允许发起安装，覆盖确认期间禁用
 * @param onInstall 安装回调
 * @author Joker.X
 */
@Composable
private fun SkillCandidateList(
    items: List<AiSkillCandidateItem>,
    enabled: Boolean,
    onInstall: (AiSkillCandidateItem) -> Unit,
) {
    VerticalScroll(modifier = Modifier.heightIn(max = CandidateListMaxHeight)) {
        items.forEach { candidate ->
            AppRow(verticalAlignment = Alignment.CenterVertically) {
                AppColumn(
                    modifier = Modifier.weight(1f),
                    fillMaxWidth = false,
                ) {
                    AppText(
                        text = candidate.id,
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AppText(
                        text = candidate.relativePath,
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_skills_install_action),
                    onClick = { onInstall(candidate) },
                    enabled = enabled,
                    tone = AppTextButtonTone.FILLED,
                )
            }
        }
    }
}

/**
 * 从仓库安装技能弹层浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSkillInstallDialogPreview() {
    AppTheme {
        AiSkillInstallDialog(
            show = true,
            repositoryInput = PreviewSkillRepository,
            state = SkillInstallSheetState.Candidates(
                repository = "example/skills",
                ref = "main",
                items = PreviewSkillCandidates,
            ),
            pendingReplace = null,
            onRepositoryInputChange = {},
            onInspect = {},
            onInstall = {},
            onReplaceConfirm = {},
            onReplaceCancel = {},
            onDismiss = {},
        )
    }
}

/** 安装弹层预览用仓库地址。 */
private const val PreviewSkillRepository = "https://github.com/example/skills"

/** 安装弹层预览用候选技能。 */
private val PreviewSkillCandidates = listOf(
    AiSkillCandidateItem(id = "pdf-toolkit", relativePath = "skills/pdf-toolkit"),
    AiSkillCandidateItem(id = "convert-rule", relativePath = "skills/convert-rule"),
)
