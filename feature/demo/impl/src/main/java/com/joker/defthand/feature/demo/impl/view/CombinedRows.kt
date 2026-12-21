package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupArrow
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppCheckboxPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R.string as Label
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator

/** 列表项结构组合示例，状态仅在页面内生效。 */
internal fun LazyListScope.combinedRows() {
    item(key = "with-icon-title") { SectionHeading(Label.list_guide_icon_switch) }
    item(key = "with-icon") {
        AppCard {
            AppListGroup {
                item(key = "short") {
                    IconSwitchRow(Label.list_guide_leading, Label.list_guide_sub, true)
                }
                item(key = "long") {
                    IconSwitchRow(Label.list_guide_header, Label.list_guide_long_summary, false)
                }
            }
        }
    }
    item(key = "expandable") {
        AppColumn { ExpandableRows() }
    }
    item(key = "batch-management") {
        AppColumn { BatchRows() }
    }
}

/** 根据两行开关的状态计算启用数和批量动作。 */
@Composable
private fun ExpandableRows() {
    var firstRow by rememberSaveable { mutableStateOf(true) }
    var secondRow by rememberSaveable { mutableStateOf(false) }
    val count = listOf(firstRow, secondRow).count { it }
    AppPreferenceCategory(title = stringResource(Label.list_guide_tools_count, count)) {
        AppCategoryTextButton(stringResource(if (count == 2) Label.list_guide_off else Label.list_guide_all)) {
            firstRow = count != 2
            secondRow = count != 2
        }
    }
    AppCard {
        AppListGroup {
            item(key = "firstRow") {
                ExpandableRow(true, firstRow) { firstRow = it }
            }
            item(key = "secondRow") {
                ExpandableRow(false, secondRow) { secondRow = it }
            }
        }
    }
}

/**
 * 左侧展开行说明，右侧独立切换启用状态。
 * @param readOnly 是否只读
 * @param checked 是否启用
 * @param onChange 更新示例启用状态
 */
@Composable
private fun ExpandableRow(readOnly: Boolean, checked: Boolean, onChange: (Boolean) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(readOnly) }
    val hint = stringResource(if (expanded) Label.list_guide_hide else Label.list_guide_show)
    AppSwitchWithDividerPreference(
        title = stringResource(if (readOnly) Label.list_guide_line_one else Label.list_guide_line_two),
        checked = checked,
        onCheckedChange = onChange,
        onClick = { expanded = !expanded },
        endActions = {
            AppExpandableGroupArrow(expanded, Modifier.semantics { contentDescription = hint })
        },
        bottomAction = {
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                AppTag(
                    text = stringResource(if (readOnly) Label.guide_readonly else Label.list_guide_editable),
                    tone = if (readOnly) AppTagTone.NEUTRAL else AppTagTone.WARNING,
                )
                AppText(
                    text = stringResource(if (readOnly) Label.list_guide_sub else Label.list_guide_long_summary),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
    AppExpandableGroupContent(expanded) {
        AppText(
            text = stringResource(Label.list_guide_expand_summary),
            level = AppTextLevel.SECONDARY,
            modifier = Modifier.padding(
                start = SpaceHorizontalLarge,
                end = SpaceHorizontalLarge,
                bottom = SpaceVerticalMedium,
            ),
        )
    }
}

/**
 * 标题与摘要共享编辑入口，开关只影响当前双行列表项。
 * @param title 标题资源
 * @param subtitle 摘要资源
 * @param initial 默认启用状态
 */
@Composable
private fun IconSwitchRow(title: Int, subtitle: Int, initial: Boolean) {
    var enabled by rememberSaveable { mutableStateOf(initial) }
    AppSwitchWithDividerPreference(
        title = stringResource(title),
        summary = stringResource(subtitle),
        startAction = { AppPreferenceIcon(CoreRes.drawable.ic_tabler_calendar) },
        checked = enabled,
        onCheckedChange = { enabled = it },
        onClick = DemoNavigator::toFormGuide,
    )
}

/** 批量管理按条目标识操作，标题和顺序不随选择状态改变。 */
private val batchItems = listOf(Label.list_guide_first, Label.list_guide_second, Label.list_guide_third)

/**
 * 长按进入选择模式，复选框只决定本次批量移除的目标。
 * @param initialSelection 首次展示时选中的行
 */
@Composable
private fun BatchRows(initialSelection: List<Int> = emptyList()) {
    var selected by rememberSaveable { mutableStateOf(initialSelection) }
    var removed by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val visible = batchItems.filterNot { it in removed }
    val selecting = selected.isNotEmpty()
    val heading = if (selecting) stringResource(Label.list_guide_choose, selected.size)
    else stringResource(Label.list_guide_section_multi)
    AppPreferenceCategory(title = heading) {
        if (selecting) {
            AppCategoryTextButton(stringResource(Label.list_guide_exit)) { selected = emptyList() }
            AppCategoryTextButton(stringResource(Label.list_guide_remove), color = AppColors.error) {
                removed = removed + selected
                selected = emptyList()
            }
        } else {
            val action = if (removed.isEmpty()) Label.list_guide_select_all else Label.list_guide_restore
            AppCategoryTextButton(stringResource(action)) {
                if (removed.isEmpty()) selected = visible else removed = emptyList()
            }
        }
    }
    AppCard {
        AppListGroup {
            animatedListItem("empty", visible.isEmpty()) {
                AppBasicComponent(title = stringResource(Label.list_guide_empty))
            }
            batchItems.forEach { id ->
                animatedListItem(id, id in visible) {
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    val title = stringResource(id)
                    val summary = if (expanded) stringResource(Label.list_guide_sub) else null
                    if (selecting) {
                        AppCheckboxPreference(
                            title = title,
                            summary = summary,
                            checked = id in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + id else selected - id
                            },
                        )
                    } else {
                        AppActionWithDividerPreference(
                            title = title,
                            summary = summary,
                            onClick = { expanded = !expanded },
                            onLongClick = { selected = listOf(id) },
                            trailing = {
                                AppIconButton(
                                    painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                    contentDescription = stringResource(Label.guide_edit),
                                    onClick = DemoNavigator::toFormGuide,
                                    material = false,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 窄屏下批量操作、已选和未选列表项。 */
@Preview(locale = "zh-rCN", widthDp = 320, heightDp = 235, showBackground = true)
@Composable
private fun BatchRowsPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
        ) {
            BatchRows(initialSelection = batchItems.take(2))
        }
    }
}
