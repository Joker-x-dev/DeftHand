package com.joker.defthand.feature.user.impl.viewmodel

import android.app.Activity
import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.user.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.sdk.auth.QqAuthClient
import com.joker.defthand.core.sdk.auth.QqAuthResult
import com.joker.defthand.feature.rule.api.repository.RuleLogRepository
import com.joker.defthand.feature.user.api.repository.UserInfoRepository
import com.joker.defthand.feature.user.api.model.User
import com.joker.defthand.core.model.request.BindQqRequest
import com.joker.defthand.core.model.request.UpdatePersonInfoRequest
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.user.api.navigation.UserNavigator
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.user.api.state.UserState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.user.api.R as UserRes

/**
 * 个人中心 ViewModel
 *
 * @param userInfoRepository 用户信息仓库
 * @param logRepository 规则记录仓库，注销账号时清理本机记录缓存
 * @param appState 全局用户状态
 * @author Joker.X
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userInfoRepository: UserInfoRepository,
    private val logRepository: RuleLogRepository,
    private val appState: UserState,
    private val qqAuthClient: QqAuthClient,
) : BaseViewModel() {

    /**
     * QQ 授权结果监听任务
     */
    private var qqLoginJob: Job? = null

    /**
     * 用户登录状态
     */
    val isLoggedIn: StateFlow<Boolean> = appState.isLoggedIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * 用户信息
     */
    val userInfo: StateFlow<User?> = appState.userInfo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        // 已登录但本地无用户信息时，主动刷新一次
        viewModelScope.launch {
            if (isLoggedIn.value && userInfo.value == null) {
                appState.refreshUserInfo()
            }
        }
    }

    /**
     * 展示退出登录确认对话框
     *
     * @author Joker.X
     */
    fun showLogoutConfirmDialog() {
        AppDialogState.confirm(
            summary = AppDialogState.resolveString(UserRes.string.profile_logout_confirm),
            onConfirm = ::logout
        )
    }

    /**
     * 退出登录
     *
     * @author Joker.X
     */
    private fun logout() {
        viewModelScope.launch {
            appState.logout()
            navigateBack()
        }
    }

    /**
     * 展示注销账号确认对话框
     *
     * 注销不可恢复，确认框先说明账号资料、发布内容与本机登录状态的清除范围。
     *
     * @author Joker.X
     */
    fun showDeleteAccountConfirmDialog() {
        AppDialogState.confirm(
            title = AppDialogState.resolveString(UserRes.string.delete_account),
            summary = AppDialogState.resolveString(UserRes.string.profile_delete_confirm_message),
            confirmText = AppDialogState.resolveString(UserRes.string.profile_delete_confirm_action),
            onConfirm = ::deleteAccount,
        )
    }

    /**
     * 注销账号
     *
     * 接口成功后才清除本地登录态与记录缓存，随后返回上一页并进入登录页；
     * 接口失败时保留当前登录态，由统一结果处理提示错误。
     *
     * @author Joker.X
     */
    private fun deleteAccount() {
        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = userInfoRepository.logoff().asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    viewModelScope.launch {
                        // 清除登录态与账号相关的本机记录缓存
                        appState.logout()
                        logRepository.clearTriggerRecords()
                        logRepository.clearActivityRecords()
                        logRepository.clearA11yEventRecords()
                        AppSnackbar.show(UserRes.string.profile_delete_success)
                        navigateBack()
                        AuthNavigator.toLogin()
                    }
                }
            }
        )
    }

    /**
     * 点击修改密码，未绑定邮箱时提示并跳转绑定
     *
     * @author Joker.X
     */
    fun onUpdatePasswordClick() {
        if (userInfo.value?.email.isNullOrEmpty()) {
            AppSnackbar.show(UserRes.string.please_bind_email_first)
            UserNavigator.toBindEmail()
        } else {
            UserNavigator.toUpdatePassword()
        }
    }

    /**
     * 点击昵称，通过全局输入对话框修改昵称
     *
     * @author Joker.X
     */
    fun onNicknameClick() {
        AppDialogState.input(
            title = AppDialogState.resolveString(UserRes.string.profile_edit_nickname),
            label = AppDialogState.resolveString(UserRes.string.enter_nickname),
            initialValue = userInfo.value?.nickName.orEmpty(),
            maxLength = 20,
            onConfirm = ::updateNickname,
        )
    }

    /**
     * 确认修改昵称
     *
     * @param nickname 新昵称
     * @author Joker.X
     */
    fun updateNickname(nickname: String) {
        if (nickname.isBlank()) {
            AppSnackbar.show(UserRes.string.nickname_cannot_be_empty)
            return
        }

        val params = UpdatePersonInfoRequest(nickName = nickname.trim())
        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = userInfoRepository.updatePersonInfo(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(UserRes.string.nickname_update_success)
                    appState.refreshUserInfo()
                }
            }
        )
    }

    /**
     * 启动 QQ 授权并绑定
     *
     * @param activity 当前 Activity 实例
     * @author Joker.X
     */
    fun startQQBind(activity: Activity) {
        try {
            qqLoginJob?.cancel()
            qqAuthClient.startAuth(activity)
            qqLoginJob = viewModelScope.launch {
                qqAuthClient.authResult.collect { result ->
                    when (result) {
                        is QqAuthResult.Success -> {
                            bindQQ(result.accessToken, result.openId)
                            qqAuthClient.clearResult()
                        }

                        is QqAuthResult.Error -> {
                            AppSnackbar.show(UserRes.string.bind_qq_failed)
                            qqAuthClient.clearResult()
                        }

                        is QqAuthResult.Cancel -> {
                            AppSnackbar.show(UserRes.string.bind_qq_cancelled)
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
     * 调用后端绑定 QQ 接口
     *
     * @param accessToken QQ 授权返回的访问令牌
     * @param openId QQ 授权返回的用户唯一标识
     * @author Joker.X
     */
    private fun bindQQ(accessToken: String, openId: String) {
        val params = BindQqRequest(accessToken = accessToken, openId = openId)
        ResultHandler.handleResult(
            scope = viewModelScope,
            flow = userInfoRepository.bindQq(params).asResult(),
            onSuccess = { response ->
                if (response.isSucceeded) {
                    AppSnackbar.show(UserRes.string.bind_qq_success)
                    appState.refreshUserInfo()
                }
            }
        )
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
