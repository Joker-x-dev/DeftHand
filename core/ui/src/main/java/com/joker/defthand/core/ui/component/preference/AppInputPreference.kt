package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.ui.component.form.formFieldTitle
import io.github.suqi8.coui.kmp.preference.InputPreference

/**
 * 分组内的单行输入项，行距和焦点线由 COUI 管理。密码输入使用支持初始遮挡的 AppInputView。
 * @param value 输入内容
 * @param onValueChange 输入回调
 * @param modifier 修饰符
 * @param required 标题是否显示必填星号
 * @param title 字段标题
 * @param hint 占位提示
 * @param enabled 是否启用
 * @param readOnly 是否只读
 * @param maxCount 字数上限
 * @param errorMessage 字段错误
 * @param keyboardOptions 键盘设置
 */
@Composable
fun AppInputPreference(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    hint: String = "",
    enabled: Boolean = true,
    readOnly: Boolean = false,
    maxCount: Int? = null,
    errorMessage: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    required: Boolean = false,
) {
    InputPreference(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        title = title?.let { formFieldTitle(it, required) },
        hint = hint,
        enabled = enabled,
        readOnly = readOnly,
        maxCount = maxCount,
        errorMessage = errorMessage,
        keyboardOptions = keyboardOptions,
    )
}
