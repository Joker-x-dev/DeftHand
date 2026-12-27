package com.joker.defthand.feature.demo.impl.view

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.button.CardPillActionButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupArrow
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppHorizontalDivider
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.MultiSelectionState
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.list.animatedListItem
import com.joker.defthand.core.ui.component.list.rememberMultiSelectionState
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppCategoryTextButton
import com.joker.defthand.core.ui.component.preference.AppCheckboxPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R.string as Label
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator

/**
 * 列表项结构组合示例。
 * @param batch 页面级批量管理状态
 */
internal fun LazyListScope.combinedRows(batch: BatchSelection) {
    guideListSection("with-icon", Label.list_guide_icon_switch) {
        item(key = "short") {
            IconSwitchRow(Label.list_guide_leading, Label.list_guide_sub, true)
        }
        item(key = "long") {
            IconSwitchRow(Label.list_guide_header, Label.list_guide_long_summary, false)
        }
    }
    animatedPageItem(key = "expandable") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) { ExpandableRows() }
    }
    animatedPageItem(key = "batch-management") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) { BatchRows(batch) }
    }
    animatedPageItem(key = "card-actions") {
        AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
            AppPreferenceCategory(title = stringResource(Label.list_guide_card_actions))
            CardActionsExample()
        }
    }
}

/**
 * 卡片底部操作行在分隔线下集中放置低频动作。
 * 编辑与分享放在左侧，更新与删除放在右侧，动作通过 Snackbar 反馈。
 */
@Composable
private fun CardActionsExample() {
    var subscribed by rememberSaveable { mutableStateOf(true) }
    AppCard {
        AppSwitchWithDividerPreference(
            title = stringResource(Label.list_guide_card_subscription),
            summary = stringResource(Label.list_guide_card_subscription_summary),
            checked = subscribed,
            onCheckedChange = { subscribed = it },
        )
        AppHorizontalDivider(modifier = Modifier.padding(horizontal = SpacePaddingLarge))
        AppRow(
            padding = SpacePaddingLarge,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AppRow(
                fillMaxWidth = false,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                    contentDescription = stringResource(Label.guide_edit),
                    onClick = DemoNavigator::toFormGuide,
                )
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_share),
                    contentDescription = stringResource(Label.list_guide_share),
                    onClick = { AppSnackbar.show(resId = Label.list_guide_share_done) },
                )
            }
            AppRow(
                fillMaxWidth = false,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                CardPillActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_cloud_upload),
                    text = stringResource(Label.list_guide_update),
                    onClick = { AppSnackbar.show(resId = Label.list_guide_update_done) },
                )
                CardActionButton(
                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                    contentDescription = stringResource(Label.list_guide_delete),
                    onClick = { AppSnackbar.show(resId = Label.list_guide_delete_done) },
                )
            }
        }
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
                ExpandableRow(
                    titleRes = Label.list_guide_line_one,
                    summaryRes = null,
                    initialExpanded = true,
                    checked = firstRow,
                    onCheckedChange = { firstRow = it },
                )
            }
            item(key = "secondRow") {
                ExpandableRow(
                    titleRes = Label.list_guide_line_two,
                    summaryRes = Label.list_guide_sub,
                    checked = secondRow,
                    onCheckedChange = { secondRow = it },
                )
            }
        }
    }
}

/**
 * 左侧展开行说明，右侧独立切换启用状态。
 * @param titleRes 标题资源
 * @param summaryRes 摘要资源，为空时仅展示单行标题
 * @param initialExpanded 默认是否展开
 * @param checked 是否启用
 * @param onCheckedChange 更新示例启用状态
 */
@Composable
private fun ExpandableRow(
    @StringRes titleRes: Int,
    @StringRes summaryRes: Int?,
    initialExpanded: Boolean = false,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initialExpanded) }
    val hint = stringResource(if (expanded) Label.list_guide_hide else Label.list_guide_show)
    AppSwitchWithDividerPreference(
        title = stringResource(titleRes),
        summary = summaryRes?.let { stringResource(it) },
        checked = checked,
        onCheckedChange = onCheckedChange,
        onClick = { expanded = !expanded },
        endActions = {
            AppExpandableGroupArrow(expanded, Modifier.semantics { contentDescription = hint })
        },
    )
    AppExpandableGroupContent(expanded) {
        AppText(
            text = stringResource(
                if (summaryRes == null) Label.list_guide_expand_summary
                else Label.list_guide_expand_long_summary,
            ),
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
        containerTransform = true,
        onClick = DemoNavigator::toFormGuide,
    )
}

/** 批量管理按条目标识操作，标题和顺序不随选择状态改变。 */
private val batchItems = listOf(Label.list_guide_first, Label.list_guide_second, Label.list_guide_third)

/**
 * 在页面层保留选择，避免列表项离开组合时丢失勾选。
 * @return 批量管理状态
 */
@Composable
internal fun rememberBatchSelection(): BatchSelection {
    val selection = rememberMultiSelectionState<Int>()
    val removed = rememberSaveable { mutableStateOf(listOf<Int>()) }
    return remember(selection, removed) { BatchSelection(batchItems, selection, removed) }
}

/**
 * 仅在普通与多选两种模式之间淡入淡出。保留退出内容的选中快照，避免闪现零项标题。
 * @param batch 当前批量状态
 * @param content 当前模式的标题或列表行
 */
@Composable
private fun BatchModeTransition(batch: BatchSelection, content: @Composable (Set<Int>) -> Unit) {
    AnimatedContent(
        targetState = batch.selected,
        contentKey = { it.isNotEmpty() },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "batch-mode",
    ) { selected ->
        // 退出层只参与绘制，避免读屏重复朗读两套操作。
        val current = selected.isNotEmpty() == batch.selecting
        Box(modifier = if (current) Modifier else Modifier.clearAndSetSemantics { }) {
            content(selected)
        }
    }
}

/**
 * 长按进入选择模式，标题和行使用同一模式键，移除和恢复仍由行显隐动画负责。
 * @param batch 当前批量管理状态
 */
@Composable
private fun BatchRows(batch: BatchSelection) {
    val visible = batch.visible
    BatchModeTransition(batch) { selected ->
        val selecting = selected.isNotEmpty()
        val heading = if (selecting) stringResource(Label.list_guide_choose, selected.size)
        else stringResource(Label.list_guide_section_multi)
        AppPreferenceCategory(title = heading) {
            if (selecting) {
                AppCategoryTextButton(stringResource(Label.list_guide_exit), onClick = batch::clear)
                if (selected.size < visible.size) {
                    AppCategoryTextButton(stringResource(Label.list_guide_select_all)) {
                        if (batch.selecting) batch.selectAll()
                    }
                }
                AppCategoryTextButton(stringResource(Label.list_guide_remove), color = AppColors.error, onClick = batch::remove)
            } else {
                if (visible.isNotEmpty()) {
                    AppCategoryTextButton(stringResource(Label.list_guide_select_all)) {
                        if (!batch.selecting) batch.selectAll()
                    }
                }
                if (batch.canRestore) {
                    AppCategoryTextButton(stringResource(Label.list_guide_restore)) {
                        if (!batch.selecting) batch.restore()
                    }
                }
            }
        }
    }
    AppCard {
        AppListGroup {
            animatedListItem("empty", visible.isEmpty()) {
                AppBasicComponent(title = stringResource(Label.list_guide_empty))
            }
            batchItems.forEach { id ->
                animatedListItem(id, id in visible) { BatchRow(batch, id) }
            }
        }
    }
}

/**
 * 模式切换时保持展开状态，退出中的行拒绝新的选择、展开与跳转。
 * @param batch 批量管理状态
 * @param id 行标题资源及稳定键
 */
@Composable
private fun BatchRow(batch: BatchSelection, @StringRes id: Int) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(id)
    val summary = if (expanded) stringResource(Label.list_guide_sub) else null
    if (id !in batch.visible) {
        AppBasicComponent(title = title, summary = summary)
        return
    }
    BatchModeTransition(batch) { selected ->
        if (selected.isNotEmpty()) {
            AppCheckboxPreference(
                title = title,
                summary = summary,
                checked = id in selected,
                onCheckedChange = { checked -> if (batch.selecting) batch.check(id, checked) },
            )
        } else {
            AppActionWithDividerPreference(
                title = title,
                summary = summary,
                onClick = { if (batch.canOpen(id)) expanded = !expanded },
                onLongClick = { if (batch.canOpen(id)) batch.check(id, true) },
                trailing = {
                    AppIconButton(
                        painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                        contentDescription = stringResource(Label.guide_edit),
                        onClick = { if (batch.canOpen(id)) DemoNavigator.toFormGuide() },
                        material = false,
                    )
                },
            )
        }
    }
}

/** 窄屏下批量操作、已选和未选列表项。 */
@Preview(locale = "zh-rCN", widthDp = 320, heightDp = 235, showBackground = true)
@Preview(name = "大字号", locale = "zh-rCN", widthDp = 320, heightDp = 300, fontScale = 1.3f, showBackground = true)
@Preview(name = "English", locale = "en", widthDp = 320, heightDp = 235, showBackground = true)
@Composable
private fun BatchRowsPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
        ) {
            // 预览首帧直接展示稳定的多选布局。
            val batch = remember {
                BatchSelection(batchItems, MultiSelectionState(), mutableStateOf(emptyList())).apply {
                    check(batchItems.first(), true)
                }
            }
            BatchRows(batch)
        }
    }
}
