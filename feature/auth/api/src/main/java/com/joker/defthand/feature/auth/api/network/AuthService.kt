package com.joker.defthand.feature.auth.api.network

import com.joker.defthand.feature.auth.api.model.Auth
import com.joker.defthand.feature.auth.api.model.Captcha
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.QQLoginRequest
import com.joker.defthand.core.model.request.ResetPasswordRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 认证相关接口
 *
 * @author Joker.X
 */
interface AuthService {

    /**
     * 微信 APP 授权登录
     *
     * @param params 请求参数，包含微信授权码 code
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/wx")
    suspend fun loginByWx(@Body params: Map<String, String>): NetworkResponse<Auth>

    /**
     * QQ APP 授权登录
     *
     * @param params QQ 登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/qq")
    suspend fun loginByQqApp(@Body params: QQLoginRequest): NetworkResponse<Auth>

    /**
     * 用户注册
     *
     * @param params 注册请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/register")
    suspend fun register(@Body params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 发送邮箱验证码
     *
     * @param params 请求参数，包含邮箱、图片验证码 ID 与图片验证码
     * @return 验证码发送结果
     * @author Joker.X
     */
    @POST("user/login/smsCode")
    suspend fun getSmsCode(@Body params: Map<String, String>): NetworkResponse<Unit>

    /**
     * 刷新 token
     *
     * @param params 刷新 token 请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/refreshToken")
    suspend fun refreshToken(@Body params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 邮箱验证码登录
     *
     * @param params 邮箱登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/email")
    suspend fun loginByEmail(@Body params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 密码登录
     *
     * @param params 密码登录请求参数
     * @return 认证信息响应
     * @author Joker.X
     */
    @POST("user/login/password")
    suspend fun loginByPassword(@Body params: Map<String, String>): NetworkResponse<Auth>

    /**
     * 获取图片验证码
     *
     * @param type 验证码类型，固定为 blockPuzzle
     * @param width 验证码宽度
     * @param height 验证码高度
     * @return 图片验证码响应
     * @author Joker.X
     */
    @GET("user/login/captcha")
    suspend fun getCaptcha(
        @Query("type") type: String = "blockPuzzle",
        @Query("width") width: Int = 150,
        @Query("height") height: Int = 50
    ): NetworkResponse<Captcha>

    /**
     * 重置密码
     *
     * @param params 重置密码请求参数
     * @return 响应结果
     * @author Joker.X
     */
    @POST("user/login/resetPassword")
    suspend fun resetPassword(@Body params: ResetPasswordRequest): NetworkResponse<Unit>
}
