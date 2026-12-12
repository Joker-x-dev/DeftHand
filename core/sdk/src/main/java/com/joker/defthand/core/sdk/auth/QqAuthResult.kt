package com.joker.defthand.core.sdk.auth

/**
 * QQ 授权结果。
 *
 * @author Joker.X
 */
sealed class QqAuthResult {

    /**
     * 授权成功。
     *
     * @param accessToken 访问令牌
     * @param openId 用户唯一标识
     * @author Joker.X
     */
    data class Success(val accessToken: String, val openId: String) : QqAuthResult()

    /**
     * 授权失败。
     *
     * @param message 错误信息
     * @author Joker.X
     */
    data class Error(val message: String) : QqAuthResult()

    /** 用户取消授权。 */
    data object Cancel : QqAuthResult()
}
