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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.feature.auth.api.component.AnimatedAuthPage
import com.joker.defthand.feature.auth.api.component.PasswordInputField
import com.joker.defthand.feature.auth.api.component.VerificationCodeField
import com.joker.defthand.feature.auth.api.form.AccountField
import com.joker.defthand.feature.user.api.R as UserRes
import com.joker.defthand.feature.user.impl.viewmodel.UpdatePasswordViewModel

/**
 * 修改密码路由
 *
 * @param viewModel 修改密码 ViewModel
 * @author Joker.X
 */
@Composable
internal fun UpdatePasswordRoute(
    viewModel: UpdatePasswordViewModel = hiltViewModel()
) {
    // 账号输入由当前页面的表单会话持有。
    val draft by viewModel.draft.collectAsState()
    // 当前操作涉及的字段错误。
    val errors by viewModel.errors.collectAsState()
    // 请求期间锁定输入和重复点击。
    val pending by viewModel.pending.collectAsState()
    // 已设置密码时展示旧密码输入。
    val hasPassword by viewModel.hasPassword.collectAsState()
    // 发码倒计时。
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()
    UpdatePasswordScreen(
        errors = errors,
        pending = pending,
        oldPassword = draft.oldPassword,
        newPassword = draft.password,
        confirmPassword = draft.confirmation,
        verificationCode = draft.code,
        hasPassword = hasPassword,
        isUpdateEnabled = draft.hasInput() && !pending,
        countdownSeconds = countdownSeconds,
        onOldPasswordChange = viewModel::updateOldPassword,
        onNewPasswordChange = viewModel::updateNewPassword,
        onConfirmPasswordChange = viewModel::updateConfirmPassword,
        onVerificationCodeChange = viewModel::updateVerificationCode,
        onSendVerificationCode = viewModel::onSendCodeButtonClick,
        onUpdatePasswordClick = viewModel::updatePassword,
    )
}

/**
 * 修改密码页
 *
 * @param errors 字段错误资源
 * @param pending 请求锁
 * @param oldPassword 旧密码
 * @param newPassword 新密码
 * @param confirmPassword 确认新密码
 * @param verificationCode 验证码
 * @param hasPassword 当前用户是否已设置密码
 * @param isUpdateEnabled 更新按钮是否可用
 * @param countdownSeconds 验证码发送倒计时剩余秒数
 * @param onOldPasswordChange 旧密码变更回调
 * @param onNewPasswordChange 新密码变更回调
 * @param onConfirmPasswordChange 确认密码变更回调
 * @param onVerificationCodeChange 验证码变更回调
 * @param onSendVerificationCode 发送验证码回调
 * @param onUpdatePasswordClick 更新密码按钮点击回调
 * @author Joker.X
 */
@Composable
internal fun UpdatePasswordScreen(
    errors: Map<AccountField, Int> = emptyMap(),
    pending: Boolean = false,
    oldPassword: String = "",
    newPassword: String = "",
    confirmPassword: String = "",
    verificationCode: String = "",
    hasPassword: Boolean = false,
    isUpdateEnabled: Boolean = false,
    countdownSeconds: Int = 0,
    onOldPasswordChange: (String) -> Unit = {},
    onNewPasswordChange: (String) -> Unit = {},
    onConfirmPasswordChange: (String) -> Unit = {},
    onVerificationCodeChange: (String) -> Unit = {},
    onSendVerificationCode: () -> Unit = {},
    onUpdatePasswordClick: () -> Unit = {},
) {
    AnimatedAuthPage(
        title = stringResource(UserRes.string.update_password_title),
        onBackClick = { navigateBack() },
    ) {
        // 旧密码输入，仅在已设置密码时展示
        AppExpandableGroupContent(expanded = hasPassword) {
            PasswordInputField(
                password = oldPassword,
                enabled = !pending,
                error = errors[AccountField.OldPassword],
                onPasswordChange = onOldPasswordChange,
                placeholder = stringResource(UserRes.string.old_password_hint),
                nextAction = ImeAction.Next,
            )

            Spacer(modifier = Modifier.height(30.dp))
        }

        PasswordInputField(
            password = newPassword,
            enabled = !pending,
            error = errors[AccountField.Password],
            onPasswordChange = onNewPasswordChange,
            placeholder = stringResource(UserRes.string.new_password_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = confirmPassword,
            enabled = !pending,
            error = errors[AccountField.Confirmation],
            onPasswordChange = onConfirmPasswordChange,
            placeholder = stringResource(UserRes.string.confirm_new_password_hint),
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
            isPhoneValid = true,
            countdownSeconds = countdownSeconds,
        )

        SpaceVerticalMedium()

        SpaceVerticalXLarge()

        AppButton(text = stringResource(UserRes.string.submit),
            onClick = onUpdatePasswordClick,
            enabled = isUpdateEnabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 修改密码页浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun UpdatePasswordScreenPreview() {
    AppTheme {
        UpdatePasswordScreen(hasPassword = true)
    }
}

/**
 * 修改密码页深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun UpdatePasswordScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        UpdatePasswordScreen(hasPassword = true)
    }
}
