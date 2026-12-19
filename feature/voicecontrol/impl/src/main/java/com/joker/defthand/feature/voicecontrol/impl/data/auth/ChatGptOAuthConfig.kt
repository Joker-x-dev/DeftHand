package com.joker.defthand.feature.voicecontrol.impl.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * ChatGPT 语音操控授权配置。
 *
 * 授权端点、回调端口与客户端标识与 Joyride 参考实现保持一致；
 * 平台参数使用上游当前可用的 macos 评估通道。
 *
 * @author Joker.X
 */
internal object ChatGptOAuthConfig {

    /** OAuth 授权服务地址。 */
    const val ISSUER = "https://auth.openai.com"

    /** Joyride 公共客户端标识。 */
    const val CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann"

    /** 本地回环回调地址。 */
    const val REDIRECT_URI = "http://127.0.0.1:1455/auth/callback"

    /** 本地回调监听端口。 */
    const val CALLBACK_PORT = 1455

    /** 授权范围。 */
    const val SCOPES = "openid profile email offline_access"

    /** 授权请求来源标识。 */
    const val ORIGINATOR = "skydroid"

    /** 等待授权回调的超时时长。 */
    const val CALLBACK_TIMEOUT_MS = 170_000L

    /** 等待应用回到前台的超时时长。 */
    const val FOREGROUND_TIMEOUT_MS = 180_000L

    /** 令牌提前刷新阈值。 */
    const val REFRESH_LEEWAY_MS = 60_000L
}

/**
 * ChatGPT OAuth 令牌响应。
 *
 * @param accessToken 访问令牌
 * @param refreshToken 刷新令牌，可缺省
 * @param expiresIn 访问令牌有效秒数
 * @author Joker.X
 */
@Serializable
internal data class ChatGptTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
)

/**
 * ChatGPT 登录会话。
 *
 * @param accessToken 访问令牌
 * @param refreshToken 刷新令牌
 * @param expiresAtMillis 访问令牌过期时间戳
 * @author Joker.X
 */
@Serializable
internal data class ChatGptAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
) {
    /**
     * 判断访问令牌在给定时间是否仍可直接使用。
     *
     * @param nowMillis 当前时间戳
     * @return 未进入刷新阈值时为 true
     */
    fun isUsable(nowMillis: Long = System.currentTimeMillis()): Boolean =
        accessToken.isNotBlank() && expiresAtMillis > nowMillis + ChatGptOAuthConfig.REFRESH_LEEWAY_MS
}

/**
 * 解析 OAuth 令牌响应并生成加密前会话对象。
 *
 * @param body 响应 JSON 文本
 * @param nowMillis 当前时间戳
 * @param fallbackRefreshToken 响应未返回刷新令牌时沿用的旧值
 * @return 解析出的会话，格式无效时返回 null
 * @author Joker.X
 */
/** 账号模块共用 JSON 解析器，忽略服务端新增字段。 */
internal val VoiceControlAuthJson = Json { ignoreUnknownKeys = true }

internal fun parseChatGptTokenResponse(
    body: String,
    nowMillis: Long,
    fallbackRefreshToken: String? = null,
): ChatGptAuthSession? = runCatching {
    val response = VoiceControlAuthJson.decodeFromString<ChatGptTokenResponse>(body)
    val accessToken = response.accessToken.takeIf { it.isNotBlank() } ?: return@runCatching null
    val refreshToken = response.refreshToken?.takeIf { it.isNotBlank() }
        ?: fallbackRefreshToken?.takeIf { it.isNotBlank() }
        ?: return@runCatching null
    ChatGptAuthSession(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtMillis = nowMillis + (response.expiresIn ?: 3600L) * 1000L,
    )
}.getOrNull()
