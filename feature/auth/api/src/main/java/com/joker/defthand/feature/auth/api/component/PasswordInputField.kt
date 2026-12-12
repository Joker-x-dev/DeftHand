package com.joker.defthand.feature.auth.api.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.ui.component.input.AppPasswordField
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 密码输入组件
 *
 * 内部使用统一密码输入框 [AppPasswordField]，密码可见性由 COUI 内置眼睛按钮切换，
 * 初始为掩码状态，不再自绘眼睛图标。
 *
 * @param password 密码文本
 * @param onPasswordChange 密码变更回调
 * @param placeholder 提示文本，为空时使用默认密码提示
 * @param nextAction 输入法下一步动作
 * @param modifier 外部修饰符
 * @author Joker.X
 */
@Composable
fun PasswordInputField(
    password: String,
    onPasswordChange: (String) -> Unit,
    placeholder: String = "",
    nextAction: ImeAction = ImeAction.Done,
    modifier: Modifier = Modifier,
) {
    AppPasswordField(
        value = password,
        onValueChange = onPasswordChange,
        modifier = modifier.fillMaxWidth(),
        label = placeholder.ifEmpty { stringResource(AuthRes.string.password_hint) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = nextAction,
        ),
    )
}
