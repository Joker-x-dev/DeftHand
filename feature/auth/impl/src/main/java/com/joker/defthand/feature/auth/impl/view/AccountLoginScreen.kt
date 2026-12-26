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
import com.joker.defthand.feature.auth.api.form.AccountField
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.feature.auth.impl.viewmodel.AccountLoginViewModel
import com.joker.defthand.feature.common.api.navigation.CommonNavigator

/**
 * 账号密码登录路由
 *
 * @param viewModel 账号密码登录 ViewModel
 * @author Joker.X
 */
@Composable
internal fun AccountLoginRoute(
    viewModel: AccountLoginViewModel = hiltViewModel()
) {
    // 账号输入由当前页面的表单会话持有。
    val draft by viewModel.draft.collectAsState()
    // 当前操作涉及的字段错误。
    val errors by viewModel.errors.collectAsState()
    // 请求期间锁定输入和重复点击。
    val pending by viewModel.pending.collectAsState()
    AccountLoginScreen(
        errors = errors,
        pending = pending,
        account = draft.email,
        password = draft.password,
        isLoginEnabled = draft.hasInput() && !pending,
        onAccountChange = viewModel::updateAccount,
        onPasswordChange = viewModel::updatePassword,
        onLoginClick = viewModel::login,
    )
}

/**
 * 账号密码登录页
 *
 * @param errors 字段错误资源
 * @param pending 请求锁
 * @param account 账号
 * @param password 密码
 * @param isLoginEnabled 登录按钮是否启用
 * @param onAccountChange 账号变更回调
 * @param onPasswordChange 密码变更回调
 * @param onLoginClick 登录按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun AccountLoginScreen(
    errors: Map<AccountField, Int> = emptyMap(),
    pending: Boolean = false,
    account: String = "",
    password: String = "",
    isLoginEnabled: Boolean = false,
    onAccountChange: (String) -> Unit = {},
    onPasswordChange: (String) -> Unit = {},
    onLoginClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(AuthRes.string.welcome_login),
        onBackClick = { navigateBack() },
    ) {
        EmailInputField(
            email = account,
            enabled = !pending,
            error = errors[AccountField.Email],
            onEmailChange = onAccountChange,
            placeholder = stringResource(CoreRes.string.email_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(42.dp))

        PasswordInputField(
            password = password,
            enabled = !pending,
            error = errors[AccountField.Password],
            onPasswordChange = onPasswordChange,
            placeholder = stringResource(AuthRes.string.password_hint),
            nextAction = ImeAction.Done,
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
            messageText = stringResource(AuthRes.string.go_register),
            actionText = stringResource(AuthRes.string.forgot_password),
            onCancelClick = { AuthNavigator.toRegister() },
            onActionClick = { AuthNavigator.toResetPassword() },
            divider = true,
        )
    }
}

/**
 * 账号密码登录页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun AccountLoginScreenPreview(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme {
        AccountLoginScreen(
            account = form.email,
            password = form.password,
            isLoginEnabled = form.isSubmitEnabled,
        )
    }
}

/**
 * 账号密码登录页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun AccountLoginScreenPreviewDark(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme(darkTheme = true) {
        AccountLoginScreen(
            account = form.email,
            password = form.password,
            isLoginEnabled = form.isSubmitEnabled,
        )
    }
}
