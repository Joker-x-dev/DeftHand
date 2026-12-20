package com.joker.defthand.core.ui.component.expandable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.ExpandableGroupArrow
import io.github.suqi8.coui.kmp.basic.ExpandableGroupContent
import io.github.suqi8.coui.kmp.basic.ExpandableGroupDefaults
import io.github.suqi8.coui.kmp.basic.ExpandableGroupHeader

/**
 * 应用统一可展开分组标题行。
 *
 * 行布局、展开箭头绘制、180° 翻转动画与展开 / 收起无障碍语义全部由 COUI [ExpandableGroupHeader]
 * 负责；封装层不替换标题字号、行高与内边距。箭头颜色默认取 COUI 的 labelSecondary，调用方
 * 可传入项目语义色覆盖启用态颜色。
 *
 * @param title 分组标题
 * @param expanded 当前是否展开
 * @param onExpandedChange 点击标题时以期望的展开状态回调
 * @param modifier 修饰符
 * @param summary 标题摘要，为空时不展示
 * @param enabled 标题是否可点击
 * @param arrowColor 展开箭头颜色，默认取 COUI 的 labelSecondary
 * @author Joker.X
 */
@Composable
fun AppExpandableGroupHeader(
    title: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    arrowColor: Color = ExpandableGroupDefaults.arrowColor(),
) {
    ExpandableGroupHeader(
        title = title,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        arrowColor = arrowColor,
    )
}

/**
 * 自定义分组标题的展开指示器，沿用 COUI 标题行的默认尺寸、颜色与旋转动画。
 * @param expanded 分组是否展开
 * @param modifier 箭头修饰符
 */
@Composable
fun AppExpandableGroupArrow(expanded: Boolean, modifier: Modifier = Modifier) {
    ExpandableGroupArrow(expanded = expanded, modifier = modifier)
}

/**
 * 应用统一可展开分组内容。
 *
 * 子项高度与透明度动画、收起后不再组合子项的规则由 COUI [ExpandableGroupContent] 负责；
 * 封装层不添加内边距，内容留白由调用方按所在卡片决定。
 *
 * 开关联动区块没有可点击的标题行，单独使用本组件承载展开 / 收起动画，与
 * [AppExpandableGroupHeader] 共用同一套 COUI 时长与缓动。两种用法都要求组件常驻组合、
 * 只切换 `expanded`，否则首次出现不会产生展开动画。
 *
 * @param expanded 当前是否展开
 * @param modifier 修饰符
 * @param content 分组内容
 * @author Joker.X
 */
@Composable
fun AppExpandableGroupContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExpandableGroupContent(
        expanded = expanded,
        modifier = modifier,
        content = content,
    )
}

/**
 * 可展开分组浅色 + 深色预览。
 *
 * 同一份内容覆盖展开与收起两种形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppExpandableGroupPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppExpandableGroupHeader(
                    title = "收起高级参数",
                    expanded = true,
                    onExpandedChange = {},
                    summary = "超时、次数与匹配范围",
                )
                AppExpandableGroupContent(expanded = true) {
                    AppText(text = "匹配有效时长")
                    AppText(text = "匹配延迟")
                }
            }
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppExpandableGroupHeader(
                    title = "展开高级参数",
                    expanded = false,
                    onExpandedChange = {},
                )
                AppExpandableGroupContent(expanded = false) {
                    AppText(text = "折叠时不组合子项")
                }
            }
        }
    }
}

/** 独立展开指示器的两种状态。 */
@ComponentPreviewLightAndDark
@Composable
private fun AppExpandableGroupArrowPreview() {
    AppTheme {
        AppColumn {
            AppExpandableGroupArrow(expanded = false)
            AppExpandableGroupArrow(expanded = true)
        }
    }
}
