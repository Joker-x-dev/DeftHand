package com.joker.defthand.core.ui.component.preference

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.basic.RadioButton
import io.github.suqi8.coui.kmp.preference.RadioButtonPreference

/**
 * 整行可选的单选项。
 * @param title 选项标题
 * @param selected 是否选中
 * @param onClick 选中回调
 * @param modifier 修饰符
 * @param summary 摘要
 * @param enabled 是否启用
 */
@Composable
fun AppRadioButtonPreference(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    RadioButtonPreference(
        title = title,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
    )
}

/**
 * 行内单选按钮，组合标签接管点击时传空回调。
 * @param selected 是否选中
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否启用
 */
@Composable
fun AppRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    RadioButton(selected = selected, onClick = onClick, modifier = modifier, enabled = enabled)
}
