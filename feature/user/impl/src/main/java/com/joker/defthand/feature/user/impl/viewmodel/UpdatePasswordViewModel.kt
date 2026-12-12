package com.joker.defthand.feature.user.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.user.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.user.api.repository.UserInfoRepository
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.request.UpdatePasswordRequest
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.user.api.state.UserState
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
import com.joker.defthand.feature.user.api.R as UserRes

/**
 * 修改密码 ViewModel
 *
 * @param userInfoRepository 用户信息仓库
 * @param authRepository 认证仓库
 * @param appState 全局用户状态
 * @author Joker.X
 */
@HiltViewModel
class UpdatePasswordViewModel @Inject constructor(
    private val userInfoRepository: UserInfoRepository,
    private val authRepository: AuthRepository,
    private val appState: UserState
) : BaseViewModel() {

    /**
     * 旧密码输入
     */
    private val _oldPassword = MutableStateFlow("")
    val oldPassword: StateFlow<String> = _oldPassword

    /**
     * 新密码输入
     */
    private val _newPassword = MutableStateFlow("")
    val newPassword: StateFlow<String> = _newPassword

    /**
     * 确认新密码输入
     */
    private val _confirmPassword = MutableStateFlow("")
    val confirmPassword: StateFlow<String> = _confirmPassword

    /**
     * 验证码输入
     */
    private val _verificationCode = MutableStateFlow("")
    val verificationCode: StateFlow<String> = _verificationCode

    /**
     * 当前用户是否已设置密码
     * 后端以星号掩码返回密码，非空表示已设置
     */
    val hasPassword: StateFlow<Boolean> = appState.userInfo.map { userInfo ->
        !userInfo?.password.isNullOrEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 更新密码按钮是否可用
     */
    val isUpdateEnabled: StateFlow<Boolean> = combine(
        _oldPassword, _newPassword, _confirmPassword, _verificationCode, hasPassword
    ) { oldPwd, newPwd, confirmPwd, code, hasPwd ->
        val oldPwdValid = !hasPwd || oldPwd.isNotEmpty()
        oldPwdValid &&
                newPwd.isNotEmpty() &&
                confirmPwd.isNotEmpty() &&
                newPwd == confirmPwd &&
                code.isNotEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 验证码发送倒计时剩余秒数
     */
    private val _countdownSeconds = MutableStateFlow(0)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds

    /**
     * 更新旧密码输入
     *
     * @param value 旧密码值
     * @author Joker.X
     */
    fun updateOldPassword(value: String) {
        _oldPassword.value = value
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
     * 点击发送验证码：校验已绑定邮箱后拉取图形验证码并弹出验证码输入对话框
     *
     * @author Joker.X
     */
    fun onSendCodeButtonClick() {
        val email = appState.userInfo.value?.email
        if (email.isNullOrEmpty()) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        fetchCaptcha { captcha -> openCaptchaDialog(email, captcha) }
    }

    /**
     * 打开图形验证码输入对话框
     *
     * @param email 收件邮箱
     * @param captcha 当前验证码数据
     * @author Joker.X
     */
    private fun openCaptchaDialog(email: String, captcha: Captcha) {
        showCaptchaDialog(
            captcha = captcha,
            onConfirm = { code -> sendVerificationCode(email, captcha, code) },
            onRefresh = { fetchCaptcha { openCaptchaDialog(email, it) } },
        )
    }

    /**
     * 发送邮箱验证码
     *
     * @param email 收件邮箱
     * @param captcha 当前验证码数据
     * @param imageCode 用户输入的图形验证码
     * @author Joker.X
     */
    private fun sendVerificationCode(email: String, captcha: Captcha, imageCode: String) {
        val params = mapOf(
            "email" to email,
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
     * 执行修改密码操作
     *
     * @author Joker.X
     */
    fun updatePassword() {
        if (_verificationCode.value.isEmpty()) {
            AppSnackbar.show(CoreRes.string.invalid_verification_code)
            return
        }
        if (_newPassword.value != _confirmPassword.value) {
            AppSnackbar.show(CoreRes.string.password_mismatch)
            return
        }

        val hasPwd = !appState.userInfo.value?.password.isNullOrEmpty()
        if (hasPwd && _oldPassword.value.isEmpty()) {
            AppSnackbar.show(CoreRes.string.invalid_password)
            return
        }

        val params = UpdatePasswordRequest(
            oldPassword = _oldPassword.value.ifEmpty { null },
            newPassword = _newPassword.value,
            confirmPassword = _confirmPassword.value,
            code = _verificationCode.value
        )

        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = userInfoRepository.updatePassword(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(UserRes.string.update_password_success)
                    appState.refreshUserInfo()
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
