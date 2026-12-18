package com.joker.defthand.feature.ai.api.model.mcp

import kotlinx.serialization.Serializable

/**
 * 单个 MCP 服务器的 OAuth 2.1 凭据快照。
 *
 * 凭据只保存于 Android Keystore 密文存储中。除访问令牌与刷新令牌外，还记录授权服务元数据、
 * 动态注册得到的客户端信息以及用户填写的高级覆盖项，供刷新、撤销与重新授权使用。
 *
 * @param accessToken 访问令牌
 * @param refreshToken 刷新令牌
 * @param expiresAt 访问令牌过期时间，null 表示授权服务未给出
 * @param scope 授权范围
 * @param clientId 已注册客户端标识
 * @param clientSecret 已注册客户端密钥
 * @param tokenEndpointAuthMethod 令牌端点认证方式
 * @param issuer 授权服务签发者
 * @param authorizationEndpoint 授权端点
 * @param tokenEndpoint 令牌端点
 * @param revocationEndpoint 撤销端点
 * @param resource 受保护资源标识
 * @param customClientId 用户填写的预注册 Client ID
 * @param customClientSecret 用户填写的预注册 Client Secret
 * @param customScope 用户填写的 Scope 覆盖
 * @param needsReauthorization 是否已失效并需要重新授权
 * @author Joker.X
 */
@Serializable
data class McpOAuthCredential(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long? = null,
    val scope: String = "",
    val clientId: String = "",
    val clientSecret: String = "",
    val tokenEndpointAuthMethod: String = "none",
    val issuer: String = "",
    val authorizationEndpoint: String = "",
    val tokenEndpoint: String = "",
    val revocationEndpoint: String? = null,
    val resource: String = "",
    val customClientId: String = "",
    val customClientSecret: String = "",
    val customScope: String = "",
    val needsReauthorization: Boolean = false,
) {

    /** 是否持有可用访问令牌且未标记失效。 */
    val isAuthorized: Boolean
        get() = !needsReauthorization && accessToken.isNotBlank()

    /**
     * 判断访问令牌是否已过期或即将过期。
     *
     * @param nowMillis 当前时间
     * @param marginMillis 提前刷新余量，默认一分钟
     * @return 过期或进入刷新余量时为 true；未给出过期时间时为 false
     * @author Joker.X
     */
    fun isExpiredOrExpiring(nowMillis: Long, marginMillis: Long = 60_000L): Boolean {
        val expiry = expiresAt ?: return false
        return expiry <= nowMillis + marginMillis
    }

    /**
     * 清除令牌并保留客户端与高级选项。
     *
     * @param needsReauth 清除后是否标记需要重新授权
     * @return 仅保留元数据的凭据
     * @author Joker.X
     */
    fun withoutTokens(needsReauth: Boolean = true): McpOAuthCredential = copy(
        accessToken = "",
        refreshToken = "",
        expiresAt = null,
        needsReauthorization = needsReauth,
    )

    /** 避免凭据进入日志。 */
    override fun toString(): String =
        "McpOAuthCredential(authorized=$isAuthorized, hasRefresh=${refreshToken.isNotBlank()}, " +
            "needsReauthorization=$needsReauthorization)"
}
