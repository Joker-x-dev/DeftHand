package com.joker.defthand.feature.auth.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.auth.api.repository.CredentialStoreRepository
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.user.api.state.UserState
import com.joker.defthand.core.foundation.util.validation.ValidationUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 账号密码登录 ViewModel
 *
 * @param appState 全局用户状态
 * @param authRepository 认证仓库
 * @param credentialStoreRepository 登录凭证仓库，负责记住账号密码
 * @author Joker.X
 */
@HiltViewModel
class AccountLoginViewModel @Inject constructor(
    private val appState: UserState,
    private val authRepository: AuthRepository,
    private val credentialStoreRepository: CredentialStoreRepository
) : BaseViewModel() {

    /**
     * 账号输入
     */
    private val _account = MutableStateFlow("")
    val account: StateFlow<String> = _account

    /**
     * 密码输入
     */
    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password

    init {
        // 加载已保存的账号和密码
        loadSavedCredentials()
    }

    /**
     * 登录按钮是否可用
     */
    val isLoginEnabled: StateFlow<Boolean> = _account.combine(_password) { account, password ->
        ValidationUtil.isValidEmail(account) && ValidationUtil.isValidPassword(password)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 更新账号输入
     *
     * @param value 账号值
     * @author Joker.X
     */
    fun updateAccount(value: String) {
        _account.value = value
    }

    /**
     * 更新密码输入
     *
     * @param value 密码值
     * @author Joker.X
     */
    fun updatePassword(value: String) {
        _password.value = value
    }

    /**
     * 执行登录操作
     *
     * @author Joker.X
     */
    fun login() {
        if (!ValidationUtil.isValidEmail(_account.value)) {
            AppSnackbar.show(CoreRes.string.invalid_email)
            return
        }
        if (!ValidationUtil.isValidPassword(_password.value)) {
            AppSnackbar.show(CoreRes.string.invalid_password)
            return
        }

        val params = mapOf(
            "email" to account.value,
            "password" to password.value
        )

        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = authRepository.loginByPassword(params).asResult(),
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
            // 保存账号与密码，便于下次自动填充
            saveCredentials(_account.value, _password.value)
            AppSnackbar.show(AuthRes.string.login_success)
            appState.updateAuth(authData)
            appState.refreshUserInfo()
            // 依次关闭账号密码登录页与登录主页
            navigateBack()
            navigateBack()
        }
    }

    /**
     * 加载本地记住的账号与密码
     *
     * @author Joker.X
     */
    private fun loadSavedCredentials() {
        viewModelScope.launch {
            val remembered = credentialStoreRepository.readRemembered()
            // 读取是异步的，用户可能已先一步输入，只填充仍为空的字段，避免覆盖输入。
            if (remembered.account.isNotEmpty()) {
                _account.update { it.ifEmpty { remembered.account } }
            }
            if (remembered.password.isNotEmpty()) {
                _password.update { it.ifEmpty { remembered.password } }
            }
        }
    }

    /**
     * 保存账号与密码到本地
     *
     * @param email 邮箱
     * @param password 密码
     * @author Joker.X
     */
    private fun saveCredentials(email: String, password: String) {
        viewModelScope.launch {
            credentialStoreRepository.saveRememberedAccount(email)
            credentialStoreRepository.saveRememberedPassword(password)
        }
    }
}
