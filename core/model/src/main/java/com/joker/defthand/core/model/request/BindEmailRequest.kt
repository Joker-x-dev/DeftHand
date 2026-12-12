package com.joker.defthand.core.model.request


import kotlinx.serialization.Serializable

/**
 * 绑定邮箱请求模型
 *
 * @param email 邮箱
 * @param code 验证码
 * @author Joker.X
 */
@Serializable
data class BindEmailRequest(

    /**
     * 邮箱
     */
    val email: String,

    /**
     * 验证码
     */
    val code: String
)
