package com.joker.defthand.core.ui.component.preference

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.basic.Switch

/**
 * 行内独立开关。
 *
 * 用于自定义布局的行尾开关或禁用态展示，设置行优先使用 [AppSwitchPreference]。
 *
 * @param checked 是否开启
 * @param onCheckedChange 开关状态变更回调；为空时开关只展示状态且不可点击
 * @param modifier 修饰符
 * @param enabled 是否启用
 * @author Joker.X
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
    )
}
