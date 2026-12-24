package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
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
 * 字段型列表的条目结构统一为：可选序号 / 前置图标 → 主文本（等宽，超长省略）→ 状态标签 → 右侧动作。
 * 仅当整行可点击进入编辑时才绘制动作前的竖分隔线，否则右侧动作直接对齐行尾。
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
        // 整行可点击时使用带竖分隔线的动作行，区分行主操作与右侧独立动作
        AppActionWithDividerPreference(
            title = title,
            titleColor = AppColors.onSurfaceContainer,
            summary = summary,
            startAction = startAction,
            trailing = trailingActions,
            bottomAction = bottomAction,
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
private fun RuleEditorFieldListCardPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpacePaddingMedium,
        ) {
            RuleEditorFieldListCard(
                fieldTitleResId = RuleRes.string.rule_editor_rule_section_selectors,
                fieldSummaryResId = RuleRes.string.rule_editor_selector_hint,
                itemCount = 2,
                onAdd = {},
            ) { index ->
                RuleEditorFieldRow(
                    title = if (index == 0) {
                        "@[vid=\"iv_close\"] - [vid=\"rl_ad\"][visibleToUser=true]"
                    } else {
                        "[text=\"未闭合\""
                    },
                    index = index,
                    valid = index == 0,
                    actions = {},
                )
            }
        }
    }
}
