package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall as SpaceHorizontalSmallValue
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 字段的「可添加内容列表」卡片。
 *
 * 一张卡片分两段：**字段头**（字段名 + 说明）→ **条目区或空态**。空态使用统一缺省页并只保留
 * 一个新增操作；非空时条目区末尾保留一个主题色添加行。字段名属于这张卡片而不是页面级小标题。
 * 行间分隔线由 COUI 列表分组按行位置绘制，起点与标题对齐，不再手工插线。
 *
 * 条目数量多到需要懒加载时不要用本组件，改为「字段头 + 逐条独立条目」的形式（见应用例外列表）。
 *
 * @param fieldTitleResId 字段名资源 ID
 * @param itemCount 条目数量
 * @param onAdd 新增回调
 * @param fieldSummaryResId 字段说明资源 ID，为空时不展示
 * @param fieldSummary 动态字段说明，非空时优先于 [fieldSummaryResId]
 * @param headerEndWidget 字段头右侧内容槽，用于展示校验提醒
 * @param emptyTextResId 空态文案资源 ID
 * @param addTextResId 添加行文案资源 ID
 * @param footer 添加行之后的补充动作，为空时不展示
 * @param enabled 是否允许新增与编辑
 * @param rowContent 条目内容，参数为下标
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldListCard(
    fieldTitleResId: Int,
    itemCount: Int,
    onAdd: () -> Unit,
    fieldSummaryResId: Int? = null,
    fieldSummary: String? = null,
    headerEndWidget: (@Composable RowScope.() -> Unit)? = null,
    emptyTextResId: Int = RuleRes.string.rule_editor_list_empty,
    addTextResId: Int = RuleRes.string.rule_editor_list_add,
    footer: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    rowContent: @Composable (index: Int) -> Unit,
) {
    // 卡片内条目增减由 animateContentSize 过渡，不叠加展开分组动画
    AppCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        AppListGroup {
            item(key = "field-header") {
                RuleEditorFieldHeader(
                    fieldTitleResId = fieldTitleResId,
                    fieldSummaryResId = fieldSummaryResId,
                    fieldSummary = fieldSummary,
                    endWidget = headerEndWidget,
                )
            }
            if (itemCount == 0) {
                item(key = "field-empty") {
                    // 空态使用统一缺省页并只保留一个新增操作，避免空态卡与独立添加卡重复
                    EmptyData(
                        modifier = Modifier.fillMaxWidth().height(EmptyCardHeight),
                        message = emptyTextResId,
                        subtitle = null,
                        retryButtonText = addTextResId,
                        onRetryClick = if (enabled) onAdd else null,
                    )
                }
            } else {
                repeat(itemCount) { index ->
                    item(key = "field-row-$index") { rowContent(index) }
                }
                item(key = "field-add") {
                    RuleEditorFieldAddRow(textResId = addTextResId, onAdd = onAdd, enabled = enabled)
                }
            }
            if (footer != null) {
                item(key = "field-footer") { footer() }
            }
        }
    }
}

/**
 * 选择器条目卡片。
 *
 * 每个选择器独立成卡：标题行右侧放编辑与删除动作，正文独占整行宽度展示等宽选择器，
 * 长选择器不会被行尾动作挤压，也避免列表分组内出现多条分隔线。
 *
 * @param index 序号，从 0 开始
 * @param selector 选择器文本
 * @param actions 标题行右侧动作区
 * @param valid 合法性标记，为空时不展示非法标签
 * @param onClick 标题行点击回调，为空时标题行不可点击
 * @author Joker.X
 */
@Composable
fun RuleEditorSelectorCard(
    index: Int,
    selector: String,
    actions: @Composable () -> Unit,
    valid: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    AppCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        AppActionWithDividerPreference(
            title = stringResource(RuleRes.string.rule_editor_rule_selector_item, index + 1),
            titleColor = AppColors.onSurfaceContainer,
            onClick = onClick,
            trailing = {
                AppRow(
                    fillMaxWidth = false,
                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                ) {
                    actions()
                }
            },
        )
        AppColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SpacePaddingLarge,
                    end = SpacePaddingLarge,
                    bottom = SpaceVerticalMedium,
                ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            if (valid == false) {
                AppTag(
                    text = stringResource(RuleRes.string.rule_editor_rule_selector_invalid),
                    containerColor = AppColors.warningContainer,
                    contentColor = AppColors.onWarningContainer,
                )
            }
            AppText(
                text = selector,
                style = AppTextStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                color = AppColors.onSurfaceContainerVariant,
            )
        }
    }
}

/**
 * 字段头行。
 *
 * 字段名 + 说明放在卡片首行，与页面级区块标题区分层级；列表需要懒加载时单独作为一条列表项使用。
 *
 * @param fieldTitleResId 字段名资源 ID
 * @param fieldSummaryResId 字段说明资源 ID，为空时不展示
 * @param fieldSummary 动态字段说明，非空时优先于 [fieldSummaryResId]
 * @param endWidget 右侧内容槽，用于展示校验提醒
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldHeader(
    fieldTitleResId: Int,
    fieldSummaryResId: Int? = null,
    fieldSummary: String? = null,
    endWidget: (@Composable RowScope.() -> Unit)? = null,
) {
    AppBasicComponent(
        title = stringResource(fieldTitleResId),
        summary = fieldSummary ?: fieldSummaryResId?.let { summaryResId -> stringResource(summaryResId) },
        endActions = endWidget,
    )
}

/**
 * 字段的添加行。
 *
 * 主题色文字 + 加号图标，整行可点。
 *
 * @param textResId 文案资源 ID
 * @param onAdd 点击回调
 * @param enabled 是否允许点击
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldAddRow(
    textResId: Int,
    onAdd: () -> Unit,
    enabled: Boolean = true,
) {
    AppArrowPreference(
        title = stringResource(textResId),
        titleColor = AppColors.primary,
        enabled = enabled,
        startAction = {
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                contentDescription = null,
                tint = AppColors.primary,
            )
        },
        onClick = onAdd,
    )
}

/**
 * 字段条目行。
 *
 * 字段型列表的条目结构统一为：可选序号 / 前置图标 → 主文本 → 状态标签 → 动作区。
 * 整行可点击进入编辑时，动作区放在标题下方并右对齐，让长文本独占整行宽度；
 * 仅展示型条目把动作直接放在行尾。
 *
 * @param title 主文本
 * @param actions 右侧动作区
 * @param summary 副标题，用于补充说明（例如包名）
 * @param index 序号，为空时不展示序号标签
 * @param leading 前置图标槽，与序号互斥使用
 * @param valid 合法性标记，为空时不展示标签
 * @param invalidTextResId 非法状态文案资源 ID
 * @param onClick 整行点击回调，为空时行左侧不可点击
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldRow(
    title: String,
    actions: @Composable () -> Unit,
    summary: String? = null,
    index: Int? = null,
    leading: (@Composable () -> Unit)? = null,
    valid: Boolean? = null,
    invalidTextResId: Int = RuleRes.string.rule_editor_rule_selector_invalid,
    onClick: (() -> Unit)? = null,
) {
    val startAction: (@Composable () -> Unit)? = when {
        leading != null -> leading

        index != null -> {
            { RuleEditorFieldIndex(index = index) }
        }

        else -> null
    }
    val bottomAction: (@Composable () -> Unit)? = if (valid == false) {
        {
            AppTag(
                text = stringResource(invalidTextResId),
                containerColor = AppColors.warningContainer,
                contentColor = AppColors.onWarningContainer,
            )
        }
    } else {
        null
    }
    val trailingActions: @Composable () -> Unit = {
        AppRow(
            fillMaxWidth = false,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
        ) {
            actions()
        }
    }
    if (onClick != null) {
        // 整行可点击时动作区下移到标题下方，避免长选择器文本被右侧动作挤压
        AppBasicComponent(
            title = title,
            titleColor = AppColors.onSurfaceContainer,
            summary = summary,
            startAction = startAction,
            bottomAction = {
                AppColumn(
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    bottomAction?.invoke()
                    AppRow(
                        fillMaxWidth = true,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        actions()
                    }
                }
            },
            onClick = onClick,
        )
    } else {
        // 行左侧不可点击时不绘制竖分隔线，右侧动作直接作为行尾内容
        AppBasicComponent(
            title = title,
            titleColor = AppColors.onSurfaceContainer,
            summary = summary,
            startAction = startAction,
            endActions = {
                AppRow(
                    fillMaxWidth = false,
                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                ) {
                    actions()
                }
            },
            bottomAction = bottomAction,
        )
    }
}

/**
 * 条目序号标签。
 *
 * 用 8dp 圆角小容器承载编号，让「第几条」一眼可见。
 *
 * @param index 序号，从 0 开始
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldIndex(index: Int) {
    AppTag(
        text = "#${index + 1}",
        containerColor = AppColors.secondaryContainer,
        contentColor = AppColors.onSurfaceContainerVariant,
    )
}

/**
 * 字段列表卡片浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorSelectorCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            AppPreferenceCategory(
                title = stringResource(RuleRes.string.rule_editor_rule_section_selectors),
                endWidget = {
                    AppInfoTooltip(
                        text = stringResource(RuleRes.string.rule_editor_selector_hint),
                        compact = true,
                    )
                    AppCategoryTextButton(
                        text = stringResource(RuleRes.string.rule_editor_rule_selector_add),
                        color = AppColors.primary,
                        onClick = {},
                    )
                },
            )
            repeat(2) { index ->
                RuleEditorSelectorCard(
                    selector = if (index == 0) {
                        "@[vid=\"iv_close\"] - [vid=\"rl_ad\"][visibleToUser=true]"
                    } else {
                        "[text=\"未闭合\""
                    },
                    index = index,
                    valid = index == 0,
                    onClick = {},
                    actions = {
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                            contentDescription = stringResource(RuleRes.string.rule_editor_rule_selector_edit),
                            onClick = {},
                        )
                        CardActionButton(
                            icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                            contentDescription = stringResource(RuleRes.string.rule_editor_list_item_delete),
                            onClick = {},
                        )
                    },
                )
            }
        }
    }
}
