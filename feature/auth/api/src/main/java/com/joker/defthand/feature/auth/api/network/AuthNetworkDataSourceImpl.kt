package com.joker.defthand.feature.auth.api.network

import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.QQLoginRequest
import com.joker.defthand.core.model.request.ResetPasswordRequest
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.feature.auth.api.network.AuthService
import javax.inject.Inject

/**
 * 认证相关数据源实现类
 * 负责处理所有与用户认证相关的网络请求
 *
 * @param authService 认证服务接口，用于发起实际的网络请求
 * @author Joker.X
 */
class AuthNetworkDataSourceImpl @Inject constructor(
    private val authService: AuthService
) : BaseNetworkDataSource(), AuthNetworkDataSource {

    /**
     * 微信 APP 授权登录
     *
     * @param params 请求参数，包含微信授权码
     * @return 登录结果响应数据
     * @author Joker.X
     */
    override suspend fun loginByWx(params: Map<String, String>): NetworkResponse<Auth> {
        return authService.loginByWx(params)
    }

    /**
     * QQ APP 授权登录
     *
     * @param params 请求参数，包含 QQ 授权信息
     * @return 登录结果响应数据
     * @author Joker.X
     */
    override suspend fun loginByQqApp(params: QQLoginRequest): NetworkResponse<Auth> {
        return authService.loginByQqApp(params)
    }

    /**
     * 用户注册
     *
     * @param params 请求参数，包含邮箱、验证码、密码和确认密码
     * @return 注册结果响应数据
     * @author Joker.X
     */
    override suspend fun register(params: Map<String, String>): NetworkResponse<Auth> {
        return authService.register(params)
    }

    /**
     * 发送邮箱验证码
     *
     * @param params 请求参数，包含邮箱与图片验证码信息
     * @return 验证码发送结果响应数据
     * @author Joker.X
     */
    override suspend fun getSmsCode(params: Map<String, String>): NetworkResponse<Unit> {
        return authService.getSmsCode(params)
    }

    /**
     * 刷新访问令牌
     *
     * @param params 请求参数，包含 refreshToken
     * @return 刷新结果响应数据
     * @author Joker.X
     */
    override suspend fun refreshToken(params: Map<String, String>): NetworkResponse<Auth> {
        return authService.refreshToken(params)
    }

    /**
     * 邮箱验证码登录
     *
     * @param params 请求参数，包含邮箱和验证码
     * @return 登录结果响应数据
     * @author Joker.X
     */
    override suspend fun loginByEmail(params: Map<String, String>): NetworkResponse<Auth> {
        return authService.loginByEmail(params)
    }

    /**
     * 账号密码登录
     *
     * @param params 请求参数，包含账号和密码
     * @return 登录结果响应数据
     * @author Joker.X
     */
    override suspend fun loginByPassword(params: Map<String, String>): NetworkResponse<Auth> {
        return authService.loginByPassword(params)
    }

    /**
     * 获取图片验证码
     *
     * @return 图片验证码响应数据
     * @author Joker.X
     */
    override suspend fun getCaptcha(): NetworkResponse<Captcha> {
        return authService.getCaptcha()
    }

    /**
     * 重置密码
     *
     * @param params 重置密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    override suspend fun resetPassword(params: ResetPasswordRequest): NetworkResponse<Unit> {
        return authService.resetPassword(params)
    }
}
