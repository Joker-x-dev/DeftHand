package com.joker.defthand.feature.auth.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.auth.api.repository.CredentialStoreRepository
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 邮箱验证码登录 ViewModel
 *
 * @param appState 全局用户状态
 * @param authRepository 认证仓库
 * @param credentialStoreRepository 登录凭证仓库，短信登录只记住账号
 * @author Joker.X
 */
@HiltViewModel
class SmsLoginViewModel @Inject constructor(
    private val appState: UserState,
    private val authRepository: AuthRepository,
    private val credentialStoreRepository: CredentialStoreRepository
) : BaseViewModel() {

    /**
     * 邮箱输入
     */
    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email

    init {
        // 加载已保存的邮箱
        loadSavedEmail()
    }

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
     * 登录按钮是否可用
     */
    val isLoginEnabled: StateFlow<Boolean> = _email.combine(_verificationCode) { email, code ->
        ValidationUtil.isValidEmail(email) && ValidationUtil.isValidSmsCode(code)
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
     * 执行邮箱验证码登录
     *
     * @author Joker.X
     */
    fun login() {
        if (!ValidationUtil.isValidEmail(_email.value)) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        if (!ValidationUtil.isValidSmsCode(_verificationCode.value)) {
            AppSnackbar.show(CoreRes.string.invalid_verification_code)
            return
        }

        val params = mapOf(
            "email" to email.value,
            "smsCode" to verificationCode.value
        )

        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = authRepository.loginByEmail(params).asResult(),
            onData = { authData -> loginSuccess(authData) }
        )
    }

    /**
     * 登录成功处理
     *
     * @param authData 认证数据
     * @author Joker.X
     */
    private fun loginSuccess(authData: Auth) {
        viewModelScope.launch {
            saveEmail(_email.value)
            AppSnackbar.show(AuthRes.string.login_success)
            appState.updateAuth(authData)
            appState.refreshUserInfo()
            // 依次关闭验证码登录页与登录主页
            navigateBack()
            navigateBack()
        }
    }

    /**
     * 加载本地记住的邮箱
     *
     * @author Joker.X
     */
    private fun loadSavedEmail() {
        viewModelScope.launch {
            val remembered = credentialStoreRepository.readRemembered()
            // 读取是异步的，用户可能已先一步输入，只填充仍为空的字段，避免覆盖输入。
            if (remembered.account.isNotEmpty()) {
                _email.update { it.ifEmpty { remembered.account } }
            }
        }
    }

    /**
     * 记住邮箱
     *
     * 只写入账号，保留账号密码登录已记住的密码。
     *
     * @param email 邮箱
     * @author Joker.X
     */
    private fun saveEmail(email: String) {
        viewModelScope.launch {
            credentialStoreRepository.saveRememberedAccount(email)
        }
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
