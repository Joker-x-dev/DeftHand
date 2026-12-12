package com.joker.defthand.core.network.interceptor

/**
 * 认证令牌提供者。
 *
 * 网络层只依赖本接口读取登录态与令牌，具体实现由认证模块提供，
 * 避免 core 反向依赖 feature 的本地存储数据源。
 *
 * @author Joker.X
 */
interface AuthTokenProvider {

    /**
     * 是否已登录。
     *
     * @return 已登录返回 true
     * @author Joker.X
     */
    suspend fun isLoggedIn(): Boolean

    /**
     * 读取当前访问令牌。
     *
     * @return 访问令牌，未登录时返回 null
     * @author Joker.X
     */
    suspend fun getToken(): String?
}
