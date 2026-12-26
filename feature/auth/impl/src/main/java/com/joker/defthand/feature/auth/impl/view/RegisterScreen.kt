package com.joker.defthand.feature.auth.impl.view

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.data.preview.FormPreviewState
import com.joker.defthand.core.data.preview.FormPreviewStateParameterProvider
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.feature.auth.api.R as AuthRes
import com.joker.defthand.feature.auth.api.component.AnimatedAuthPage
import com.joker.defthand.feature.auth.api.component.BottomNavigationRow
import com.joker.defthand.feature.auth.api.component.EmailInputField
import com.joker.defthand.feature.auth.api.component.PasswordInputField
import com.joker.defthand.feature.auth.api.component.UserAgreement
import com.joker.defthand.feature.auth.api.component.VerificationCodeField
import com.joker.defthand.feature.auth.api.form.AccountField
import com.joker.defthand.feature.auth.impl.viewmodel.RegisterViewModel
import com.joker.defthand.feature.common.api.navigation.CommonNavigator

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
    // 账号输入由当前页面的表单会话持有。
    val draft by viewModel.draft.collectAsState()
    // 当前操作涉及的字段错误。
    val errors by viewModel.errors.collectAsState()
    // 请求期间锁定输入和重复点击。
    val pending by viewModel.pending.collectAsState()
    // 发码倒计时。
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()
    RegisterScreen(
        errors = errors,
        pending = pending,
        email = draft.email,
        verificationCode = draft.code,
        password = draft.password,
        confirmPassword = draft.confirmation,
        canRequestCode = draft.email.isNotEmpty(),
        isRegisterEnabled = draft.hasInput() && !pending,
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
 * @param errors 字段错误资源
 * @param pending 请求锁
 * @param email 邮箱
 * @param verificationCode 验证码
 * @param password 密码
 * @param confirmPassword 确认密码
 * @param canRequestCode 是否可请求验证码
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
    errors: Map<AccountField, Int> = emptyMap(),
    pending: Boolean = false,
    email: String = "",
    verificationCode: String = "",
    password: String = "",
    confirmPassword: String = "",
    canRequestCode: Boolean = false,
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
            enabled = !pending,
            error = errors[AccountField.Email],
            onEmailChange = onEmailChange,
            placeholder = stringResource(CoreRes.string.email_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        VerificationCodeField(
            verificationCode = verificationCode,
            enabled = !pending,
            error = errors[AccountField.Code],
            onVerificationCodeChange = onVerificationCodeChange,
            onSendVerificationCode = onSendVerificationCode,
            placeholder = stringResource(CoreRes.string.verification_code),
            nextAction = ImeAction.Next,
            isPhoneValid = canRequestCode,
            countdownSeconds = countdownSeconds,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = password,
            enabled = !pending,
            error = errors[AccountField.Password],
            onPasswordChange = onPasswordChange,
            placeholder = stringResource(AuthRes.string.set_password),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = confirmPassword,
            enabled = !pending,
            error = errors[AccountField.Confirmation],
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
            canRequestCode = form.isEmailValid,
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
            canRequestCode = form.isEmailValid,
            isRegisterEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}
