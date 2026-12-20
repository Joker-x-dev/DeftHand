package com.joker.defthand.feature.demo.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.feature.demo.impl.model.FieldSamples
import com.joker.defthand.feature.demo.impl.model.FormExample

/**
 * 打开组合表单，确认时只回填可见字段。
 * @param type 控件类型
 * @param title 标题
 * @param initial 初始草稿
 * @param onApply 确认回填
 */
internal fun showFormExample(type: FormExample, title: String, initial: FieldSamples, onApply: (FieldSamples) -> Unit) {
    showAppFormBottomSheet(
        title = title,
        initial = initial,
        validator = { it.errors(type) },
        onConfirm = { onApply(it.forSubmission(type)) },
    ) { draft, errors, onEdit ->
        item { FormExampleContent(type, draft, errors, enabled = true, showTitle = false, onEdit = onEdit) }
    }
}

/** 综合表单的输入和行内选择布局。 */
@Preview(locale = "zh-rCN", widthDp = 360, heightDp = 880, showBackground = true)
@Composable
private fun MixedSheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            item { FormExampleContent(FormExample.MIXED, FieldSamples(flag = true), emptyMap(), true, false) {} }
        }
    }
}
