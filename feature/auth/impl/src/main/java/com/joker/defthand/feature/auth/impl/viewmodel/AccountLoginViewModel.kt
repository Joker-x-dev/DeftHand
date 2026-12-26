package com.joker.defthand.feature.auth.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.auth.api.R as AuthRes
import com.joker.defthand.feature.auth.api.form.AccountDraft
import com.joker.defthand.feature.auth.api.form.AccountForm
import com.joker.defthand.feature.auth.api.form.AccountTask
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.auth.api.repository.CredentialStoreRepository
import com.joker.defthand.feature.user.api.state.UserState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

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

    /** 独立的账号表单会话，保留底部操作与直接返回。 */
    private val form = AccountForm(AccountTask.PasswordLogin)

    /** 账号输入快照。 */
    val draft = form.draft

    /** 字段校验结果。 */
    val errors = form.errors

    /** 发码与提交共用的操作锁。 */
    val pending = form.pending

    init {
        // 加载已保存的账号和密码
        loadSavedCredentials()
    }

    /**
     * 更新账号输入
     *
     * @param value 账号值
     * @author Joker.X
     */
    fun updateAccount(value: String) {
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
     * 执行登录操作
     *
     * @author Joker.X
     */
    fun login() {
        form.submitAuth(
            scope = viewModelScope,
            request = { snapshot ->
                val params = mapOf(
                    "email" to snapshot.email,
                    "password" to snapshot.password
                )
                authRepository.loginByPassword(params)
            },
            onSuccess = ::loginSuccess,
        )
    }

    /**
     * 登录成功处理
     *
     * @param snapshot 本次登录使用的凭据
     * @param authData 认证数据
     * @author Joker.X
     */
    private suspend fun loginSuccess(authData: Auth, snapshot: AccountDraft) {
        // 保存账号与密码，便于下次自动填充
        saveCredentials(snapshot.email, snapshot.password)
        appState.updateAuth(authData)
        AppSnackbar.show(AuthRes.string.login_success)
        appState.refreshUserInfo()
        // 依次关闭账号密码登录页与登录主页
        navigateBack()
        navigateBack()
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
                form.edit { it.copy(email = it.email.ifEmpty { remembered.account }) }
            }
            if (remembered.password.isNotEmpty()) {
                form.edit { it.copy(password = it.password.ifEmpty { remembered.password }) }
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
