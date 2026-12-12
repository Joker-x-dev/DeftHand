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
import com.joker.defthand.feature.auth.impl.viewmodel.SmsLoginViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 邮箱验证码登录路由
 *
 * @param viewModel 邮箱验证码登录 ViewModel
 * @author Joker.X
 */
@Composable
internal fun SmsLoginRoute(
    viewModel: SmsLoginViewModel = hiltViewModel()
) {
    // 收集邮箱输入
    val email by viewModel.email.collectAsState()
    // 收集验证码输入
    val verificationCode by viewModel.verificationCode.collectAsState()
    // 收集邮箱校验状态
    val isEmailValid by viewModel.isEmailValid.collectAsState()
    // 收集登录按钮启用状态
    val isLoginEnabled by viewModel.isLoginEnabled.collectAsState()
    // 收集验证码发送倒计时
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()

    SmsLoginScreen(
        email = email,
        verificationCode = verificationCode,
        isEmailValid = isEmailValid,
        isLoginEnabled = isLoginEnabled,
        countdownSeconds = countdownSeconds,
        onEmailChange = viewModel::updateEmail,
        onVerificationCodeChange = viewModel::updateVerificationCode,
        onSendVerificationCode = viewModel::onSendCodeButtonClick,
        onLoginClick = viewModel::login,
    )
}

/**
 * 邮箱验证码登录页
 *
 * @param email 邮箱
 * @param verificationCode 验证码
 * @param isEmailValid 邮箱是否有效
 * @param isLoginEnabled 登录按钮是否可用
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param onEmailChange 邮箱变更回调
 * @param onVerificationCodeChange 验证码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param onLoginClick 登录按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun SmsLoginScreen(
    email: String = "",
    verificationCode: String = "",
    isEmailValid: Boolean = false,
    isLoginEnabled: Boolean = false,
    countdownSeconds: Int = 0,
    onEmailChange: (String) -> Unit = {},
    onVerificationCodeChange: (String) -> Unit = {},
    onSendVerificationCode: () -> Unit = {},
    onLoginClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(AuthRes.string.welcome_login),
        onBackClick = { navigateBack() },
    ) {
        EmailInputField(
            email = email,
            onEmailChange = onEmailChange,
            placeholder = stringResource(CoreRes.string.email_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(42.dp))

        VerificationCodeField(
            verificationCode = verificationCode,
            onVerificationCodeChange = onVerificationCodeChange,
            onSendVerificationCode = onSendVerificationCode,
            placeholder = stringResource(CoreRes.string.verification_code),
            nextAction = ImeAction.Done,
            isPhoneValid = isEmailValid,
            countdownSeconds = countdownSeconds,
        )

        SpaceVerticalMedium()

        UserAgreement(
            prefix = stringResource(AuthRes.string.login_agreement_prefix),
            onUserAgreementClick = { CommonNavigator.toLegalDoc(CommonNavigator.USER_AGREEMENT_KEY) },
            onPrivacyPolicyClick = { CommonNavigator.toLegalDoc(CommonNavigator.PRIVACY_POLICY_KEY) },
        )

        SpaceVerticalXLarge()

        AppButton(text = stringResource(AuthRes.string.auth_login),
            onClick = onLoginClick,
            enabled = isLoginEnabled,
            modifier = Modifier.fillMaxWidth()
        )

        BottomNavigationRow(
            messageText = stringResource(AuthRes.string.sms_not_available),
            actionText = stringResource(AuthRes.string.use_third_party_login),
            onActionClick = { navigateBack() },
        )
    }
}

/**
 * 邮箱验证码登录页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun SmsLoginScreenPreview(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme {
        SmsLoginScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            isEmailValid = form.isEmailValid,
            isLoginEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}

/**
 * 邮箱验证码登录页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun SmsLoginScreenPreviewDark(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme(darkTheme = true) {
        SmsLoginScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            isEmailValid = form.isEmailValid,
            isLoginEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}
