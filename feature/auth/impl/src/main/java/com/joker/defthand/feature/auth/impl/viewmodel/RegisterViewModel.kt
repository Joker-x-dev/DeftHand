package com.joker.defthand.feature.auth.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.auth.api.R as AuthRes
import com.joker.defthand.feature.auth.api.component.showCaptchaDialog
import com.joker.defthand.feature.auth.api.form.AccountForm
import com.joker.defthand.feature.auth.api.form.AccountTask
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.user.api.state.UserState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 用户注册 ViewModel
 *
 * @param appState 全局用户状态
 * @param authRepository 认证仓库
 * @author Joker.X
 */
@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val appState: UserState,
    private val authRepository: AuthRepository
) : BaseViewModel() {

    /** 独立的账号表单会话，保留底部操作与直接返回。 */
    private val form = AccountForm(AccountTask.SetPassword)

    /** 账号输入快照。 */
    val draft = form.draft

    /** 字段校验结果。 */
    val errors = form.errors

    /** 发码与提交共用的操作锁。 */
    val pending = form.pending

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
        form.edit { it.copy(email = value) }
    }

    /**
     * 更新密码输入
     *
     * @param value 密码值
     * @author Joker.X
     */
    fun updatePassword(value: String) {
        form.edit { it.copy(password = value) }
    }

    /**
     * 更新确认密码输入
     *
     * @param value 确认密码值
     * @author Joker.X
     */
    fun updateConfirmPassword(value: String) {
        form.edit { it.copy(confirmation = value) }
    }

    /**
     * 更新验证码输入
     *
     * @param value 验证码值
     * @author Joker.X
     */
    fun updateVerificationCode(value: String) {
        form.edit { it.copy(code = value) }
    }

    /**
     * 点击发送验证码：校验邮箱后拉取图形验证码并弹出验证码输入对话框
     *
     * @author Joker.X
     */
    fun onSendCodeButtonClick() {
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
        if (!form.beginCodeRequest(_countdownSeconds.value)) return
        val params = mapOf(
            "email" to draft.value.email,
            "captchaId" to captcha.captchaId,
            "code" to imageCode
        )
        ResultHandler.handleResult(
            scope = viewModelScope,
            onFinally = form::finishRequest,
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
     * 执行注册操作
     *
     * @author Joker.X
     */
    fun register() {
        form.submitAuth(
            scope = viewModelScope,
            request = { snapshot ->
                val params = mapOf(
                    "email" to snapshot.email,
                    "smsCode" to snapshot.code,
                    "password" to snapshot.password,
                    "confirmPassword" to snapshot.confirmation
                )
                authRepository.register(params)
            },
            onSuccess = { auth, _ -> registerSuccess(auth) },
        )
    }

    /**
     * 注册成功处理
     *
     * @param authData 认证数据
     * @author Joker.X
     */
    private suspend fun registerSuccess(authData: Auth) {
        appState.updateAuth(authData)
        AppSnackbar.show(AuthRes.string.register_success)
        appState.refreshUserInfo()
        navigateBack()
    }

    /**
     * 获取图形验证码
     *
     * @param onSuccess 获取成功回调
     * @author Joker.X
     */
    private fun fetchCaptcha(onSuccess: (Captcha) -> Unit) {
        if (!form.beginCodeRequest(_countdownSeconds.value)) return
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            onFinally = form::finishRequest,
            flow = authRepository.getCaptcha().asResult(),
            onData = { captcha -> onSuccess(captcha) }
        )
    }
}
