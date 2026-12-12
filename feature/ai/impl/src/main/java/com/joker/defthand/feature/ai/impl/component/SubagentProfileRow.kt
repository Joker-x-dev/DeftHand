package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentBuiltinProfiles
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 子代理档案列表项。
 *
 * 行内直接展示档案名称，摘要下方给出工具要点；左侧点击查看或编辑，右侧开关独立控制启停，
 * 竖分隔线与两段各自的按压反馈由 COUI 带分隔线设置项绘制。内置档案的开关同样可切换，只是其余字段只读。
 *
 * @param profile 档案
 * @param onEnabledChange 启停开关变化回调
 * @param onClick 整行点击回调
 * @author Joker.X
 */
@Composable
internal fun SubagentProfileRow(
    profile: SubagentProfile,
    onEnabledChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    AppSwitchWithDividerPreference(
        title = profile.name,
        summary = subagentProfileSummary(profile),
        checked = profile.enabled,
        onCheckedChange = onEnabledChange,
        onClick = onClick,
    )
}

/**
 * 档案摘要文本。
 *
 * 摘要为空时回落为适用场景；工具要点按档案声明的显式工具推导，便于用户在列表上直接判断能力范围。
 *
 * @param profile 档案
 * @return 列表摘要
 * @author Joker.X
 */
@Composable
internal fun subagentProfileSummary(profile: SubagentProfile): String {
    val summary = profile.summary.ifBlank { profile.whenToUse }
    val tools = profile.resolvedToolHighlights()
    if (tools.isEmpty()) return summary
    return summary + "\n" + stringResource(
        AiImplRes.string.ai_subagent_tools_line,
        tools.joinToString(separator = ", "),
    )
}

/**
 * 档案列表项浅色与深色预览。
 *
 * 覆盖内置档案与启用、停用的自定义档案，便于检查工具摘要与开关形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubagentProfileRowPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            AppCard {
                AppListGroup {
                    SubagentBuiltinProfiles.ALL.forEach { profile ->
                        item(key = profile.name) {
                            SubagentProfileRow(profile = profile, onEnabledChange = {}, onClick = {})
                        }
                    }
                }
            }
        }
    }
}
