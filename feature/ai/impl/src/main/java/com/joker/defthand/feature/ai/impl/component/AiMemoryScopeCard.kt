package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind
import com.joker.defthand.feature.ai.impl.preview.AiMemoryPreviewData

/**
 * 记忆条目行。
 *
 * 标题为作用域名称，摘要展示记忆规模；左侧点击把该作用域切换为当前文档，右侧是选中标记与删除入口，
 * 竖分隔线与两段各自的按压反馈由 COUI 带分隔线设置项绘制。
 *
 * @param entry 记忆条目
 * @param enabled 是否允许切换和删除
 * @param selected 是否为当前选中的作用域
 * @param onSelect 选中回调
 * @param onDelete 删除回调
 * @author Joker.X
 */
@Composable
internal fun AiMemoryScopeCard(
    entry: AiMemoryScopeEntry,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean = true,
) {
    AppActionWithDividerPreference(
        title = memoryScopeTitle(entry.kind, entry.label),
        summary = when {
            entry.content.isNotEmpty() -> formatMemoryBytes(entry.byteSize) + " · " +
                pluralStringResource(AiImplRes.plurals.ai_memory_entry_lines, entry.lineCount, entry.lineCount)
            entry.kind == AiMemoryScopeKind.GLOBAL -> stringResource(AiImplRes.string.ai_mind_memory_hint)
            entry.label == "focus" -> stringResource(AiImplRes.string.ai_mind_focus_hint)
            entry.kind == AiMemoryScopeKind.PERSONAL -> stringResource(AiImplRes.string.ai_mind_rapport_hint)
            else -> formatMemoryBytes(entry.byteSize)
        },
        enabled = enabled,
        onClick = onSelect,
        trailing = {
            AnimatedVisibility(visible = selected) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_check),
                    contentDescription = null,
                    tint = AppColors.primary,
                )
            }
            if (entry.content.isNotEmpty()) AppIconButton(onClick = onDelete, enabled = enabled, material = false) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(AiImplRes.string.ai_memory_delete_action),
                    tint = AppColors.error,
                )
            }
        },
    )
}

/**
 * 记忆条目行浅色与深色预览：选中态与删除入口。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiMemoryScopeCardPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AppCard {
                AppListGroup {
                    item {
                        AiMemoryScopeCard(
                            entry = AiMemoryPreviewData.globalEntry,
                            selected = true,
                            onSelect = {},
                            onDelete = {},
                        )
                    }
                }
            }
        }
    }
}
