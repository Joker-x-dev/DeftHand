package com.joker.defthand.feature.auth.api.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.input.AppTextField

/**
 * 邮箱输入组件
 *
 * 内部使用统一下划线输入框 [AppTextField]，键盘类型固定为邮箱，下划线、聚焦展开线与占位符
 * 均由 COUI TextField 绘制。
 *
 * @param email 邮箱文本
 * @param onEmailChange 邮箱变更回调
 * @param placeholder 提示文本，为空时使用默认邮箱提示
 * @param nextAction 输入法下一步动作
 * @param enabled 是否允许输入与操作
 * @param error 字段错误文案资源
 * @param modifier 外部修饰符
 * @author Joker.X
 */
@Composable
fun EmailInputField(
    email: String,
    onEmailChange: (String) -> Unit,
    placeholder: String = "",
    nextAction: ImeAction = ImeAction.Next,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @StringRes error: Int? = null,
) {
    AppTextField(
        value = email,
        onValueChange = onEmailChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        isError = error != null,
        placeholder = placeholder.ifEmpty { stringResource(CoreRes.string.email_hint) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = nextAction,
        ),
    )
    AppFormFieldError(error?.let { stringResource(it) })
}
