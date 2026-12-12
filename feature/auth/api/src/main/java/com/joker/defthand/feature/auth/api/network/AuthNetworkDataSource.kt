package com.joker.defthand.feature.auth.api.network

import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.QQLoginRequest
import com.joker.defthand.core.model.request.ResetPasswordRequest

/**
 * 认证相关数据源接口
 *
 * @author Joker.X
 */
interface AuthNetworkDataSource {

    /**
     * 微信 APP 授权登录
     *
     * @param params 请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun loginByWx(params: Map<String, String>): NetworkResponse<Auth>

    /**
     * QQ APP 授权登录
     *
     * @param params QQ 登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun loginByQqApp(params: QQLoginRequest): NetworkResponse<Auth>

    /**
     * 用户注册
     *
     * @param params 注册请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun register(params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 发送邮箱验证码
     *
     * @param params 请求参数
     * @return 验证码发送结果
     * @author Joker.X
     */
    suspend fun getSmsCode(params: Map<String, String>): NetworkResponse<Unit>

    /**
     * 刷新 token
     *
     * @param params 刷新 token 请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun refreshToken(params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 邮箱验证码登录
     *
     * @param params 邮箱登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun loginByEmail(params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 密码登录
     *
     * @param params 密码登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    suspend fun loginByPassword(params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 获取图片验证码
     *
     * @return 图片验证码响应
     * @author Joker.X
     */
    suspend fun getCaptcha(): NetworkResponse<Captcha>

    /**
     * 重置密码
     *
     * @param params 重置密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    suspend fun resetPassword(params: ResetPasswordRequest): NetworkResponse<Unit>
}
