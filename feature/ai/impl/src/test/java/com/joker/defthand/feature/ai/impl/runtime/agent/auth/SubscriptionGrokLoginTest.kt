package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import com.joker.defthand.feature.ai.api.model.agent.CodexOAuth
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.NoopRunControl

/**
 * Grok 设备码登录请求测试：校验设备码请求与换取令牌请求均携带真实非空 client_id，并解析成功的账号凭据。
 */
class SubscriptionGrokLoginTest {

    /** 记录请求并按路径返回设备码或令牌响应。 */
    private val captured = mutableListOf<Request>()

    /** 构造假 OAuth 传输客户端。 */
    private fun fakeClient(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            captured += request
            val bodyText = if (request.url.encodedPath.endsWith("/device/code")) {
                """{"device_code":"dev-123","user_code":"ABCD-1234","verification_uri":"https://grok.com/verify","expires_in":30,"interval":1}"""
            } else {
                val header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"ES256\"}".toByteArray())
                val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"user-1\",\"email\":\"grok-user@example.com\"}".toByteArray())
                """{"access_token":"access-token-1","refresh_token":"refresh-token-1","expires_in":3600,"scope":"grok-cli:access openid","id_token":"$header.$payload.signature"}"""
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(bodyText.toResponseBody("application/json".toMediaType()))
                .build()
        }
        .build()

    /** 设备码与令牌请求都携带真实客户端标识，登录返回可用订阅凭据。 */
    @Test
    fun `Grok 设备码登录请求携带真实客户端标识`() = runBlocking {
        val client = SubscriptionOAuthClient(fakeClient())
        var prompt: ProviderLoginPrompt? = null
        val credential = client.login(
            provider = SubscriptionAuthProvider.XAI_GROK,
            controller = NoopRunControl,
            onPrompt = { prompt = it },
        )
        assertEquals(2, captured.size)
        val deviceRequest = captured[0]
        val deviceBody = formBody(deviceRequest)
        assertEquals("https://auth.x.ai/oauth2/device/code", deviceRequest.url.toString())
        assertEquals("POST", deviceRequest.method)
        assertEquals(CodexOAuth.XAI_CLIENT_ID, deviceBody["client_id"])
        assertTrue(CodexOAuth.XAI_CLIENT_ID.isNotBlank())
        assertEquals("b1a00492-073a-47ea-816f-4c329264a828", deviceBody["client_id"])
        assertTrue(deviceBody.getValue("scope").split(' ').contains("grok-cli:access"))
        val tokenRequest = captured[1]
        val tokenBody = formBody(tokenRequest)
        assertEquals("https://auth.x.ai/oauth2/token", tokenRequest.url.toString())
        assertEquals(CodexOAuth.XAI_CLIENT_ID, tokenBody["client_id"])
        assertEquals("urn:ietf:params:oauth:grant-type:device_code", tokenBody["grant_type"])
        assertEquals("dev-123", tokenBody["device_code"])
        assertEquals("ABCD-1234", prompt?.userCode)
        assertEquals("https://grok.com/verify", prompt?.authorizationUrl)
        assertEquals(ProviderAuthModes.XAI_GROK, credential.authMode)
        assertEquals("grok-user@example.com", credential.email)
        assertEquals("refresh-token-1", credential.refreshToken)
        assertTrue(credential.planEnabled)
        assertTrue(credential.scopes.contains("grok-cli:access"))
    }

    /** 解析 application/x-www-form-urlencoded 请求体。 */
    private fun formBody(request: Request): Map<String, String> {
        val buffer = okio.Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8().split('&').filter { it.isNotEmpty() }.associate { pair ->
            val parts = pair.split('=', limit = 2)
            java.net.URLDecoder.decode(parts[0], "UTF-8") to java.net.URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")
        }
    }
}
