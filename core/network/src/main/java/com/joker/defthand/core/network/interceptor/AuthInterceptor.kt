package com.joker.defthand.core.network.interceptor

import com.joker.defthand.core.network.annotation.RequireLogin
import com.joker.defthand.core.network.exception.LoginRequiredException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.Invocation

/**
 * 认证拦截器
 *
 * 1. 为所有请求添加 Authorization Header（如有 token）
 * 2. 校验带有 [RequireLogin] 注解的接口，未登录时拦截请求
 *
 * @param authTokenProvider 认证令牌提供者
 * @author Joker.X
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val authTokenProvider: AuthTokenProvider
) : Interceptor {

    /**
     * 拦截请求并添加认证信息
     *
     * 通过 Retrofit [Invocation] tag 获取当前请求的 Service 方法，
     * 检查是否带有 [RequireLogin] 注解。若需要登录且用户未登录，
     * 直接抛出 [LoginRequiredException]，避免发送无效请求。
     *
     * @param chain 拦截器链
     * @return 响应结果
     * @throws LoginRequiredException 当请求需要登录的接口但用户未登录时
     * @author Joker.X
     */
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        // 通过 Retrofit Invocation tag 获取当前请求的 Service 方法
        val invocation = originalRequest.tag(Invocation::class.java)
        val method = invocation?.method()
        val requireLogin = method?.isAnnotationPresent(RequireLogin::class.java) == true

        // 需要登录的接口先校验登录状态
        if (requireLogin) {
            val isLoggedIn = runBlocking { authTokenProvider.isLoggedIn() }
            if (!isLoggedIn) {
                throw LoginRequiredException()
            }
        }

        // 从本地存储获取 token
        val token = runBlocking {
            authTokenProvider.getToken() ?: ""
        }

        // 如果有 Token，添加到请求头
        val request = if (token.isNotBlank()) {
            originalRequest.newBuilder()
                .header("Authorization", token)
                .build()
        } else {
            originalRequest
        }

        return chain.proceed(request)
    }
}
