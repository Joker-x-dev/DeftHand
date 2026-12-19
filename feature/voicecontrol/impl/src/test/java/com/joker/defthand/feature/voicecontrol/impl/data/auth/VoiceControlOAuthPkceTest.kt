package com.joker.defthand.feature.voicecontrol.impl.data.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ChatGPT OAuth PKCE 与令牌响应解析测试。
 *
 * @author Joker.X
 */
class VoiceControlOAuthPkceTest {

    /** RFC 7636 示例向量应生成一致的 S256 challenge。 */
    @Test
    fun `challenge matches rfc7636 vector`() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", VoiceControlOAuthPkce.challenge(verifier))
    }

    /** 授权地址应包含 PKCE、回环回调与 Joyride 公共客户端参数。 */
    @Test
    fun `authorize url carries required parameters`() {
        val url = VoiceControlOAuthPkce.buildAuthorizeUrl("state-1", "challenge-1", switching = false)
        assertTrue(url.startsWith("https://auth.openai.com/oauth/authorize?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=${ChatGptOAuthConfig.CLIENT_ID}"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge=challenge-1"))
        assertTrue(url.contains("state=state-1"))
        assertTrue(url.contains("originator=skydroid"))
        assertTrue(url.contains("codex_cli_simplified_flow=true"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A1455%2Fauth%2Fcallback"))
        assertTrue(!url.contains("prompt=select_account"))
    }

    /** 切换账号时应附加重新选择账号参数。 */
    @Test
    fun `switching adds select account prompt`() {
        val url = VoiceControlOAuthPkce.buildAuthorizeUrl("state-1", "challenge-1", switching = true)
        assertTrue(url.contains("prompt=select_account"))
    }

    /** 查询字符串应正确解码并保留缺省值。 */
    @Test
    fun `parse query decodes callback parameters`() {
        val params = VoiceControlOAuthPkce.parseQuery("code=a%2Bb&state=x&error")
        assertEquals("a+b", params["code"])
        assertEquals("x", params["state"])
        assertEquals("", params["error"])
    }

    /** 随机令牌应为 URL 安全且足够长度的字符串。 */
    @Test
    fun `random token is url safe and unique`() {
        val first = VoiceControlOAuthPkce.randomToken()
        val second = VoiceControlOAuthPkce.randomToken()
        assertTrue(first.length >= 40)
        assertTrue(first.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertTrue(first != second)
    }

    /** 有效令牌响应应生成有时效的会话。 */
    @Test
    fun `parse token response builds session`() {
        val session = parseChatGptTokenResponse(
            body = """{"access_token":"at","refresh_token":"rt","expires_in":120}""",
            nowMillis = 1_000L,
        )
        assertNotNull(session)
        assertEquals("at", session.accessToken)
        assertEquals("rt", session.refreshToken)
        assertEquals(121_000L, session.expiresAtMillis)
        assertTrue(session.isUsable(1_000L))
        assertTrue(!session.isUsable(100_000L))
    }

    /** 刷新响应缺少刷新令牌时应沿用旧值。 */
    @Test
    fun `parse token response keeps fallback refresh token`() {
        val session = parseChatGptTokenResponse(
            body = """{"access_token":"at2","expires_in":3600}""",
            nowMillis = 0L,
            fallbackRefreshToken = "rt-old",
        )
        assertNotNull(session)
        assertEquals("rt-old", session.refreshToken)
    }

    /** 缺少访问令牌或刷新令牌时应拒绝响应。 */
    @Test
    fun `parse token response rejects invalid body`() {
        assertNull(parseChatGptTokenResponse("not json", 0L))
        assertNull(parseChatGptTokenResponse("""{"access_token":"at"}""", 0L))
        assertNull(parseChatGptTokenResponse("""{"refresh_token":"rt"}""", 0L))
    }
}
