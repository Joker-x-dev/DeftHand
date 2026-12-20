package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.chip.AppChipGroup
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppCheckbox
import com.joker.defthand.core.ui.component.preference.AppCheckboxPreference
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppInputPreference
import com.joker.defthand.core.ui.component.preference.AppListPreference
import com.joker.defthand.core.ui.component.preference.AppMultiSelectListPreference
import com.joker.defthand.core.ui.component.preference.AppRadioButton
import com.joker.defthand.core.ui.component.preference.AppRadioButtonPreference
import com.joker.defthand.core.ui.component.preference.AppSlideSelectPreference
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.feature.demo.impl.model.FormExample
import kotlin.math.roundToInt
import com.joker.defthand.feature.demo.api.R.string as Label

/** 各类选择控件使用相同的选项，便于比较布局和交互。 */
private val labels = listOf(Label.form_option_a, Label.form_option_b, Label.form_option_c)

/**
 * 可换行的单选与多选组合。标签和控件共享一个点击与无障碍目标。
 * @param draft 选中状态
 * @param multiple 是否允许多选
 * @param enabled 是否启用
 * @param onEdit 更新选中状态
 */
@Composable
internal fun InlineChoices(draft: FieldSamples, multiple: Boolean, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    AppBasicComponent(
        title = stringResource(if (multiple) Label.form_multi else Label.form_radio),
        bottomAction = {
            FlowRow(
                modifier = if (multiple) Modifier else Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium),
            ) {
                labels.forEachIndexed { index, label ->
                    val selected = if (multiple) index in draft.checked else draft.index == index
                    val interaction = if (multiple) {
                        Modifier.toggleable(selected, enabled, Role.Checkbox) { onEdit(draft.select(index, it)) }
                    } else {
                        Modifier.selectable(selected, enabled, Role.RadioButton) { onEdit(draft.copy(index = index)) }
                    }
                    AppRow(
                        modifier = interaction.padding(vertical = SpaceVerticalSmall),
                        fillMaxWidth = false,
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                    ) {
                        if (multiple) {
                            AppCheckbox(ToggleableState(selected), onClick = null, enabled = enabled)
                        } else {
                            AppRadioButton(selected, onClick = null, enabled = enabled)
                        }
                        AppText(text = stringResource(label))
                    }
                }
            }
        },
    )
}

/**
 * 选择类控件的状态和交互。
 * @param type 控件类型
 * @param draft 当前控件草稿
 * @param error 自定义输入的错误资源
 * @param enabled 是否启用
 * @param onEdit 修改草稿
 */
@Composable
internal fun ChoiceExample(
    type: FormExample,
    draft: FieldSamples,
    error: Int?,
    enabled: Boolean,
    onEdit: (FieldSamples) -> Unit,
) {
    val options = labels.map { stringResource(it) }
    when (type) {
        FormExample.PICKERS -> PickerRows(options, draft, enabled, onEdit)
        FormExample.SEGMENT -> AppSegmentButton(
            items = options,
            selectedIndex = draft.index,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            onSelectedIndexChange = { onEdit(draft.copy(index = it)) },
        )
        FormExample.SINGLE_CHIP, FormExample.MULTI_CHIP -> {
            val single = type == FormExample.SINGLE_CHIP
            AppChipGroup(
                selectedIndices = draft.checked,
                singleSelection = single,
                selectionRequired = single,
                onSelectionChange = { onEdit(draft.copy(checked = it)) },
            ) {
                options.forEachIndexed { index, text ->
                    AppChip(selected = isSelected(index), label = text, enabled = enabled, onClick = { toggle(index) })
                }
            }
        }
        FormExample.RADIO, FormExample.CHECKBOX -> ChoiceList(type, draft, enabled, onEdit)
        FormExample.SWITCH -> AppFormGroup {
            item(key = "master") {
                AppSwitchPreference(
                    title = stringResource(Label.form_switch_summary),
                    summary = stringResource(Label.form_dependent),
                    checked = draft.flag,
                    enabled = enabled,
                    onCheckedChange = { onEdit(draft.copy(flag = it)) },
                )
            }
            item(key = "dependent") {
                AppSwitchPreference(
                    title = stringResource(Label.form_disabled_switch),
                    checked = draft.flag && draft.dependent,
                    enabled = enabled && draft.flag,
                    onCheckedChange = { onEdit(draft.copy(dependent = it)) },
                )
            }
        }
        FormExample.INLINE -> AppFormGroup {
            item(key = "radio") { InlineChoices(draft, false, enabled, onEdit) }
            item(key = "checkbox") { InlineChoices(draft, true, enabled, onEdit) }
        }
        FormExample.DROPDOWN -> DynamicDropdown(draft, error, enabled, onEdit)
        FormExample.STEPPER -> AppCard {
            AppStepperPreference(
                value = draft.index,
                minValue = 0,
                maxValue = 10,
                title = stringResource(Label.form_stepper),
                enabled = enabled,
                onValueChange = { onEdit(draft.copy(index = it)) },
            )
        }
        FormExample.SLIDER, FormExample.STEPPED -> AppCard {
            val stepped = type == FormExample.STEPPED
            AppSliderPreference(
                title = stringResource(type.title),
                value = draft.number,
                steps = if (stepped) 4 else 0,
                valueText = if (stepped) "${(draft.number * 5).roundToInt()} / 5" else "${(draft.number * 100).roundToInt()}%",
                enabled = enabled,
                onValueChange = { onEdit(draft.copy(number = it)) },
            )
        }
        else -> Unit
    }
}

/**
 * 整行单选与带全选、部分选中状态的复选列表。
 * @param type 单选或复选
 * @param draft 选择状态
 * @param enabled 是否启用
 * @param onEdit 修改草稿
 */
@Composable
private fun ChoiceList(type: FormExample, draft: FieldSamples, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    val multiple = type == FormExample.CHECKBOX
    AppFormGroup(modifier = if (multiple) Modifier else Modifier.selectableGroup()) {
        if (multiple) {
            item(key = "all") {
                val state = when (draft.checked.size) {
                    0 -> ToggleableState.Off
                    labels.size -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                }
                AppBasicComponent(
                    title = stringResource(Label.form_select_all),
                    summary = stringResource(Label.form_checked_count, draft.checked.size),
                    enabled = enabled,
                    modifier = Modifier.triStateToggleable(state, enabled, Role.Checkbox) {
                        onEdit(draft.copy(checked = if (state == ToggleableState.On) emptySet() else labels.indices.toSet()))
                    },
                    endActions = { AppCheckbox(state, onClick = null, enabled = enabled) },
                )
            }
        }
        labels.forEachIndexed { index, label ->
            item(key = label) {
                if (multiple) {
                    AppCheckboxPreference(
                        title = stringResource(label),
                        checked = index in draft.checked,
                        enabled = enabled,
                        onCheckedChange = { onEdit(draft.select(index, it)) },
                    )
                } else {
                    AppRadioButtonPreference(
                        title = stringResource(label),
                        selected = draft.index == index,
                        enabled = enabled,
                        onClick = { onEdit(draft.copy(index = index)) },
                    )
                }
            }
        }
        item(key = "disabled") {
            if (multiple) {
                AppCheckboxPreference(stringResource(Label.form_option_disabled), false, {}, enabled = false)
            } else {
                AppRadioButtonPreference(stringResource(Label.form_option_disabled), false, {}, enabled = false)
            }
        }
    }
}

/**
 * 通过下拉选项控制自定义输入行的展开与收起。
 * @param draft 下拉选项和自定义文本
 * @param error 可见字段的错误资源
 * @param enabled 允许编辑
 * @param onEdit 更新草稿
 */
@Composable
private fun DynamicDropdown(draft: FieldSamples, error: Int?, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    val expanded = draft.flag
    AppFormGroup {
        item(key = "mode") {
            AppDropdownPreference(
                title = stringResource(Label.form_dropdown),
                summary = stringResource(Label.form_dynamic_hint),
                items = listOf(stringResource(Label.form_default), stringResource(Label.form_custom)),
                selectedIndex = if (expanded) 1 else 0,
                enabled = enabled,
                onSelectedIndexChange = { onEdit(draft.copy(flag = it == 1)) },
            )
        }
        // 行声明常驻，收起期间由 COUI 完成高度和透明度过渡。
        animatedFormItem(key = "custom", expanded = expanded) {
            AppInputPreference(
                title = stringResource(Label.form_custom_value),
                required = true,
                hint = stringResource(Label.form_name_hint),
                value = draft.text,
                enabled = enabled && expanded,
                errorMessage = error?.let { stringResource(it) }.orEmpty(),
                onValueChange = { onEdit(draft.copy(text = it)) },
            )
        }
    }
}

/**
 * 对照单选立即回填、多选确认回填和点击原位轮换三种交互。
 * @param options 选项文本
 * @param draft 各行独立的当前值
 * @param enabled 是否可操作
 * @param onEdit 更新表单草稿
 */
@Composable
private fun PickerRows(
    options: List<String>,
    draft: FieldSamples,
    enabled: Boolean,
    onEdit: (FieldSamples) -> Unit,
) {
    AppFormGroup {
        item(key = "single") {
            AppListPreference(
                title = stringResource(Label.form_pick_single),
                items = options,
                selectedIndex = draft.index,
                cancelText = stringResource(Label.guide_cancel),
                enabled = enabled,
                onSelectedIndexChange = { onEdit(draft.copy(index = it)) },
            )
        }
        item(key = "multiple") {
            AppMultiSelectListPreference(
                title = stringResource(Label.form_pick_multi),
                items = options,
                selectedIndices = draft.checked,
                confirmText = stringResource(Label.guide_confirm),
                cancelText = stringResource(Label.guide_cancel),
                enabled = enabled,
                onSelectedIndicesChange = { onEdit(draft.copy(checked = it)) },
            )
        }
        item(key = "cycle") {
            AppSlideSelectPreference(
                title = stringResource(Label.form_pick_cycle),
                summary = stringResource(Label.form_cycle_hint),
                selectionText = options[draft.cycleIndex],
                enabled = enabled,
                onClick = { onEdit(draft.copy(cycleIndex = (draft.cycleIndex + 1) % options.size)) },
            )
        }
    }
}
