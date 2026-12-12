package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXXLarge
import com.joker.defthand.core.designsystem.component.VerticalScroll
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.preview.AiSkillPreviewData
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import com.joker.defthand.feature.ai.impl.model.AiSkillDetail
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能详情说明正文的最大高度。
 *
 * 技能正文可能很长，弹窗内限制高度并允许内部滚动，避免把操作按钮挤出屏幕。
 */
private val DetailBodyMaxHeight = SpaceVerticalXXLarge * 6

/**
 * 技能详情弹窗。
 *
 * 展示来源、标识、示例说法与执行说明正文；只有安装技能提供卸载入口，内置技能不显示该动作，
 * 从界面层面表达「内置技能不可删除」。卸载前由调用方再确认一次。
 *
 * @param detail 详情数据，null 表示弹窗关闭
 * @param onDismiss 关闭回调
 * @param onUninstallRequest 请求卸载回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillDetailDialog(
    detail: AiSkillDetail?,
    onDismiss: () -> Unit,
    onUninstallRequest: (AiSkillItem) -> Unit,
) {
    val skill = detail?.skill
    AppDialog(
        show = skill != null,
        title = skill?.display.orEmpty(),
        summary = skill?.description.orEmpty(),
        onDismissRequest = onDismiss,
        customContent = {
            // 关闭后退场动画期间详情已置空，主体内容不再展示。
            detail?.let { current ->
                val currentSkill = current.skill
                AppColumn {
                    AppRow(fillMaxWidth = false) {
                        AiSkillOriginTag(installed = currentSkill.installed)
                        SpaceHorizontalSmall()
                        AppText(
                            text = currentSkill.id,
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceVariantSummary,
                        )
                    }
                    if (currentSkill.examples.isNotEmpty()) {
                        SpaceVerticalMedium()
                        AppText(
                            text = stringResource(AiImplRes.string.ai_skills_detail_examples),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceVariantSummary,
                        )
                        SpaceVerticalXSmall()
                        AppText(
                            text = currentSkill.examples.joinToString("、"),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.onSurface,
                        )
                    }
                    SpaceVerticalMedium()
                    AppText(
                        text = stringResource(AiImplRes.string.ai_skills_detail_body),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                    SpaceVerticalXSmall()
                    // 正文异步读取，读取完成前展示占位文案，避免弹窗内容跳变过大。
                    VerticalScroll(modifier = Modifier.heightIn(max = DetailBodyMaxHeight)) {
                        AppText(
                            text = current.body.ifBlank { currentSkill.description },
                            level = AppTextLevel.CAPTION,
                            color = AppColors.onSurface,
                        )
                    }
                }
            }
        },
        content = {
            // 卸载不可恢复，按钮落在 COUI 的 neutral 位并使用错误色。
            DialogButtonBar(
                negative = DialogButtonBarAction(
                    text = stringResource(AiImplRes.string.ai_skills_detail_close),
                    onClick = onDismiss,
                ),
                positive = null,
                neutral = skill?.takeIf { it.removable }?.let { removable ->
                    DialogButtonBarAction(
                        text = stringResource(AiImplRes.string.ai_skills_uninstall),
                        onClick = { onUninstallRequest(removable) },
                    )
                },
            )
        },
    )
}

/**
 * 技能详情弹窗浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSkillDetailDialogPreview() {
    AppTheme {
        AiSkillDetailDialog(
            detail = PreviewSkillDetail,
            onDismiss = {},
            onUninstallRequest = {},
        )
    }
}

/** 技能详情预览数据。 */
private val PreviewSkillDetail = AiSkillDetail(
    skill = AiSkillPreviewData.builtin,
    body = "把最近一次成功的操作整理成可复用的规则，执行时按同一顺序回放。",
)
