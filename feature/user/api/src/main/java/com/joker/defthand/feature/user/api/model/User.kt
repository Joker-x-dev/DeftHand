package com.joker.defthand.feature.user.api.model


import kotlinx.serialization.Serializable

/**
 * 用户信息模型
 * 与后端 user/info/person 返回的数据字段对应
 *
 * @param id ID
 * @param email 邮箱
 * @param password 密码，后端以星号掩码返回，无密码时为 null
 * @param nickName 昵称
 * @param avatarUrl 头像
 * @param gender 性别 0-未知 1-男 2-女
 * @param status 状态 0-禁用 1-正常 2-已注销
 * @param loginType 登录方式 0-邮箱 1-微信 2-QQ 3-支付宝
 * @param remark 备注
 * @param wxOpenid 微信 openid，后端以星号掩码返回，未绑定时为 null
 * @param qqOpenid QQ openid，后端以星号掩码返回，未绑定时为 null
 * @param alipayOpenid 支付宝 openid，后端以星号掩码返回，未绑定时为 null
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @author Joker.X
 */
@Serializable
data class User(

    /**
     * ID
     */
    val id: Long = 0,

    /**
     * 邮箱
     */
    val email: String? = null,

    /**
     * 密码，后端以星号掩码返回，无密码时为 null
     */
    val password: String? = null,

    /**
     * 昵称
     */
    val nickName: String? = null,

    /**
     * 头像
     */
    val avatarUrl: String? = null,

    /**
     * 性别 0-未知 1-男 2-女
     */
    val gender: Int = 0,

    /**
     * 状态 0-禁用 1-正常 2-已注销
     */
    val status: Int = 1,

    /**
     * 登录方式 0-邮箱 1-微信 2-QQ 3-支付宝
     */
    val loginType: Int = 0,

    /**
     * 备注
     */
    val remark: String? = null,

    /**
     * 微信 openid，后端以星号掩码返回，未绑定时为 null
     */
    val wxOpenid: String? = null,

    /**
     * QQ openid，后端以星号掩码返回，未绑定时为 null
     */
    val qqOpenid: String? = null,

    /**
     * 支付宝 openid，后端以星号掩码返回，未绑定时为 null
     */
    val alipayOpenid: String? = null,

    /**
     * 创建时间
     */
    val createTime: String? = null,

    /**
     * 更新时间
     */
    val updateTime: String? = null
)
