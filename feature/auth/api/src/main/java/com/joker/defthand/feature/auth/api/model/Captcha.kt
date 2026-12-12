package com.joker.defthand.feature.auth.api.model


import kotlinx.serialization.Serializable

/**
 * 图片验证码模型
 * 用于登录、注册、绑定邮箱等需要图形验证码的场景
 *
 * @param data base64 编码的图片验证码
 * @param captchaId 验证码 ID
 * @author Joker.X
 */
@Serializable
data class Captcha(

    /**
     * base64 编码的图片验证码
     */
    val data: String = "",

    /**
     * 验证码 ID
     */
    val captchaId: String = ""
)
