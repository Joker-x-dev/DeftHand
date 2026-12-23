package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.form.AppFormRow
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.form.formRepeatItems
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.demo.api.R.string as Label

/**
 * 两个等宽短字段共用一行，单侧出现错误时保持顶部对齐。
 * @param draft 区间原文
 * @param errors 按左右顺序标记的错误
 * @param enabled 允许输入
 * @param onEdit 更新区间
 */
@Composable
internal fun RangeInputs(draft: FieldSamples, errors: Map<Int, Int>, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    AppFormRow {
        listOf(Label.form_min, Label.form_max).forEachIndexed { index, title ->
            AppInputView(
                modifier = Modifier.weight(1f),
                title = stringResource(title),
                required = draft.rangeRequired,
                label = if (draft.rangeRequired) "" else stringResource(Label.form_optional),
                value = if (index == 0) draft.lower else draft.upper,
                onValueChange = { onEdit(if (index == 0) draft.copy(lower = it) else draft.copy(upper = it)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = enabled,
                errorMessage = errors[index]?.let { stringResource(it) }.orEmpty(),
            )
        }
    }
}

/**
 * 可增删的输入组，使用稳定标识关联字段与错误。
 * @param draft 行内容
 * @param errors 按行标识索引的重复值提示
 * @param enabled 允许编辑和增删
 * @param onEdit 更新动态组
 */
internal fun LazyListScope.repeatedInputs(draft: FieldSamples, errors: Map<Int, Int>, enabled: Boolean, onEdit: (FieldSamples) -> Unit) {
    formRepeatItems(draft.rows.entries.toList(), rowKey = { "repeat-${it.key}" }) { index, (id, value) ->
        val input: @Composable () -> Unit = {
            AppInputView(
                title = stringResource(Label.form_row, index + 1),
                value = value,
                label = stringResource(Label.form_optional),
                enabled = enabled,
                errorMessage = errors[id]?.let { stringResource(it) }.orEmpty(),
                onValueChange = { onEdit(draft.copy(rows = draft.rows + (id to it))) },
                trailingIcon = if (draft.rows.size > 1) {
                    {
                        AppIconButton(
                            painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                            contentDescription = stringResource(Label.form_remove_row, index + 1),
                            iconSize = SizeIconAction,
                            tint = AppColors.onSurfaceSecondary,
                            material = false,
                            enabled = enabled,
                            onClick = { onEdit(draft.copy(rows = draft.rows - id)) },
                        )
                    }
                } else null,
            )
        }
        // 标题与首行共用列表项，避免额外的组内间距。
        if (index == 0) {
            AppFormSection(
                title = stringResource(Label.form_repeat),
                action = stringResource(Label.guide_add),
                onAction = if (enabled) ({ onEdit(draft.addRow()) }) else null,
                endWidget = {
                    AppInfoTooltip(
                        text = stringResource(Label.form_repeat_hint),
                        compact = true,
                    )
                },
                content = input,
            )
        } else {
            input()
        }
    }
}
