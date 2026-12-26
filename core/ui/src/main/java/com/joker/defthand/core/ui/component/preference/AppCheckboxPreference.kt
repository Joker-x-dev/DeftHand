package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.preference.CheckboxPreference

/**
 * 整行可切换的复选项。
 * @param title 选项标题
 * @param checked 是否选中
 * @param onCheckedChange 选中状态回调
 * @param modifier 修饰符
 * @param summary 摘要
 * @param enabled 是否启用
 * @param startAction 行首内容，通常为图标
 * @param insideMargin 行内边距，默认与列表行同源
 */
@Composable
fun AppCheckboxPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: @Composable (() -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
) {
    CheckboxPreference(
        title = title,
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        startAction = startAction,
        insideMargin = insideMargin,
    )
}

/**
 * 支持部分选中的行内复选框。
 * @param state 勾选状态
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否启用
 */
@Composable
fun AppCheckbox(state: ToggleableState, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Checkbox(state = state, onClick = onClick, modifier = modifier, enabled = enabled)
}
