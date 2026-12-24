package com.joker.defthand.feature.rule.impl.editor.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormRow
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.rule.api.model.DEFAULT_HORIZONTAL_PERCENT
import com.joker.defthand.feature.rule.api.model.DEFAULT_VERTICAL_PERCENT
import com.joker.defthand.feature.rule.api.model.PositionDraft
import com.joker.defthand.feature.rule.api.model.RuleDraft
import com.joker.defthand.feature.rule.api.model.RuleEditorOptions
import com.joker.defthand.feature.rule.api.model.SwipeDraft
import com.joker.defthand.feature.rule.api.model.formatPercent
import com.joker.defthand.feature.rule.api.model.horizontalPercent
import com.joker.defthand.feature.rule.api.model.verticalPercent
import com.joker.defthand.feature.rule.api.model.withAbsolutePercent
import com.joker.defthand.feature.rule.api.model.withPercent
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 滑动时长的缺省毫秒数，与滑动动作的默认参数一致。 */
private const val DEFAULT_SWIPE_DURATION_MILLIS = 300

/**
 * 执行动作选择卡。
 *
 * 未声明动作在 gkd 中等价于节点点击，因此下拉里把节点点击作为当前选中项展示。
 *
 * @param action 当前动作名，为空表示未声明
 * @param enabled 是否允许修改
 * @param onActionChange 动作变更回调
 * @author Joker.X
 */
@Composable
fun RuleEditorActionCard(
    action: String?,
    enabled: Boolean = true,
    onActionChange: (String) -> Unit,
) {
    val options = RuleEditorOptions.ACTIONS
    val selectedIndex = options.indexOf(action ?: RuleDraft.DEFAULT_ACTION).coerceAtLeast(0)
    // 下拉只展示中文说法，选中后按原下标写回内核取值
    val labels = options.map { option ->
        actionLabelRes(option)?.let { resId -> stringResource(resId) } ?: option
    }
    AppFormGroup(modifier = Modifier.fillMaxWidth()) {
        item(key = "action") {
            AppDropdownPreference(
                items = labels,
                selectedIndex = selectedIndex,
                title = stringResource(RuleRes.string.rule_editor_rule_action),
                enabled = enabled,
                // 菜单项按动作类型给出图标，长列表里仍能快速定位。
                itemIcons = options.map { option -> actionIconRes(option) },
                onSelectedIndexChange = { index ->
                    options.getOrNull(index)?.let(onActionChange)
                },
            )
        }
    }
}

/**
 * 坐标位置卡。
 *
 * 坐标只在会读取位置的动作下展示。百分比滑杆生成 `width * 0.xxxx` / `height * 0.xxxx` 表达式，
 * 需要精确控制时可展开手写表达式；已经手写的表达式不会被滑杆静默覆盖，直到用户主动拖动。
 *
 * @param position 当前坐标草稿，为空表示未启用
 * @param enabled 是否允许修改
 * @param onEnabledChange 启用状态变更回调
 * @param onPositionChange 坐标变更回调
 * @author Joker.X
 */
@Composable
fun RuleEditorPositionCard(
    position: PositionDraft?,
    enabled: Boolean = true,
    onEnabledChange: (Boolean) -> Unit,
    onPositionChange: (PositionDraft) -> Unit,
) {
    var expressionsExpanded by remember { mutableStateOf(false) }
    val current = position
    // 关闭开关会清空坐标草稿；保留最近一次草稿供收起动画期间渲染，避免内容先消失导致高度瞬间归零。
    val lastPosition = remember { mutableStateOf(current) }
    LaunchedEffect(current) {
        if (current != null) lastPosition.value = current
    }
    // 设置行在卡片内；手写表达式是独立输入框，展开后直接落在页面背景上，不再卡片套卡片。
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppFormGroup(modifier = Modifier.fillMaxWidth()) {
            item(key = "position-enable") {
                AppSwitchPreference(
                    title = stringResource(RuleRes.string.rule_editor_rule_position_enable),
                    checked = current != null,
                    enabled = enabled,
                    onCheckedChange = { checked ->
                        onEnabledChange(checked)
                        if (!checked) expressionsExpanded = false
                    },
                )
            }
            // 坐标开关联动滑杆与表达式入口：每行常驻声明，展开分组承担出现与收起动画。
            animatedFormItem(key = "position-horizontal", expanded = current != null) {
                val draft = current ?: lastPosition.value
                if (draft != null) {
                    val horizontal = draft.horizontalPercent() ?: DEFAULT_HORIZONTAL_PERCENT
                    val vertical = draft.verticalPercent() ?: DEFAULT_VERTICAL_PERCENT
                    AppSliderPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_position_horizontal),
                        value = horizontal,
                        enabled = enabled,
                        onValueChange = { value -> onPositionChange(draft.withPercent(value, vertical)) },
                        valueText = "${(horizontal * 100).toInt()}%",
                        valueRange = 0f..1f,
                    )
                }
            }
            animatedFormItem(key = "position-vertical", expanded = current != null) {
                val draft = current ?: lastPosition.value
                if (draft != null) {
                    val horizontal = draft.horizontalPercent() ?: DEFAULT_HORIZONTAL_PERCENT
                    val vertical = draft.verticalPercent() ?: DEFAULT_VERTICAL_PERCENT
                    AppSliderPreference(
                        title = stringResource(RuleRes.string.rule_editor_rule_position_vertical),
                        value = vertical,
                        enabled = enabled,
                        onValueChange = { value -> onPositionChange(draft.withPercent(horizontal, value)) },
                        valueText = "${(vertical * 100).toInt()}%",
                        valueRange = 0f..1f,
                    )
                }
            }
            animatedFormItem(key = "position-raw-expression", expanded = current != null) {
                // 展开状态由箭头与标题共同表达，标题随展开状态切换文案
                AppExpandableGroupHeader(
                    title = stringResource(
                        if (expressionsExpanded) {
                            RuleRes.string.rule_editor_rule_position_raw_collapse
                        } else {
                            RuleRes.string.rule_editor_rule_position_raw
                        },
                    ),
                    expanded = expressionsExpanded,
                    onExpandedChange = { expanded -> if (enabled) expressionsExpanded = expanded },
                    // 与列表行尾部图标保持同一语义色
                    arrowColor = AppColors.onSurfaceContainerVariant,
                )
            }
        }
        // 表达式字段是独立输入框，展开后按两列网格落在页面背景上，高度与透明度动画沿用展开分组默认值。
        AppExpandableGroupContent(expanded = current != null && expressionsExpanded) {
            val draft = current ?: lastPosition.value
            if (draft != null) {
                PositionExpressionGrid(
                    position = draft,
                    enabled = enabled,
                    onPositionChange = onPositionChange,
                )
            }
        }
    }
}

/**
 * 坐标表达式两列网格。
 *
 * 每行两个表达式输入框，横向字段使用宽度表达式提示，纵向字段使用高度表达式提示。
 *
 * @param position 当前坐标草稿
 * @param enabled 是否允许修改
 * @param onPositionChange 坐标变更回调
 * @author Joker.X
 */
@Composable
private fun PositionExpressionGrid(
    position: PositionDraft,
    enabled: Boolean,
    onPositionChange: (PositionDraft) -> Unit,
) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        AppFormRow {
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_left,
                hintResId = RuleRes.string.rule_editor_rule_position_width_hint,
                value = position.left,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(left = value.ifEmpty { null })) },
            )
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_top,
                hintResId = RuleRes.string.rule_editor_rule_position_height_hint,
                value = position.top,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(top = value.ifEmpty { null })) },
            )
        }
        AppFormRow {
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_right,
                hintResId = RuleRes.string.rule_editor_rule_position_width_hint,
                value = position.right,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(right = value.ifEmpty { null })) },
            )
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_bottom,
                hintResId = RuleRes.string.rule_editor_rule_position_height_hint,
                value = position.bottom,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(bottom = value.ifEmpty { null })) },
            )
        }
        AppFormRow {
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_x,
                hintResId = RuleRes.string.rule_editor_rule_position_width_hint,
                value = position.x,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(x = value.ifEmpty { null })) },
            )
            PositionExpressionField(
                labelResId = RuleRes.string.rule_editor_rule_position_y,
                hintResId = RuleRes.string.rule_editor_rule_position_height_hint,
                value = position.y,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onValueChange = { value -> onPositionChange(position.copy(y = value.ifEmpty { null })) },
            )
        }
    }
}

/**
 * 单个坐标表达式输入行。
 *
 * @param labelResId 字段标签资源 ID
 * @param hintResId 输入占位提示资源 ID
 * @param value 表达式文本
 * @param enabled 是否允许修改
 * @param modifier 修饰符
 * @param onValueChange 表达式变更回调
 * @author Joker.X
 */
@Composable
private fun PositionExpressionField(
    labelResId: Int,
    hintResId: Int,
    value: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    AppInputView(
        value = value.orEmpty(),
        onValueChange = onValueChange,
        modifier = modifier,
        title = stringResource(labelResId),
        label = stringResource(hintResId),
        enabled = enabled,
        // 表达式字段通常已有滑杆生成的初值，只想改其中一项：清除入口由输入框自带按钮提供。
        showClearButton = true,
    )
}

/**
 * 滑动参数卡。
 *
 * 滑动动作必须提供起点与时长，缺少任一项时执行必定失败，因此开启后默认补齐起点与时长。
 *
 * @param swipeArg 当前滑动参数，为空表示未启用
 * @param enabled 是否允许修改
 * @param onEnabledChange 启用状态变更回调
 * @param onSwipeChange 滑动参数变更回调
 * @author Joker.X
 */
@Composable
fun RuleEditorSwipeCard(
    swipeArg: SwipeDraft?,
    enabled: Boolean = true,
    onEnabledChange: (Boolean) -> Unit,
    onSwipeChange: (SwipeDraft) -> Unit,
) {
    val current = swipeArg
    // 关闭开关会清空滑动参数；保留最近一次参数供收起动画期间渲染，避免内容先消失导致高度瞬间归零。
    val lastSwipe = remember { mutableStateOf(current) }
    LaunchedEffect(current) {
        if (current != null) lastSwipe.value = current
    }
    AppFormGroup(modifier = Modifier.fillMaxWidth()) {
        item(key = "swipe-enable") {
            AppSwitchPreference(
                title = stringResource(RuleRes.string.rule_editor_rule_swipe_enable),
                checked = swipeArg != null,
                enabled = enabled,
                onCheckedChange = { checked ->
                    onEnabledChange(checked)
                    if (checked) {
                        onSwipeChange(DEFAULT_SWIPE)
                    }
                },
            )
        }
        // 滑动开关联动起止点滑杆与时长：每行常驻声明，展开分组承担出现与收起动画。
        animatedFormItem(key = "swipe-start-horizontal", expanded = current != null) {
            val draft = current ?: lastSwipe.value
            if (draft != null) {
                SwipeAxisSlider(
                    titleResId = RuleRes.string.rule_editor_rule_swipe_start,
                    horizontal = true,
                    position = draft.start,
                    enabled = enabled,
                    onPositionChange = { position -> onSwipeChange(draft.copy(start = position)) },
                )
            }
        }
        animatedFormItem(key = "swipe-start-vertical", expanded = current != null) {
            val draft = current ?: lastSwipe.value
            if (draft != null) {
                SwipeAxisSlider(
                    titleResId = RuleRes.string.rule_editor_rule_swipe_start,
                    horizontal = false,
                    position = draft.start,
                    enabled = enabled,
                    onPositionChange = { position -> onSwipeChange(draft.copy(start = position)) },
                )
            }
        }
        animatedFormItem(key = "swipe-end-horizontal", expanded = current != null) {
            val draft = current ?: lastSwipe.value
            if (draft != null) {
                SwipeAxisSlider(
                    titleResId = RuleRes.string.rule_editor_rule_swipe_end,
                    horizontal = true,
                    position = draft.end,
                    enabled = enabled,
                    onPositionChange = { position -> onSwipeChange(draft.copy(end = position)) },
                )
            }
        }
        animatedFormItem(key = "swipe-end-vertical", expanded = current != null) {
            val draft = current ?: lastSwipe.value
            if (draft != null) {
                SwipeAxisSlider(
                    titleResId = RuleRes.string.rule_editor_rule_swipe_end,
                    horizontal = false,
                    position = draft.end,
                    enabled = enabled,
                    onPositionChange = { position -> onSwipeChange(draft.copy(end = position)) },
                )
            }
        }
        // 时长是纯毫秒整数：由 COUI 步进器承担加减与长按连续步进，负值被最小值挡住。
        animatedFormItem(key = "swipe-duration", expanded = current != null) {
            val draft = current ?: lastSwipe.value
            if (draft != null) {
                AppStepperPreference(
                    title = stringResource(RuleRes.string.rule_editor_field_swipe_duration),
                    value = draft.duration?.toIntOrNull() ?: DEFAULT_SWIPE_DURATION_MILLIS,
                    enabled = enabled,
                    onValueChange = { value -> onSwipeChange(draft.copy(duration = value.toString())) },
                    minValue = 0,
                )
            }
        }
    }
}

/**
 * 滑动起止点的单个轴向百分比滑杆。
 *
 * @param titleResId 分组标题资源 ID
 * @param horizontal true 表示横向百分比，false 表示纵向百分比
 * @param position 目标位置
 * @param enabled 是否允许修改
 * @param onPositionChange 位置变更回调
 * @author Joker.X
 */
@Composable
private fun SwipeAxisSlider(
    titleResId: Int,
    horizontal: Boolean,
    position: PositionDraft,
    enabled: Boolean,
    onPositionChange: (PositionDraft) -> Unit,
) {
    val horizontalPercent = position.horizontalPercent() ?: DEFAULT_HORIZONTAL_PERCENT
    val verticalPercent = position.verticalPercent() ?: DEFAULT_VERTICAL_PERCENT
    val value = if (horizontal) horizontalPercent else verticalPercent
    AppSliderPreference(
        title = stringResource(titleResId),
        summary = stringResource(
            if (horizontal) {
                RuleRes.string.rule_editor_rule_position_horizontal
            } else {
                RuleRes.string.rule_editor_rule_position_vertical
            },
        ),
        value = value,
        enabled = enabled,
        onValueChange = { newValue ->
            onPositionChange(
                if (horizontal) {
                    position.withAbsolutePercent(newValue, verticalPercent)
                } else {
                    position.withAbsolutePercent(horizontalPercent, newValue)
                },
            )
        },
        valueText = "${(value * 100).toInt()}%",
        valueRange = 0f..1f,
    )
}

/** 滑动的缺省参数：从左下到中上，时长 300 毫秒。 */
private val DEFAULT_SWIPE = SwipeDraft(
    start = PositionDraft(x = "width * ${formatPercent(0.5f)}", y = "height * ${formatPercent(0.8f)}"),
    end = PositionDraft(x = "width * ${formatPercent(0.5f)}", y = "height * ${formatPercent(0.2f)}"),
    duration = DEFAULT_SWIPE_DURATION_MILLIS.toString(),
)

/**
 * 规则动作与选择器卡片浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorRuleCardsPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            RuleEditorActionCard(action = "clickNode", onActionChange = {})
            RuleEditorPositionCard(
                position = PositionDraft(left = "width * 0.9", top = "height * 0.1"),
                onEnabledChange = {},
                onPositionChange = {},
            )
            RuleEditorSwipeCard(
                swipeArg = DEFAULT_SWIPE,
                onEnabledChange = {},
                onSwipeChange = {},
            )
            RuleEditorFieldListCard(
                fieldTitleResId = RuleRes.string.rule_editor_rule_section_selectors,
                fieldSummaryResId = RuleRes.string.rule_editor_selector_hint,
                itemCount = 2,
                onAdd = {},
            ) { index ->
                RuleEditorFieldRow(
                    title = if (index == 0) "@[vid=\"iv_close\"]" else "[text=\"未闭合\"",
                    index = index,
                    valid = index == 0,
                    actions = {},
                )
            }
        }
    }
}
/**
 * 坐标表达式两列网格浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleEditorPositionExpressionGridPreview() {
    AppTheme {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            padding = SpaceHorizontalMedium,
        ) {
            PositionExpressionGrid(
                position = PositionDraft(left = "width * 0.9", top = "height * 0.1"),
                enabled = true,
                onPositionChange = {},
            )
        }
    }
}
