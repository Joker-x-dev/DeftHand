package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.ai.impl.runtime.convert.TraceSelection

/**
 * 选择可转存的操作，输入内容可逐项修订。
 * @param rows 逐步执行记录
 * @param macro 是否转为录制
 * @param onConfirm 提交原始顺序的选择结果
 */
internal fun showTraceSelectionSheet(
    rows: List<TraceSelection>,
    macro: Boolean,
    onConfirm: (List<TraceSelection>) -> Unit,
) {
    showAppFormBottomSheet<List<TraceSelection>, Int, String>(
        title = if (macro) "选择录制步骤" else "选择规则步骤",
        initial = rows,
        validator = { values ->
            buildMap {
                if (values.none { it.selected }) put(0, "请至少选择一步")
                values.forEachIndexed { index, row ->
                    if (row.selected && row.text == "") put(index, "请输入内容或取消选择")
                }
            }
        },
        errorIndex = { it },
        scrollFeedback = true,
        onConfirm = onConfirm,
    ) { values, errors, edit ->
        values.forEachIndexed { index, row ->
            item(key = index) {
                val update: (TraceSelection) -> Unit = { next -> edit(values.toMutableList().apply { set(index, next) }) }
                AppFormGroup {
                    item {
                        AppSwitchPreference(
                            title = (index + 1).toString() + ". " + row.title,
                            summary = errors[index].orEmpty(),
                            checked = row.selected,
                            enabled = row.available,
                            onCheckedChange = { update(row.copy(selected = it)) },
                        )
                    }
                    if (row.selected && row.text != null) {
                        item {
                            AppInputView(
                                value = row.text,
                                onValueChange = { update(row.copy(text = it)) },
                                modifier = Modifier.fillMaxWidth(),
                                label = "回放输入内容",
                                singleLine = false,
                            )
                        }
                    }
                }
            }
        }
    }
}
