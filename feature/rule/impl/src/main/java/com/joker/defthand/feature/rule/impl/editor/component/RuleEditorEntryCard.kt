package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference

/**
 * 编辑模式列表条目卡片。
 *
 * 编辑模式里各层级的条目（应用 / 规则组 / 规则类别）信息结构一致：前置图标 + 标题 + 摘要 + 右侧动作。
 * 左侧整行可点进入对应层级，右侧动作由竖分隔线隔开、各自独立响应；左侧不可点击时不画分隔线。
 * 统一由本组件渲染，避免同类条目在不同页面出现「有的有图标、有的没有」的不一致。
 *
 * 每个条目独立成卡并作为列表的独立条目参与懒加载：早期把同一应用下的规则组或整份应用清单
 * 塞进同一张卡片，会让列表一次性组合全部条目，应用数量多时直接卡住页面。
 *
 * @param title 条目标题
 * @param summary 条目摘要
 * @param containerTransform 正文进入子页面时启用展开，编辑弹层保持关闭
 * @param onClick 整行点击回调；为空时行不可点击
 * @param leadingIcon 前置图标；为空时不展示图标
 * @param bottomAction 标题下方的附加内容，用于展示状态标记
 * @param actions 右侧动作区，为空时不画分隔线、只保留左侧点击
 * @param enabled 是否可用；禁用时整行与右侧动作均不可点击
 * @author Joker.X
 */
@Composable
fun RuleEditorEntryCard(
    title: String,
    summary: String,
    onClick: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    enabled: Boolean = true,
    containerTransform: Boolean = false,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        when {
            // 左侧整行可点且存在右侧动作：竖分隔线区分整行点击与独立动作
            actions != null && onClick != null -> {
                AppActionWithDividerPreference(
                    title = title,
                    summary = summary,
                    containerTransform = containerTransform,
                    onClick = onClick,
                    startAction = leadingIcon,
                    trailing = {
                        // Miuix 的动作区本身没有间距，统一补上条目动作之间的间隔
                        AppRow(
                            fillMaxWidth = false,
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                        ) {
                            actions()
                        }
                    },
                    bottomAction = bottomAction,
                    enabled = enabled,
                )
            }
            // 左侧不可点击：右侧动作直接放在行尾，不画竖分隔线
            actions != null -> {
                AppBasicComponent(
                    title = title,
                    summary = summary,
                    startAction = leadingIcon,
                    endActions = actions,
                    bottomAction = bottomAction,
                    enabled = enabled,
                )
            }
            else -> {
                AppBasicComponent(
                    title = title,
                    summary = summary,
                    startAction = leadingIcon,
                    bottomAction = bottomAction,
                    containerTransform = containerTransform,
                    onClick = onClick,
                    enabled = enabled,
                )
            }
        }
    }
}

/**
 * 列表条目卡片浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorEntryCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            RuleEditorEntryCard(
                title = "分段广告-首页推荐视频卡片广告",
                summary = "2 条规则 · 点击右上角关闭",
                onClick = {},
                actions = {
                    CardActionButton(
                        icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                        contentDescription = null,
                        onClick = {},
                    )
                },
            )
            RuleEditorEntryCard(
                title = "com.dubox.drive",
                summary = "3 个规则组",
            )
        }
    }
}
