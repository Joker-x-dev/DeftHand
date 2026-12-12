package com.joker.defthand.feature.auth.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.request.ResetPasswordRequest
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.foundation.util.validation.ValidationUtil
import com.joker.defthand.feature.auth.api.component.showCaptchaDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 找回密码 ViewModel
 *
 * @param authRepository 认证仓库
 * @author Joker.X
 */
@HiltViewModel
class ResetPasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : BaseViewModel() {

    /**
     * 邮箱输入
     */
    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email

    /**
     * 新密码输入
     */
    private val _newPassword = MutableStateFlow("")
    val newPassword: StateFlow<String> = _newPassword

    /**
     * 确认密码输入
     */
    private val _confirmPassword = MutableStateFlow("")
    val confirmPassword: StateFlow<String> = _confirmPassword

    /**
     * 验证码输入
     */
    private val _verificationCode = MutableStateFlow("")
    val verificationCode: StateFlow<String> = _verificationCode

    /**
     * 邮箱是否有效
     */
    val isEmailValid: StateFlow<Boolean> = _email.map { email ->
        ValidationUtil.isValidEmail(email)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 重置密码按钮是否可用
     */
    val isResetEnabled: StateFlow<Boolean> = combine(
        _email, _verificationCode, _newPassword, _confirmPassword
    ) { email, code, newPwd, confirmPwd ->
        ValidationUtil.isValidEmail(email) &&
                code.isNotEmpty() &&
                newPwd.isNotEmpty() &&
                confirmPwd.isNotEmpty() &&
                newPwd == confirmPwd
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 验证码发送倒计时剩余秒数
     */
    private val _countdownSeconds = MutableStateFlow(0)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds

    /**
     * 更新邮箱输入
     *
     * @param value 邮箱值
     * @author Joker.X
     */
    fun updateEmail(value: String) {
        _email.value = value
    }

    /**
     * 更新新密码输入
     *
     * @param value 新密码值
     * @author Joker.X
     */
    fun updateNewPassword(value: String) {
        _newPassword.value = value
    }

    /**
     * 更新确认密码输入
     *
     * @param value 确认密码值
     * @author Joker.X
     */
    fun updateConfirmPassword(value: String) {
        _confirmPassword.value = value
    }

    /**
     * 更新验证码输入
     *
     * @param value 验证码值
     * @author Joker.X
     */
    fun updateVerificationCode(value: String) {
        _verificationCode.value = value
    }

    /**
     * 点击发送验证码：校验邮箱后拉取图形验证码并弹出验证码输入对话框
     *
     * @author Joker.X
     */
    fun onSendCodeButtonClick() {
        if (!ValidationUtil.isValidEmail(_email.value)) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        fetchCaptcha { captcha -> openCaptchaDialog(captcha) }
    }

    /**
     * 打开图形验证码输入对话框
     *
     * @param captcha 当前验证码数据
     * @author Joker.X
     */
    private fun openCaptchaDialog(captcha: Captcha) {
        showCaptchaDialog(
            captcha = captcha,
            onConfirm = { code -> sendVerificationCode(captcha, code) },
            onRefresh = { fetchCaptcha { openCaptchaDialog(it) } },
        )
    }

    /**
     * 发送邮箱验证码
     *
     * @param captcha 当前验证码数据
     * @param imageCode 用户输入的图形验证码
     * @author Joker.X
     */
    private fun sendVerificationCode(captcha: Captcha, imageCode: String) {
        val params = mapOf(
            "email" to email.value,
            "captchaId" to captcha.captchaId,
            "code" to imageCode
        )
        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = authRepository.getSmsCode(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(CoreRes.string.verification_code_sent)
                    startCountdown()
                }
            }
        )
    }

    /**
     * 启动验证码发送倒计时，默认 60 秒
     *
     * @author Joker.X
     */
    private fun startCountdown() {
        viewModelScope.launch {
            _countdownSeconds.value = 60
            while (_countdownSeconds.value > 0) {
                delay(1000)
                _countdownSeconds.value -= 1
            }
        }
    }

    /**
     * 执行重置密码操作
     *
     * @author Joker.X
     */
    fun resetPassword() {
        if (!ValidationUtil.isValidEmail(_email.value)) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        if (_verificationCode.value.isEmpty()) {
            AppSnackbar.show(CoreRes.string.invalid_verification_code)
            return
        }
        if (_newPassword.value != _confirmPassword.value) {
            AppSnackbar.show(CoreRes.string.password_mismatch)
            return
        }

        val params = ResetPasswordRequest(
            email = email.value,
            smsCode = verificationCode.value,
            password = newPassword.value,
            confirmPassword = confirmPassword.value
        )

        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = authRepository.resetPassword(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(AuthRes.string.reset_password_success)
                    navigateBack()
                }
            }
        )
    }

    /**
     * 获取图形验证码
     *
     * @param onSuccess 获取成功回调
     * @author Joker.X
     */
    private fun fetchCaptcha(onSuccess: (Captcha) -> Unit) {
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = authRepository.getCaptcha().asResult(),
            onData = { captcha -> onSuccess(captcha) }
        )
    }
}
