package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.form.itemAfterInput
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppInputPreference
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppStepperPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.demo.impl.model.FieldKind
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.feature.demo.impl.model.FormExample
import kotlin.math.roundToInt
import com.joker.defthand.feature.demo.api.R.string as Label

/**
 * 整页与底部弹层共用的表单项。
 * @param type 控件类型
 * @param draft 控件草稿
 * @param errors 当前控件的字段错误
 * @param enabled 是否可编辑
 * @param showTitle 是否需要页面分组标题
 * @param onEdit 控件修改回调
 */
@Composable
internal fun FormExampleContent(
    type: FormExample,
    draft: FieldSamples,
    errors: Map<Int, Int>,
    enabled: Boolean,
    showTitle: Boolean,
    onEdit: (FieldSamples) -> Unit,
) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
        if (showTitle) {
            when (type) {
                FormExample.SINGLE -> SectionHeading(Label.form_inputs, topSpacing = 0.dp)
                FormExample.RANGE, FormExample.DROPDOWN, FormExample.INLINE, FormExample.SWITCH,
                FormExample.PICKERS,
                FormExample.RADIO, FormExample.CHECKBOX, FormExample.SEGMENT,
                FormExample.SINGLE_CHIP, FormExample.MULTI_CHIP -> SectionHeading(type.title)
                else -> Unit
            }
        }
        when (type.kind) {
            FieldKind.SHEET -> MixedForm(draft, errors, enabled, onEdit)
            FieldKind.INPUT -> InputExample(type, draft, errors, enabled, onEdit)
            FieldKind.CHOICE -> ChoiceExample(type, draft, errors[0], enabled, onEdit)
        }
    }
}

/**
 * 组合弹层分组展示基本输入、横向选择、动态参数和备注。
 * @param draft 控件值
 * @param errors 字段错误
 * @param enabled 是否可编辑
 * @param onEdit 更新控件
 */
@Composable
private fun MixedForm(draft: FieldSamples, errors: Map<Int, Int>, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    AppFormGroup {
        item(key = "text") {
            AppInputPreference(
                title = stringResource(Label.form_single),
                required = true,
                hint = stringResource(Label.form_name_hint),
                value = draft.text,
                onValueChange = { onEdit(draft.copy(text = it)) },
                enabled = enabled,
                errorMessage = errors[0]?.let { stringResource(it) }.orEmpty(),
            )
        }
        itemAfterInput(key = "phone", previousHasError = errors[0] != null) {
            AppInputPreference(
                title = stringResource(Label.form_phone),
                hint = stringResource(Label.form_phone_hint),
                value = draft.phone,
                onValueChange = { onEdit(draft.copy(phone = it)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                enabled = enabled,
                errorMessage = errors[1]?.let { stringResource(it) }.orEmpty(),
            )
        }
        itemAfterInput(key = "radio", previousHasError = errors[1] != null) {
            InlineChoices(draft, false, enabled, onEdit)
        }
        item(key = "checkbox") { InlineChoices(draft, true, enabled, onEdit) }
    }
    AppFormGroup {
        item(key = "advanced") {
            AppSwitchPreference(
                title = stringResource(Label.form_advanced),
                summary = stringResource(Label.form_advanced_hint),
                checked = draft.flag,
                enabled = enabled,
                onCheckedChange = { onEdit(draft.copy(flag = it)) },
            )
        }
        animatedFormItem(key = "count", expanded = draft.flag) {
            AppStepperPreference(
                title = stringResource(Label.form_count),
                // COUI 2.3.0 步进器在 Final 阶段依赖未消费的抬起事件结束长按。
                // 子按钮收到按下后拦住弹层的点击检测，移动和抬起仍由原手势处理。
                modifier = Modifier.pointerInput(Unit) {
                    awaitEachGesture { awaitFirstDown().consume() }
                },
                value = draft.count,
                minValue = 1,
                maxValue = 10,
                enabled = enabled && draft.flag,
                onValueChange = { onEdit(draft.copy(count = it)) },
            )
        }
        animatedFormItem(key = "ratio", expanded = draft.flag) {
            AppSliderPreference(
                title = stringResource(Label.form_ratio),
                value = draft.number,
                valueText = "${(draft.number * 100).roundToInt()}%",
                enabled = enabled && draft.flag,
                onValueChange = { onEdit(draft.copy(number = it)) },
            )
        }
    }
    AppInputView(
        title = stringResource(Label.form_note),
        label = stringResource(Label.form_optional),
        value = draft.note,
        onValueChange = { onEdit(draft.copy(note = it)) },
        enabled = enabled,
        singleLine = false,
        maxCount = 200,
        showCount = true,
    )
}

/**
 * 输入框示例，独立输入框保持 COUI 默认卡片外观。
 * @param type 输入类型
 * @param draft 当前值
 * @param errors 按字段分配的提示
 * @param enabled 是否启用
 * @param onEdit 回写草稿
 */
@Composable
private fun InputExample(
    type: FormExample,
    draft: FieldSamples,
    errors: Map<Int, Int>,
    enabled: Boolean,
    onEdit: (FieldSamples) -> Unit,
) {
    if (type == FormExample.RANGE) {
        RangeInputs(draft, errors, enabled, onEdit)
        return
    }
    val password = type == FormExample.PASSWORD
    val multiline = type == FormExample.MULTILINE
    val hint = when (type) {
        FormExample.PASSWORD -> Label.form_pass_hint
        FormExample.MULTILINE -> Label.form_multiline_hint
        else -> Label.form_name_hint
    }
    AppInputView(
        title = stringResource(type.title),
        required = type == FormExample.SINGLE,
        label = stringResource(hint),
        value = draft.text,
        onValueChange = { onEdit(draft.copy(text = it)) },
        enabled = enabled,
        singleLine = !multiline,
        showClearButton = type == FormExample.SINGLE,
        showPasswordToggle = password,
        initialPasswordVisible = false,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text),
        maxCount = if (multiline) 200 else 0,
        showCount = multiline,
        errorMessage = errors[0]?.let { stringResource(it) }.orEmpty(),
    )
}
