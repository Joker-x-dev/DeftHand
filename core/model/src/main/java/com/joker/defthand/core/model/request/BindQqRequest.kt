package com.joker.defthand.core.model.request


import kotlinx.serialization.Serializable

/**
 * 绑定 QQ 请求模型
 *
 * @param accessToken QQ 访问令牌
 * @param openId QQ 用户唯一标识
 * @author Joker.X
 */
@Serializable
data class BindQqRequest(

    /**
     * QQ 访问令牌
     */
    val accessToken: String,

    /**
     * QQ 用户唯一标识
     */
    val openId: String
)
