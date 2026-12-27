package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 编辑模式中的规则组条目。
 *
 * 行点击进入规则组编辑页；启用与关闭属于运行期状态，统一在订阅详情页操作，
 * 因此这里只提供编辑、复制与删除入口。
 *
 * @param row 规则组条目
 * @param onDelete 删除规则组回调
 * @param onOpen 进入规则组编辑回调；为空时行不可点击
 * @param onDuplicate 复制规则组回调；为空时不展示复制入口
 * @param enabled 是否可用；禁用时整行与动作均不可点击
 * @author Joker.X
 */
@Composable
fun RuleEditorGroupCard(
    row: RuleEditorGroupRow,
    onDelete: () -> Unit,
    onOpen: (() -> Unit)? = null,
    onDuplicate: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    // 摘要由「规则条数」与「说明」拼成，两者都为空时保留条数以免行内出现空白。
    val ruleCountText = stringResource(RuleRes.string.rule_editor_group_rules, row.ruleCount)
    val summary = listOfNotNull(ruleCountText, row.desc?.takeIf { it.isNotBlank() })
        .joinToString(separator = " · ")

    RuleEditorEntryCard(
        title = row.name,
        summary = summary,
        bottomAction = if (row.valid) {
            null
        } else {
            {
                // 选择器非法只做提示，不阻断保存：落盘内容不会因此改变。
                AppTag(
                    text = stringResource(RuleRes.string.rule_editor_group_invalid),
                    containerColor = AppColors.warningContainer,
                    contentColor = AppColors.onWarningContainer,
                )
            }
        },
        containerTransform = true,
        onClick = onOpen,
        enabled = enabled,
        actions = {
            if (onDuplicate != null) {
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_copy),
                    contentDescription = stringResource(RuleRes.string.rule_editor_group_copy),
                    onClick = onDuplicate,
                    enabled = enabled,
                )
            }
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(RuleRes.string.rule_editor_group_delete),
                onClick = onDelete,
                enabled = enabled,
            )
        },
    )
}

/**
 * 规则组条目浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorGroupCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            RuleEditorGroupCard(
                row = RuleEditorGroupRow(
                    scope = RuleGroupScope.App,
                    appId = "tv.danmaku.bili",
                    groupKey = 10,
                    name = "分段广告-首页推荐视频卡片广告",
                    desc = "点击右上角关闭",
                    ruleCount = 2,
                    valid = true,
                ),
                onDelete = {},
                onOpen = {},
            )
            RuleEditorGroupCard(
                row = RuleEditorGroupRow(
                    scope = RuleGroupScope.Global,
                    appId = null,
                    groupKey = 0,
                    name = "开屏广告-全局关闭应用的开屏广告",
                    desc = null,
                    ruleCount = 1,
                    valid = false,
                ),
                onDelete = {},
                onOpen = {},
            )
        }
    }
}
