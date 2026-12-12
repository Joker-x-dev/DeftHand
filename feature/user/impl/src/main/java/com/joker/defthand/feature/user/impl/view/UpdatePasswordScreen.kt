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
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.user.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.component.StartRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.auth.api.component.*
import com.joker.defthand.feature.user.impl.viewmodel.UpdatePasswordViewModel
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.user.api.R as UserRes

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
    // 收集旧密码输入
    val oldPassword by viewModel.oldPassword.collectAsState()
    // 收集新密码输入
    val newPassword by viewModel.newPassword.collectAsState()
    // 收集确认密码输入
    val confirmPassword by viewModel.confirmPassword.collectAsState()
    // 收集验证码输入
    val verificationCode by viewModel.verificationCode.collectAsState()
    // 收集是否已设置密码
    val hasPassword by viewModel.hasPassword.collectAsState()
    // 收集更新按钮启用状态
    val isUpdateEnabled by viewModel.isUpdateEnabled.collectAsState()
    // 收集验证码发送倒计时
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()

    UpdatePasswordScreen(
        oldPassword = oldPassword,
        newPassword = newPassword,
        confirmPassword = confirmPassword,
        verificationCode = verificationCode,
        hasPassword = hasPassword,
        isUpdateEnabled = isUpdateEnabled,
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
        if (hasPassword) {
            PasswordInputField(
                password = oldPassword,
                onPasswordChange = onOldPasswordChange,
                placeholder = stringResource(UserRes.string.old_password_hint),
                nextAction = ImeAction.Next,
            )

            Spacer(modifier = Modifier.height(30.dp))
        }

        PasswordInputField(
            password = newPassword,
            onPasswordChange = onNewPasswordChange,
            placeholder = stringResource(UserRes.string.new_password_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        PasswordInputField(
            password = confirmPassword,
            onPasswordChange = onConfirmPasswordChange,
            placeholder = stringResource(UserRes.string.confirm_new_password_hint),
            nextAction = ImeAction.Next,
        )

        Spacer(modifier = Modifier.height(30.dp))

        VerificationCodeField(
            verificationCode = verificationCode,
            onVerificationCodeChange = onVerificationCodeChange,
            onSendVerificationCode = onSendVerificationCode,
            placeholder = stringResource(CoreRes.string.verification_code),
            nextAction = ImeAction.Done,
            isPhoneValid = true,
            countdownSeconds = countdownSeconds,
        )

        SpaceVerticalMedium()

        // 两次密码不一致提示
        if (newPassword.isNotEmpty() && confirmPassword.isNotEmpty() && newPassword != confirmPassword) {
            StartRow {
                AppText(
                    text = stringResource(CoreRes.string.password_mismatch),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                )
            }
        }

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
