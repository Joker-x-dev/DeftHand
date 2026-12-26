package com.joker.defthand.feature.user.impl.view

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
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.feature.auth.api.component.AnimatedAuthPage
import com.joker.defthand.feature.auth.api.component.EmailInputField
import com.joker.defthand.feature.auth.api.component.VerificationCodeField
import com.joker.defthand.feature.auth.api.form.AccountField
import com.joker.defthand.feature.user.api.R as UserRes
import com.joker.defthand.feature.user.impl.viewmodel.BindEmailViewModel

/**
 * 绑定邮箱路由
 *
 * @param viewModel 绑定邮箱 ViewModel
 * @author Joker.X
 */
@Composable
internal fun BindEmailRoute(
    viewModel: BindEmailViewModel = hiltViewModel()
) {
    // 账号输入由当前页面的表单会话持有。
    val draft by viewModel.draft.collectAsState()
    // 当前操作涉及的字段错误。
    val errors by viewModel.errors.collectAsState()
    // 请求期间锁定输入和重复点击。
    val pending by viewModel.pending.collectAsState()
    // 发码倒计时。
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()
    BindEmailScreen(
        errors = errors,
        pending = pending,
        email = draft.email,
        verificationCode = draft.code,
        canRequestCode = draft.email.isNotEmpty(),
        isBindEnabled = draft.hasInput() && !pending,
        countdownSeconds = countdownSeconds,
        onEmailChange = viewModel::updateEmail,
        onVerificationCodeChange = viewModel::updateVerificationCode,
        onSendVerificationCode = viewModel::onSendCodeButtonClick,
        onBindClick = viewModel::bindEmail,
    )
}

/**
 * 绑定邮箱页
 *
 * @param errors 字段错误资源
 * @param pending 请求锁
 * @param email 邮箱
 * @param verificationCode 验证码
 * @param canRequestCode 是否可请求验证码
 * @param isBindEnabled 绑定按钮是否可用
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param onEmailChange 邮箱变更回调
 * @param onVerificationCodeChange 验证码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param onBindClick 绑定按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun BindEmailScreen(
    errors: Map<AccountField, Int> = emptyMap(),
    pending: Boolean = false,
    email: String = "",
    verificationCode: String = "",
    canRequestCode: Boolean = false,
    isBindEnabled: Boolean = false,
    countdownSeconds: Int = 0,
    onEmailChange: (String) -> Unit = {},
    onVerificationCodeChange: (String) -> Unit = {},
    onSendVerificationCode: () -> Unit = {},
    onBindClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(UserRes.string.bind_email_title),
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
            nextAction = ImeAction.Done,
            isPhoneValid = canRequestCode,
            countdownSeconds = countdownSeconds,
        )

        SpaceVerticalXLarge()

        AppButton(text = stringResource(UserRes.string.submit),
            onClick = onBindClick,
            enabled = isBindEnabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 绑定邮箱页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun BindEmailScreenPreview(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme {
        BindEmailScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            canRequestCode = form.isEmailValid,
            isBindEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}

/**
 * 绑定邮箱页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun BindEmailScreenPreviewDark(
    // 表单输入覆盖空表单、已填写可提交与验证码倒计时三种状态。
    @PreviewParameter(FormPreviewStateParameterProvider::class) form: FormPreviewState,
) {
    AppTheme(darkTheme = true) {
        BindEmailScreen(
            email = form.email,
            verificationCode = form.verificationCode,
            canRequestCode = form.isEmailValid,
            isBindEnabled = form.isSubmitEnabled,
            countdownSeconds = form.countdownSeconds,
        )
    }
}
