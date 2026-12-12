package com.joker.defthand.core.model.request


import kotlinx.serialization.Serializable

/**
 * 更新密码请求模型
 *
 * @param oldPassword 旧密码，无密码时可为空
 * @param newPassword 新密码
 * @param confirmPassword 确认新密码
 * @param code 邮箱验证码
 * @author Joker.X
 */
@Serializable
data class UpdatePasswordRequest(

    /**
     * 旧密码，无密码时可为空
     */
    val oldPassword: String? = null,

    /**
     * 新密码
     */
    val newPassword: String,

    /**
     * 确认新密码
     */
    val confirmPassword: String,

    /**
     * 邮箱验证码
     */
    val code: String
)
