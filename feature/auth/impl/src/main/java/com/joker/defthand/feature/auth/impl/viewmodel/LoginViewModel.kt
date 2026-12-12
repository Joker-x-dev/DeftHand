package com.joker.defthand.feature.auth.impl.viewmodel

import android.app.Activity
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.auth.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.sdk.auth.QqAuthClient
import com.joker.defthand.core.sdk.auth.QqAuthResult
import com.joker.defthand.feature.auth.api.repository.AuthRepository
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.core.model.request.QQLoginRequest
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.user.api.state.UserState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes

/**
 * 登录主页 ViewModel
 *
 * @param appState 全局用户状态
 * @param authRepository 认证仓库
 * @author Joker.X
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val appState: UserState,
    private val authRepository: AuthRepository,
    private val qqAuthClient: QqAuthClient,
) : BaseViewModel() {

    /**
     * QQ 授权结果监听任务
     */
    private var qqLoginJob: Job? = null

    /**
     * 启动 QQ 登录
     *
     * @param activity 当前 Activity 实例
     * @author Joker.X
     */
    fun startQQLogin(activity: Activity) {
        try {
            // 取消之前的监听，避免重复收集
            qqLoginJob?.cancel()
            qqAuthClient.startAuth(activity)
            qqLoginJob = viewModelScope.launch {
                qqAuthClient.authResult.collect { result ->
                    when (result) {
                        is QqAuthResult.Success -> {
                            // QQ 授权成功，调用后端登录接口
                            qqLoginSuccess(result.accessToken, result.openId)
                            qqAuthClient.clearResult()
                        }

                        is QqAuthResult.Error -> {
                            AppSnackbar.show(AuthRes.string.login_failed)
                            qqAuthClient.clearResult()
                        }

                        is QqAuthResult.Cancel -> {
                            AppSnackbar.show(AuthRes.string.login_cancelled)
                            qqAuthClient.clearResult()
                        }

                        else -> Unit
                    }
                }
            }
        } catch (_: Exception) {
            AppSnackbar.show(CoreRes.string.start_qq_login_failed)
        }
    }

    /**
     * 调用后端 QQ 登录接口
     *
     * @param accessToken QQ 授权返回的访问令牌
     * @param openId QQ 授权返回的用户唯一标识
     * @author Joker.X
     */
    private fun qqLoginSuccess(accessToken: String, openId: String) {
        val params = QQLoginRequest(accessToken = accessToken, openId = openId)
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = authRepository.loginByQqApp(params).asResult(),
            onData = { authData -> loginSuccess(authData) }
        )
    }

    /**
     * 登录成功统一处理
     *
     * @param authData 登录成功返回的认证数据
     * @author Joker.X
     */
    fun loginSuccess(authData: Auth) {
        viewModelScope.launch {
            AppSnackbar.show(AuthRes.string.login_success)
            appState.updateAuth(authData)
            appState.refreshUserInfo()
            navigateBack()
        }
    }

    /**
     * 微信登录点击，当前仅提示暂未开放
     *
     * @author Joker.X
     */
    fun onWechatLoginClick() {
        AppSnackbar.show(AuthRes.string.third_party_login_only_qq)
    }

    /**
     * 支付宝登录点击，当前仅提示暂未开放
     *
     * @author Joker.X
     */
    fun onAlipayLoginClick() {
        AppSnackbar.show(AuthRes.string.third_party_login_only_qq)
    }

    /**
     * ViewModel 销毁时清理 QQ 授权监听
     *
     * @author Joker.X
     */
    override fun onCleared() {
        super.onCleared()
        qqLoginJob?.cancel()
    }
}
