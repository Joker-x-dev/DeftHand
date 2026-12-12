package com.joker.defthand.feature.auth.impl.view

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.data.preview.FormPreviewState
import com.joker.defthand.core.data.preview.FormPreviewStateParameterProvider
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.component.StartRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.auth.api.component.AnimatedAuthPage
import com.joker.defthand.feature.auth.api.component.EmailInputField
import com.joker.defthand.feature.auth.api.component.PasswordInputField
import com.joker.defthand.feature.auth.api.component.VerificationCodeField
import com.joker.defthand.feature.auth.impl.viewmodel.ResetPasswordViewModel
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 找回密码路由
 *
 * @param viewModel 找回密码 ViewModel
 * @author Joker.X
 */
@Composable
internal fun ResetPasswordRoute(
    viewModel: ResetPasswordViewModel = hiltViewModel()
) {
    // 收集邮箱输入
    val email by viewModel.email.collectAsState()
    // 收集新密码输入
    val newPassword by viewModel.newPassword.collectAsState()
    // 收集确认密码输入
    val confirmPassword by viewModel.confirmPassword.collectAsState()
    // 收集验证码输入
    val verificationCode by viewModel.verificationCode.collectAsState()
    // 收集邮箱校验状态
    val isEmailValid by viewModel.isEmailValid.collectAsState()
    // 收集重置按钮启用状态
    val isResetEnabled by viewModel.isResetEnabled.collectAsState()
    // 收集验证码发送倒计时
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()

    ResetPasswordScreen(
        email = email,
        newPassword = newPassword,
        confirmPassword = confirmPassword,
        verificationCode = verificationCode,
        isEmailValid = isEmailValid,
        isResetEnabled = isResetEnabled,
        countdownSeconds = countdownSeconds,
        onEmailChange = viewModel::updateEmail,
        onNewPasswordChange = viewModel::updateNewPassword,
        onConfirmPasswordChange = viewModel::updateConfirmPassword,
        onVerificationCodeChange = viewModel::updateVerificationCode,
        onSendVerificationCode = viewModel::onSendCodeButtonClick,
        onResetPasswordClick = viewModel::resetPassword,
    )
}

/**
 * 找回密码页
 *
 * @param email 邮箱
 * @param newPassword 新密码
 * @param confirmPassword 确认密码
 * @param verificationCode 验证码
 * @param isEmailValid 邮箱是否有效
 * @param isResetEnabled 重置按钮是否可用
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param onEmailChange 邮箱变更回调
 * @param onNewPasswordChange 新密码变更回调
 * @param onConfirmPasswordChange 确认密码变更回调
 * @param onVerificationCodeChange 验证码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param onResetPasswordClick 重置密码按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun ResetPasswordScreen(
    email: String = "",
    newPassword: String = "",
    confirmPassword: String = "",
    verificationCode: String = "",
    isEmailValid: Boolean = false,
    isResetEnabled: Boolean = false,
    countdownSeconds: Int = 0,
    onEmailChange: (String) -> Unit = {},
    onNewPasswordChange: (String) -> Unit = {},
    onConfirmPasswordChange: (String) -> Unit = {},
    onVerificationCodeChange: (String) -> Unit = {},
    onSendVerificationCode: () -> Unit = {},
    onResetPasswordClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(AuthRes.string.reset_password),
        onBackClick = { navigateBack() },
    ) {
        EmailInputField(
            email = email,
            onEmailChange = onEmailChange,
            placeholder = stringResource(CoreRes.string.email_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        VerificationCodeField(
            verificationCode = verificationCode,
            onVerificationCodeChange = onVerificationCodeChange,
            onSendVerificationCode = onSendVerificationCode,
            placeholder = stringResource(CoreRes.string.verification_code),
            nextAction = ImeAction.Next,
            isPhoneValid = isEmailValid,
            countdownSeconds = countdownSeconds,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = newPassword,
            onPasswordChange = onNewPasswordChange,
            placeholder = stringResource(AuthRes.string.set_new_password),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = confirmPassword,
            onPasswordChange = onConfirmPasswordChange,
            placeholder = stringResource(AuthRes.string.confirm_new_password),
            nextAction = ImeAction.Done,
        )

        SpaceVerticalMedium()

        // 密码规则提示
        StartRow {
            AppText(
                text = stringResource(AuthRes.string.reset_password_tip),
                style = AppTextStyles.body1.copy(fontSize = 12.sp),
                color = AppColors.onSurfaceContainerVariant,
            )
        }

        // 两次密码不一致提示
        if (newPassword.isNotEmpty() && confirmPassword.isNotEmpty() && newPassword != confirmPassword) {
            SpaceVerticalMedium()
            AppText(
                text = stringResource(CoreRes.string.password_mismatch),
                level = AppTextLevel.CAPTION,
                color = AppColors.error,
            )
        }

        SpaceVerticalXLarge()

        AppButton(text = stringResource(AuthRes.string.reset_password_action),
            onClick = onResetPasswordClick,
            enabled = isResetEnabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 找回密码页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ResetPasswordScreenPreview(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme {
        ResetPasswordScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            newPassword = form.password,
            confirmPassword = form.confirmPassword,
            isEmailValid = form.isEmailValid,
            isResetEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}

/**
 * 找回密码页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ResetPasswordScreenPreviewDark(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme(darkTheme = true) {
        ResetPasswordScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            newPassword = form.password,
            confirmPassword = form.confirmPassword,
            isEmailValid = form.isEmailValid,
            isResetEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}
