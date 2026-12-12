package com.joker.defthand.core.network.interceptor

import kotlinx.coroutines.flow.StateFlow

/**
 * 认证网关。
 *
 * `core` 无法引用认证与用户模块，通过本接口获取登录态、刷新令牌、登出与跳转登录，
 * 具体实现由认证模块在 `api/di` 中绑定。
 *
 * @author Joker.X
 */
interface AuthGateway {

    /** 当前登录态。 */
    val isLoggedIn: StateFlow<Boolean>

    /** 跳转登录页。 */
    fun toLogin()

    /**
     * 读取本地刷新令牌。
     *
     * @return 刷新令牌，未登录时为 null
     * @author Joker.X
     */
    suspend fun getRefreshToken(): String?

    /**
     * 使用刷新令牌换取新的访问令牌。
     *
     * @param refreshToken 本地刷新令牌
     * @return 刷新是否成功
     * @author Joker.X
     */
    suspend fun refreshAccessToken(refreshToken: String): Boolean

    /** 清除登录态。 */
    suspend fun logout()
}
