package com.joker.defthand.feature.user.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.user.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.user.api.repository.UserInfoRepository
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.request.BindEmailRequest
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.user.api.state.UserState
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
import com.joker.defthand.feature.user.api.R as UserRes

/**
 * 绑定邮箱 ViewModel
 *
 * @param userInfoRepository 用户信息仓库
 * @param authRepository 认证仓库
 * @param appState 全局用户状态
 * @author Joker.X
 */
@HiltViewModel
class BindEmailViewModel @Inject constructor(
    private val userInfoRepository: UserInfoRepository,
    private val authRepository: AuthRepository,
    private val appState: UserState
) : BaseViewModel() {

    /**
     * 邮箱输入
     */
    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email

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
     * 绑定按钮是否可用
     */
    val isBindEnabled: StateFlow<Boolean> = combine(_email, _verificationCode) { email, code ->
        ValidationUtil.isValidEmail(email) && code.isNotEmpty()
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
     * 执行绑定邮箱操作
     *
     * @author Joker.X
     */
    fun bindEmail() {
        if (!ValidationUtil.isValidEmail(_email.value)) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        if (_verificationCode.value.isEmpty()) {
            AppSnackbar.show(CoreRes.string.invalid_verification_code)
            return
        }

        val params = BindEmailRequest(email = email.value, code = verificationCode.value)
        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = userInfoRepository.bindEmail(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(UserRes.string.bind_email_success)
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
