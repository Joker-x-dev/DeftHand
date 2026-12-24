package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.text.AppText

/**
 * 可展开区块。
 *
 * 标题行单独成卡，展开箭头翻转与子项高度 / 透明度动画由 COUI 可展开分组承担；展开内容直接落在
 * 页面背景上，卡片式输入框自带底色，不再卡片套卡片。
 *
 * @param collapsedTitleResId 收起状态的标题资源 ID
 * @param expandedTitleResId 展开状态的标题资源 ID
 * @param expanded 当前是否展开
 * @param onToggle 点击切换回调
 * @param enabled 是否允许切换展开状态
 * @param content 展开后的内容
 * @author Joker.X
 */
@Composable
fun RuleEditorCollapsibleCard(
    collapsedTitleResId: Int,
    expandedTitleResId: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppExpandableGroupHeader(
                title = stringResource(if (expanded) expandedTitleResId else collapsedTitleResId),
                expanded = expanded,
                onExpandedChange = { if (enabled) onToggle() },
                enabled = enabled,
                // 与列表行尾部图标保持同一语义色
                arrowColor = AppColors.onSurfaceContainerVariant,
            )
        }
        AppExpandableGroupContent(expanded = expanded) {
            AppColumn(
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
                content = content,
            )
        }
    }
}

/**
 * 可展开区块浅色 + 深色预览。
 *
 * 同一份内容覆盖收起与展开两种形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorCollapsibleCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorCollapsibleCard(
                collapsedTitleResId = android.R.string.ok,
                expandedTitleResId = android.R.string.cancel,
                expanded = false,
                onToggle = {},
            ) {
                AppText(text = "收起时不组合子项")
            }
            RuleEditorCollapsibleCard(
                collapsedTitleResId = android.R.string.ok,
                expandedTitleResId = android.R.string.cancel,
                expanded = true,
                onToggle = {},
            ) {
                AppText(text = "匹配有效时长")
                AppText(text = "匹配延迟")
            }
        }
    }
}
