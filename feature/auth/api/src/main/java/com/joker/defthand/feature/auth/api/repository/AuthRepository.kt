package com.joker.defthand.feature.auth.api.repository

import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.QQLoginRequest
import com.joker.defthand.core.model.request.ResetPasswordRequest
import com.joker.defthand.feature.auth.api.network.AuthNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 认证相关仓库
 *
 * @param authNetworkDataSource 认证网络数据源
 * @author Joker.X
 */
class AuthRepository @Inject internal constructor(
    private val authNetworkDataSource: AuthNetworkDataSource
) {

    /**
     * 微信 APP 授权登录
     *
     * @param params 登录参数
     * @return 认证信息 Flow
     * @author Joker.X
     */
    fun loginByWx(params: Map<String, String>): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.loginByWx(params))
    }.flowOn(Dispatchers.IO)

    /**
     * QQ APP 授权登录
     *
     * @param params QQ 登录请求参数
     * @return 认证信息 Flow
     * @author Joker.X
     */
    fun loginByQqApp(params: QQLoginRequest): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.loginByQqApp(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 用户注册
     *
     * @param params 注册参数
     * @return 认证信息 Flow
     * @author Joker.X
     */
    fun register(params: Map<String, String>): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.register(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 发送邮箱验证码
     *
     * @param params 请求参数
     * @return 验证码发送结果 Flow
     * @author Joker.X
     */
    fun getSmsCode(params: Map<String, String>): Flow<NetworkResponse<Unit>> = flow {
        emit(authNetworkDataSource.getSmsCode(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 刷新 token
     *
     * @param params 刷新 token 参数
     * @return 新的认证信息 Flow
     * @author Joker.X
     */
    fun refreshToken(params: Map<String, String>): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.refreshToken(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 邮箱验证码登录
     *
     * @param params 登录参数
     * @return 认证信息 Flow
     * @author Joker.X
     */
    fun loginByEmail(params: Map<String, String>): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.loginByEmail(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 密码登录
     *
     * @param params 登录参数
     * @return 认证信息 Flow
     * @author Joker.X
     */
    fun loginByPassword(params: Map<String, String>): Flow<NetworkResponse<Auth>> = flow {
        emit(authNetworkDataSource.loginByPassword(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 获取图片验证码
     *
     * @return 图片验证码 Flow
     * @author Joker.X
     */
    fun getCaptcha(): Flow<NetworkResponse<Captcha>> = flow {
        emit(authNetworkDataSource.getCaptcha())
    }.flowOn(Dispatchers.IO)

    /**
     * 重置密码
     *
     * @param params 重置密码请求参数
     * @return 响应结果 Flow
     * @author Joker.X
     */
    fun resetPassword(params: ResetPasswordRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(authNetworkDataSource.resetPassword(params))
    }.flowOn(Dispatchers.IO)
}
