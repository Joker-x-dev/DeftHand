package com.joker.defthand.feature.auth.impl.repository

import com.joker.defthand.core.network.interceptor.AuthGateway
import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.navigation.AuthNavigator
import com.joker.defthand.feature.auth.api.network.AuthService
import com.joker.defthand.feature.user.api.state.UserState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import com.joker.defthand.feature.auth.api.repository.AuthStoreRepository

/**
 * 认证网关实现。
 *
 * 把令牌刷新、登录态清理与登录页跳转收敛到认证模块，向 `core` 暴露网关接口。
 *
 * @param authStoreRepository 认证存储仓库
 * @param authService 认证服务接口
 * @param userState 全局用户状态
 * @author Joker.X
 */
@Singleton
class AuthGatewayImpl @Inject internal constructor(
    private val authStoreRepository: AuthStoreRepository,
    private val authService: AuthService,
    private val userState: UserState,
) : AuthGateway {

    /** 当前登录态。 */
    override val isLoggedIn: StateFlow<Boolean> = userState.isLoggedIn

    /** 跳转登录页。 */
    override fun toLogin() {
        AuthNavigator.toLogin()
    }

    /**
     * 读取本地刷新令牌。
     *
     * @return 刷新令牌，未登录时为 null
     * @author Joker.X
     */
    override suspend fun getRefreshToken(): String? = authStoreRepository.getAuth()?.refreshToken

    /**
     * 使用刷新令牌换取新的访问令牌。
     *
     * @param refreshToken 本地刷新令牌
     * @return 刷新是否成功
     * @author Joker.X
     */
    override suspend fun refreshAccessToken(refreshToken: String): Boolean {
        val response: com.joker.defthand.core.model.network.NetworkResponse<Auth> =
            authService.refreshToken(mapOf("refreshToken" to refreshToken))
        val data = response.data
        if (response.isSucceeded && data != null) {
            userState.updateAuth(data)
            return true
        }
        return false
    }

    /** 清除登录态。 */
    override suspend fun logout() {
        userState.logout()
    }
}
