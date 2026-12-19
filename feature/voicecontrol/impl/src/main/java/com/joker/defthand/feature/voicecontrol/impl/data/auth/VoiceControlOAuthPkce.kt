package com.joker.defthand.feature.voicecontrol.impl.data.auth

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * ChatGPT OAuth 公共客户端 PKCE 工具。
 *
 * 负责生成一次性 state 与 code_verifier、计算 S256 code_challenge，并拼装授权页地址；
 * 不读取账号、令牌或任何持久化数据。
 *
 * @author Joker.X
 */
internal object VoiceControlOAuthPkce {

    /** 随机令牌字节长度。 */
    private const val RANDOM_BYTES = 32

    /** 生成 URL 安全的随机令牌，用于 state 或 code_verifier。 */
    fun randomToken(): String {
        val bytes = ByteArray(RANDOM_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * 计算 S256 code_challenge。
     *
     * @param verifier 一次性 code_verifier
     * @return Base64 URL 安全的 challenge
     */
    fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    /**
     * 拼装 ChatGPT 授权页地址。
     *
     * @param state 一次性 state
     * @param challenge S256 code_challenge
     * @param switching 是否要求重新选择账号
     * @return 授权页完整地址
     */
    fun buildAuthorizeUrl(state: String, challenge: String, switching: Boolean): String {
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to ChatGptOAuthConfig.CLIENT_ID,
            "redirect_uri" to ChatGptOAuthConfig.REDIRECT_URI,
            "scope" to ChatGptOAuthConfig.SCOPES,
            "state" to state,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            "id_token_add_organizations" to "true",
            "codex_cli_simplified_flow" to "true",
            "originator" to ChatGptOAuthConfig.ORIGINATOR,
        )
        if (switching) params["prompt"] = "select_account"
        val query = params.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return "${ChatGptOAuthConfig.ISSUER}/oauth/authorize?$query"
    }

    /**
     * 解析回调地址的查询参数。
     *
     * @param query 查询字符串，不含前导问号
     * @return 参数名到值的映射
     */
    fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        return query.split("&")
            .mapNotNull { part ->
                if (part.isEmpty()) return@mapNotNull null
                val index = part.indexOf('=')
                val key = if (index >= 0) part.substring(0, index) else part
                val value = if (index >= 0) part.substring(index + 1) else ""
                decode(key) to decode(value)
            }
            .toMap()
    }

    /** 对单个查询参数值做 UTF-8 编码。 */
    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    /** 对单个查询参数值做 UTF-8 解码。 */
    private fun decode(value: String): String = java.net.URLDecoder.decode(value, "UTF-8")
}
