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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.data.preview.FormPreviewState
import com.joker.defthand.core.data.preview.FormPreviewStateParameterProvider
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.common.api.navigation.CommonNavigator
import com.joker.defthand.feature.auth.api.component.BottomNavigationRow
import com.joker.defthand.feature.auth.api.component.UserAgreement
import com.joker.defthand.feature.auth.api.component.*
import com.joker.defthand.feature.auth.impl.viewmodel.RegisterViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 注册路由
 *
 * @param viewModel 注册 ViewModel
 * @author Joker.X
 */
@Composable
internal fun RegisterRoute(
    viewModel: RegisterViewModel = hiltViewModel()
) {
    // 收集邮箱输入
    val email by viewModel.email.collectAsState()
    // 收集验证码输入
    val verificationCode by viewModel.verificationCode.collectAsState()
    // 收集密码输入
    val password by viewModel.password.collectAsState()
    // 收集确认密码输入
    val confirmPassword by viewModel.confirmPassword.collectAsState()
    // 收集邮箱校验状态
    val isEmailValid by viewModel.isEmailValid.collectAsState()
    // 收集注册按钮启用状态
    val isRegisterEnabled by viewModel.isRegisterEnabled.collectAsState()
    // 收集验证码发送倒计时
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()

    RegisterScreen(
        email = email,
        verificationCode = verificationCode,
        password = password,
        confirmPassword = confirmPassword,
        isEmailValid = isEmailValid,
        isRegisterEnabled = isRegisterEnabled,
        countdownSeconds = countdownSeconds,
        onEmailChange = viewModel::updateEmail,
        onVerificationCodeChange = viewModel::updateVerificationCode,
        onPasswordChange = viewModel::updatePassword,
        onConfirmPasswordChange = viewModel::updateConfirmPassword,
        onSendVerificationCode = viewModel::onSendCodeButtonClick,
        onRegisterClick = viewModel::register,
    )
}

/**
 * 注册页
 *
 * @param email 邮箱
 * @param verificationCode 验证码
 * @param password 密码
 * @param confirmPassword 确认密码
 * @param isEmailValid 邮箱是否有效
 * @param isRegisterEnabled 注册按钮是否可用
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param onEmailChange 邮箱变更回调
 * @param onVerificationCodeChange 验证码变更回调
 * @param onPasswordChange 密码变更回调
 * @param onConfirmPasswordChange 确认密码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param onRegisterClick 注册按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun RegisterScreen(
    email: String = "",
    verificationCode: String = "",
    password: String = "",
    confirmPassword: String = "",
    isEmailValid: Boolean = false,
    isRegisterEnabled: Boolean = false,
    countdownSeconds: Int = 0,
    onEmailChange: (String) -> Unit = {},
    onVerificationCodeChange: (String) -> Unit = {},
    onPasswordChange: (String) -> Unit = {},
    onConfirmPasswordChange: (String) -> Unit = {},
    onSendVerificationCode: () -> Unit = {},
    onRegisterClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(AuthRes.string.welcome_register),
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
            password = password,
            onPasswordChange = onPasswordChange,
            placeholder = stringResource(AuthRes.string.set_password),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = confirmPassword,
            onPasswordChange = onConfirmPasswordChange,
            placeholder = stringResource(AuthRes.string.confirm_password),
            nextAction = ImeAction.Done,
        )

        SpaceVerticalMedium()

        UserAgreement(
            prefix = stringResource(AuthRes.string.register_agreement_prefix),
            onUserAgreementClick = { CommonNavigator.toLegalDoc(CommonNavigator.USER_AGREEMENT_KEY) },
            onPrivacyPolicyClick = { CommonNavigator.toLegalDoc(CommonNavigator.PRIVACY_POLICY_KEY) },
        )

        SpaceVerticalXLarge()

        AppButton(text = stringResource(AuthRes.string.register),
            onClick = onRegisterClick,
            enabled = isRegisterEnabled,
            modifier = Modifier.fillMaxWidth()
        )

        BottomNavigationRow(
            messageText = stringResource(AuthRes.string.have_account),
            actionText = stringResource(AuthRes.string.go_login),
            onActionClick = { navigateBack() },
        )
    }
}

/**
 * 注册页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RegisterScreenPreview(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme {
        RegisterScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            password = form.password,
            confirmPassword = form.confirmPassword,
            isEmailValid = form.isEmailValid,
            isRegisterEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}

/**
 * 注册页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RegisterScreenPreviewDark(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme(darkTheme = true) {
        RegisterScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            password = form.password,
            confirmPassword = form.confirmPassword,
            isEmailValid = form.isEmailValid,
            isRegisterEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}
