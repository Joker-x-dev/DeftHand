package com.joker.defthand.feature.auth.api.component

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.input.AppTextField
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 验证码输入组件
 *
 * 内部使用统一下划线输入框 [AppTextField]，右侧「获取验证码」通过尾部内容槽放入同一行，
 * 与输入框共享下划线；按钮位置、可点击条件与倒计时文案保持原样。
 *
 * @param verificationCode 验证码文本
 * @param onVerificationCodeChange 验证码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param placeholder 提示文本，为空时使用默认验证码提示
 * @param nextAction 输入法下一步动作
 * @param isPhoneValid 邮箱是否有效，控制发送按钮是否可点击
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param enabled 是否允许输入与操作
 * @param error 字段错误文案资源
 * @param modifier 外部修饰符
 * @author Joker.X
 */
@Composable
fun VerificationCodeField(
    verificationCode: String,
    onVerificationCodeChange: (String) -> Unit,
    onSendVerificationCode: () -> Unit,
    placeholder: String = "",
    nextAction: ImeAction = ImeAction.Next,
    isPhoneValid: Boolean = true,
    countdownSeconds: Int = 0,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @StringRes error: Int? = null,
) {
    val sendButtonEnabled = enabled && isPhoneValid && countdownSeconds <= 0
    val sendButtonText = if (countdownSeconds > 0) {
        stringResource(AuthRes.string.verification_code_countdown_format, countdownSeconds)
    } else {
        stringResource(AuthRes.string.get_verification_code)
    }

    AppTextField(
        value = verificationCode,
        onValueChange = { newValue ->
            // 验证码仅允许 4 位数字
            if (newValue.length <= 4 && (newValue.isEmpty() || newValue.all { it.isDigit() })) {
                onVerificationCodeChange(newValue)
            }
        },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        isError = error != null,
        placeholder = placeholder.ifEmpty { stringResource(CoreRes.string.verification_code) },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = nextAction,
        ),
        trailing = {
            AppText(
                text = sendButtonText,
                level = AppTextLevel.BODY,
                color = if (sendButtonEnabled) AppColors.primary else AppColors.onSurfaceContainerVariant,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = SpaceHorizontalXLarge)
                    .clickable(
                        enabled = sendButtonEnabled,
                        role = Role.Button,
                        onClick = onSendVerificationCode,
                    ),
            )
        },
    )
    AppFormFieldError(error?.let { stringResource(it) })
}
