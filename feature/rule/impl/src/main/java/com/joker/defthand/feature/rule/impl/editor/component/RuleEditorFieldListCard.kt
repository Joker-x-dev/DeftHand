package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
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
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.ui.component.tag.AppTag
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 字段的「可添加内容列表」卡片。
 *
 * 一张卡片分三段：**字段头**（字段名 + 说明）→ **条目区** → **添加区**。字段名属于这张卡片而不是
 * 页面级小标题；添加行用主题色 + 加号，与普通设置行区分开，让人一眼看出「这里能加一条」。
 * 行间分隔线由 COUI 列表分组按行位置绘制，起点与标题对齐，不再手工插线。
 *
 * 条目数量多到需要懒加载时不要用本组件，改为「字段头 + 逐条独立条目」的形式（见应用例外列表）。
 *
 * @param fieldTitleResId 字段名资源 ID
 * @param itemCount 条目数量
 * @param onAdd 新增回调
 * @param fieldSummaryResId 字段说明资源 ID，为空时不展示
 * @param emptyTextResId 空态文案资源 ID
 * @param emptyText 自定义空态文案，非空时优先于 [emptyTextResId]
 * @param addTextResId 添加行文案资源 ID
 * @param footer 添加行之后的补充动作，为空时不展示
 * @param rowContent 条目内容，参数为下标
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldListCard(
    fieldTitleResId: Int,
    itemCount: Int,
    onAdd: () -> Unit,
    fieldSummaryResId: Int? = null,
    emptyTextResId: Int = RuleRes.string.rule_editor_list_empty,
    emptyText: String? = null,
    addTextResId: Int = RuleRes.string.rule_editor_list_add,
    footer: (@Composable () -> Unit)? = null,
    rowContent: @Composable (index: Int) -> Unit,
) {
    // 卡片内条目增减由 animateContentSize 过渡，不叠加展开分组动画
    AppCard(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        AppListGroup {
            item(key = "field-header") {
                RuleEditorFieldHeader(
                    fieldTitleResId = fieldTitleResId,
                    fieldSummaryResId = fieldSummaryResId,
                )
            }
            if (itemCount == 0) {
                item(key = "field-empty") {
                    // 空态直接说明「当前是什么状态」，比只写「暂无内容」有用
                    AppBasicComponent(
                        title = emptyText ?: stringResource(emptyTextResId),
                        titleColor = AppColors.onSurfaceContainerVariant,
                    )
                }
            } else {
                repeat(itemCount) { index ->
                    item(key = "field-row-$index") { rowContent(index) }
                }
            }
            item(key = "field-add") {
                RuleEditorFieldAddRow(textResId = addTextResId, onAdd = onAdd)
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
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldHeader(
    fieldTitleResId: Int,
    fieldSummaryResId: Int? = null,
) {
    AppBasicComponent(
        title = stringResource(fieldTitleResId),
        summary = fieldSummaryResId?.let { summaryResId -> stringResource(summaryResId) },
    )
}

/**
 * 字段的添加行。
 *
 * 主题色文字 + 加号图标，整行可点。
 *
 * @param textResId 文案资源 ID
 * @param onAdd 点击回调
 * @author Joker.X
 */
@Composable
fun RuleEditorFieldAddRow(
    textResId: Int,
    onAdd: () -> Unit,
) {
    AppArrowPreference(
        title = stringResource(textResId),
        titleColor = AppColors.primary,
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
 *
 * @param title 主文本
 * @param actions 右侧动作区
 * @param summary 副标题，用于补充说明（例如包名）
 * @param index 序号，为空时不展示序号标签
 * @param leading 前置图标槽，与序号互斥使用
 * @param valid 合法性标记，为空时不展示标签
 * @param invalidTextResId 非法状态文案资源 ID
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
) {
    // 右侧动作是独立操作，与左侧行文之间由 COUI 同规格竖分隔线隔开；行左不可点时不传 onClick。
    AppActionWithDividerPreference(
        title = title,
        titleColor = AppColors.onSurfaceContainer,
        summary = summary,
        startAction = when {
            leading != null -> leading

            index != null -> {
                { RuleEditorFieldIndex(index = index) }
            }

            else -> null
        },
        trailing = {
            AppRow(
                fillMaxWidth = false,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
            ) {
                actions()
            }
        },
        bottomAction = if (valid == false) {
            {
                AppTag(
                    text = stringResource(invalidTextResId),
                    containerColor = AppColors.warningContainer,
                    contentColor = AppColors.onWarningContainer,
                )
            }
        } else {
            null
        },
    )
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
    // Card 使用 colors 自定义视觉，保留 COUI Card 以保持现有观感。
    Card(
        cornerRadius = RadiusSmall,
        insideMargin = PaddingValues(
            horizontal = SpaceVerticalXSmall,
            vertical = SpaceVerticalXSmall,
        ),
        colors = CardDefaults.defaultColors(color = AppColors.secondaryContainer),
    ) {
        AppText(
            text = "#${index + 1}",
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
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
