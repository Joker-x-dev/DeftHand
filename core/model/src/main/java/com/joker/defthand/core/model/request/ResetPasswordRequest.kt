package com.joker.defthand.core.model.request


import kotlinx.serialization.Serializable

/**
 * 重置密码请求模型
 *
 * @param email 邮箱
 * @param smsCode 邮箱验证码
 * @param password 新密码
 * @param confirmPassword 确认新密码
 * @author Joker.X
 */
@Serializable
data class ResetPasswordRequest(

    /**
     * 邮箱
     */
    val email: String,

    /**
     * 邮箱验证码
     */
    val smsCode: String,

    /**
     * 新密码
     */
    val password: String,

    /**
     * 确认新密码
     */
    val confirmPassword: String
)
