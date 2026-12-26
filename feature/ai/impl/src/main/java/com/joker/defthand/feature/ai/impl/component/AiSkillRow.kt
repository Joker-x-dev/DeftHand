package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiSkillItem
import com.joker.defthand.feature.ai.impl.preview.AiSkillPreviewData

/**
 * 技能设置行。
 *
 * 左侧点击打开详情，右侧开关独立控制该技能是否参与运行，竖分隔线与两段各自的按压反馈由 COUI
 * 带分隔线设置项绘制。资源数量作为行底部补充信息，与技能标识一起展示；来源标签只在详情页展示，
 * 列表行不再重复标记。
 *
 * @param skill 技能条目
 * @param enabled 是否允许操作当前技能
 * @param onEnabledChange 启用开关变化回调
 * @param onClick 打开详情回调
 * @author Joker.X
 */
@Composable
internal fun AiSkillRow(
    skill: AiSkillItem,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    AppSwitchWithDividerPreference(
        title = skill.display,
        summary = skill.description,
        checked = skill.enabled,
        enabled = enabled,
        onCheckedChange = onEnabledChange,
        onClick = onClick,
        bottomAction = {
            AppText(
                // 资源数量用于判断技能包是否带参考资料，与技能标识一起放在说明下方。
                text = skill.id + " · " + stringResource(
                    AiImplRes.string.ai_skills_resource_count,
                    skill.resourceCount,
                ),
                level = AppTextLevel.LABEL,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/**
 * 技能来源标签。
 *
 * @param installed 是否为用户安装的技能
 * @author Joker.X
 */
@Composable
internal fun AiSkillOriginTag(installed: Boolean) {
    if (installed) {
        AppTag(
            text = stringResource(AiImplRes.string.ai_skills_tag_installed),
            containerColor = AppColors.secondaryContainer,
            contentColor = AppColors.onSecondaryContainer,
        )
    } else {
        AppTag(text = stringResource(AiImplRes.string.ai_skills_tag_builtin))
    }
}

/**
 * 技能行浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiSkillRowPreview() {
    AppTheme {
        AppCard {
            AppListGroup {
                item {
                    AiSkillRow(
                        skill = AiSkillPreviewData.builtin,
                        onEnabledChange = {},
                        onClick = {},
                    )
                }
                item {
                    AiSkillRow(
                        skill = AiSkillPreviewData.installed,
                        onEnabledChange = {},
                        onClick = {},
                    )
                }
            }
        }
    }
}
