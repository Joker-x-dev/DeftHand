package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP OAuth 2.1 客户端测试。
 *
 * 使用内存 HTTP 替身与真实本地回环回调接收器，覆盖元数据发现、动态客户端注册、PKCE S256、state 与 iss 校验、
 * 授权码交换、刷新（含轮换与缺失回落）、撤销、预注册客户端 Basic 认证、安全 URL 校验、PKCE 强制与取消。
 *
 * @author Joker.X
 */
class McpOAuthClientTest {

    /** 解析 URL 查询参数。 */
    private fun query(url: String): Map<String, String> {
        val raw = URI(url).rawQuery.orEmpty()
        return raw.split('&').filter { it.isNotEmpty() }.associate { pair ->
            val (key, value) = pair.split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            URLDecoder.decode(key, Charsets.UTF_8) to URLDecoder.decode(value, Charsets.UTF_8)
        }
    }

    /** 启动回环回调请求并返回 HTTP 状态码。 */
    private fun callBackInBackground(url: String, result: AtomicReference<Int>) {
        runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 3_000
            connection.readTimeout = 3_000
            result.set(connection.responseCode)
            connection.disconnect()
        }
    }

    /** 执行完整授权流程：发现、动态注册、PKCE、回调、换码，并校验授权地址参数。 */
    @Test
    fun `完整发现动态注册PKCE授权刷新与撤销流程`() {
        val http = FakeOAuthHttp()
        val callbackResult = AtomicReference<Int>()
        val executor = Executors.newSingleThreadExecutor()
        var callbackFuture: java.util.concurrent.Future<*>? = null
        val captured = mutableMapOf<String, String>()
        val now = 1_000_000L
        val client = McpOAuthClient(http, nowMillis = { now })
        try {
            val credential = client.authorize(
                serverUrl = "https://mcp.example.com/mcp",
                onAuthorizationUrl = { authUrl ->
                    val params = query(authUrl)
                    captured.putAll(params)
                    val redirect = requireNotNull(params["redirect_uri"])
                    val state = requireNotNull(params["state"])
                    // 校验授权码交换前先保存验证码；回环服务器在验证前已开始等待。
                    val callbackUrl = URI(redirect).let { uri ->
                        "${uri.scheme}://${uri.authority}${uri.path}?code=auth-code-1&state=$state&iss=https://auth.example.com"
                    }
                    callbackFuture = executor.submit {
                        callBackInBackground(callbackUrl, callbackResult)
                    }
                },
            )

            callbackFuture?.get(3, TimeUnit.SECONDS)
            assertEquals(200, callbackResult.get())
            assertEquals("code", captured["response_type"])
            assertEquals("client-1", captured["client_id"])
            assertEquals("S256", captured["code_challenge_method"])
            assertEquals("https://mcp.example.com/mcp", captured["resource"])
            assertEquals("notes:read notes:write", captured["scope"])
            assertTrue(captured["redirect_uri"]!!.startsWith("http://127.0.0.1:"))
            assertTrue(captured["state"]!!.length >= 32)
            assertTrue(captured["code_challenge"]!!.length >= 32)

            // 动态注册请求。
            val registration = http.registrations.single()
            assertEquals("DeftHand", registration["client_name"]!!.jsonPrimitive.content)
            assertEquals("none", registration["token_endpoint_auth_method"]!!.jsonPrimitive.content)
            assertEquals(listOf("authorization_code", "refresh_token"), (registration["grant_types"] as kotlinx.serialization.json.JsonArray).map { it.jsonPrimitive.content })
            assertEquals(listOf("code"), (registration["response_types"] as kotlinx.serialization.json.JsonArray).map { it.jsonPrimitive.content })
            assertEquals(captured["redirect_uri"], (registration["redirect_uris"] as kotlinx.serialization.json.JsonArray).single().jsonPrimitive.content)

            // PKCE 校验：SHA-256(verifier) 的 Base64URL 等于 code_challenge。
            val verifier = assertNotNull(http.lastCodeVerifier)
            val expectedChallenge = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
            assertEquals(captured["code_challenge"], expectedChallenge)
            assertEquals("auth-code-1", http.lastCode)
            val tokenForm = http.lastTokenForm()
            assertEquals("authorization_code", tokenForm["grant_type"])
            assertEquals(captured["redirect_uri"], tokenForm["redirect_uri"])
            assertEquals("https://mcp.example.com/mcp", tokenForm["resource"])
            assertEquals("client-1", tokenForm["client_id"])

            // 凭据字段。
            assertTrue(credential.isAuthorized)
            assertEquals("access-1", credential.accessToken)
            assertEquals("refresh-1", credential.refreshToken)
            assertEquals(now + 3_600_000L, credential.expiresAt)
            assertEquals("notes:read notes:write", credential.scope)
            assertEquals("client-1", credential.clientId)
            assertEquals("none", credential.tokenEndpointAuthMethod)
            assertEquals("https://auth.example.com", credential.issuer)
            assertEquals("https://auth.example.com/authorize", credential.authorizationEndpoint)
            assertEquals("https://auth.example.com/token", credential.tokenEndpoint)
            assertEquals("https://auth.example.com/revoke", credential.revocationEndpoint)
            assertEquals("https://mcp.example.com/mcp", credential.resource)
            assertEquals("", credential.customClientId)
            assertFalse(credential.needsReauthorization)
            assertFalse(credential.toString().contains("access-1"))

            // 刷新并轮换 refresh_token。
            http.tokenResponses += McpOAuthHttpResponse(
                200,
                buildJsonObject {
                    put("access_token", "access-2")
                    put("refresh_token", "refresh-2")
                    put("token_type", "bearer")
                    put("expires_in", 7200)
                },
            )
            val refreshed = client.refresh(credential)
            assertEquals("access-2", refreshed.accessToken)
            assertEquals("refresh-2", refreshed.refreshToken)
            assertEquals(now + 7_200_000L, refreshed.expiresAt)
            assertEquals("notes:read notes:write", refreshed.scope)
            assertEquals("https://mcp.example.com/mcp", refreshed.resource)
            val refreshForm = http.lastTokenForm()
            assertEquals("refresh_token", refreshForm["grant_type"])
            assertEquals("refresh-1", refreshForm["refresh_token"])
            assertEquals("https://mcp.example.com/mcp", refreshForm["resource"])

            // 刷新响应缺少 refresh_token 时沿用旧值，缺少 scope 时沿用旧值。
            http.tokenResponses += McpOAuthHttpResponse(
                200,
                buildJsonObject {
                    put("access_token", "access-3")
                    put("token_type", "Bearer")
                },
            )
            val secondRefresh = client.refresh(refreshed)
            assertEquals("access-3", secondRefresh.accessToken)
            assertEquals("refresh-2", secondRefresh.refreshToken)
            assertEquals("notes:read notes:write", secondRefresh.scope)

            // 撤销优先使用 refresh_token。
            assertTrue(client.revoke(secondRefresh))
            val revokeForm = http.formRequests.last { it.first.endsWith("/revoke") }.second
            assertEquals("refresh-2", revokeForm["token"])
            assertEquals("refresh_token", revokeForm["token_type_hint"])
            assertEquals("client-1", revokeForm["client_id"])
        } finally {
            executor.shutdownNow()
        }
    }

    /** 预注册机密客户端使用 Basic 认证并跳过动态注册；无密钥时使用 none。 */
    @Test
    fun `预注册机密客户端使用Basic认证并跳过动态注册`() {
        val http = FakeOAuthHttp().apply {
            tokenAuthMethods = listOf("client_secret_basic", "client_secret_post")
        }
        val callbackResult = AtomicReference<Int>()
        val executor = Executors.newSingleThreadExecutor()
        var callbackFuture: java.util.concurrent.Future<*>? = null
        val client = McpOAuthClient(http)
        try {
            val credential = client.authorize(
                serverUrl = "https://mcp.example.com/mcp",
                overrides = McpOAuthClientOverrides(clientId = "manual-client", clientSecret = "manual-secret", scope = "custom:scope"),
                onAuthorizationUrl = { authUrl ->
                    val params = query(authUrl)
                    val redirect = requireNotNull(params["redirect_uri"])
                    val state = requireNotNull(params["state"])
                    val callbackUrl = "$redirect?code=code-manual&state=$state&iss=https://auth.example.com"
                    callbackFuture = executor.submit { callBackInBackground(callbackUrl, callbackResult) }
                    assertEquals("manual-client", params["client_id"])
                    assertEquals("custom:scope", params["scope"])
                },
            )

            callbackFuture?.get(3, TimeUnit.SECONDS)
            assertEquals(200, callbackResult.get())
            assertTrue(http.registrations.isEmpty())
            val form = http.lastTokenForm()
            val headers = http.formHeaders.last { http.formRequests.last().first.endsWith("/token") }
            val expectedBasic = Base64.getEncoder().encodeToString("manual-client:manual-secret".toByteArray())
            assertEquals("Basic $expectedBasic", headers["Authorization"])
            assertFalse(form.containsKey("client_secret"))
            assertEquals("manual-client", credential.clientId)
            assertEquals("manual-secret", credential.clientSecret)
            assertEquals("client_secret_basic", credential.tokenEndpointAuthMethod)
            assertEquals("manual-client", credential.customClientId)
            assertEquals("manual-secret", credential.customClientSecret)
            assertEquals("custom:scope", credential.customScope)
            assertEquals("custom:scope", credential.scope)
        } finally {
            executor.shutdownNow()
        }
    }

    /** 令牌端点错误码决定是否要求重新授权，非终止错误可重试。 */
    @Test
    fun `令牌端点终止错误要求重新授权`() {
        val http = FakeOAuthHttp()
        val client = McpOAuthClient(http)
        val credential = com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential(
            accessToken = "old",
            refreshToken = "refresh",
            clientId = "client-1",
            tokenEndpoint = "https://auth.example.com/token",
            customClientId = "override",
            customScope = "notes:read",
            customClientSecret = "override-secret",
        )
        http.tokenResponses += McpOAuthHttpResponse(400, buildJsonObject { put("error", "invalid_grant") })
        val terminal = assertFailsWith<McpOAuthException> { client.refresh(credential) }
        assertTrue(terminal.requiresReauthorization)
        assertEquals("mcp_oauth_reauth_required", terminal.code)
        // 刷新保留高级覆盖项。
        http.tokenResponses += McpOAuthHttpResponse(500, buildJsonObject { put("error", "temporarily_unavailable") })
        val transient = assertFailsWith<McpOAuthException> { client.refresh(credential) }
        assertFalse(transient.requiresReauthorization)
        assertEquals("mcp_oauth_refresh_failed", transient.code)
    }

    /** 缺少刷新令牌或必要字段时直接要求重新授权。 */
    @Test
    fun `缺少刷新字段拒绝刷新`() {
        val client = McpOAuthClient(FakeOAuthHttp())
        val failure = assertFailsWith<McpOAuthException> {
            client.refresh(com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential(accessToken = "a"))
        }
        assertTrue(failure.requiresReauthorization)
        assertEquals("mcp_oauth_reauth_required", failure.code)
    }

    /** 元数据探测地址顺序与安全校验遵循规范。 */
    @Test
    fun `发现地址顺序与安全校验`() {
        assertEquals(
            listOf(
                "https://example.com/.well-known/oauth-protected-resource/api/v1/mcp",
                "https://example.com/.well-known/oauth-protected-resource",
            ),
            McpOAuthClient.protectedResourceMetadataUrls("https://example.com/api/v1/mcp/", null),
        )
        assertEquals(
            listOf(
                "https://auth.example.com/.well-known/oauth-authorization-server/tenant",
                "https://auth.example.com/.well-known/openid-configuration/tenant",
                "https://auth.example.com/tenant/.well-known/openid-configuration",
            ),
            McpOAuthClient.authorizationServerMetadataUrls("https://auth.example.com/tenant"),
        )
        assertEquals(
            listOf(
                "https://example.com/.well-known/oauth-authorization-server",
                "https://example.com/.well-known/openid-configuration",
            ),
            McpOAuthClient.authorizationServerMetadataUrls("https://example.com/"),
        )
        assertEquals(
            listOf(
                "https://auth.example.com/custom-prm",
                "https://example.com/.well-known/oauth-protected-resource/mcp",
                "https://example.com/.well-known/oauth-protected-resource",
            ),
            McpOAuthClient.protectedResourceMetadataUrls("https://example.com/mcp", "https://auth.example.com/custom-prm"),
        )
        assertNull(McpOAuthClient.validateOAuthUrl("http://auth.example.com/token"))
        assertEquals("http://127.0.0.1:8000/token", McpOAuthClient.validateOAuthUrl("http://127.0.0.1:8000/token"))
        assertEquals("http://localhost:8000/token", McpOAuthClient.validateOAuthUrl("http://localhost:8000/token"))
        assertNull(McpOAuthClient.validateOAuthUrl("https://user:pass@auth.example.com/token"))
        assertNull(McpOAuthClient.validateOAuthUrl("https://auth.example.com/token#fragment"))
        assertEquals("https://auth.example.com", McpOAuthClient.validateOAuthUrl("https://auth.example.com"))
        assertEquals("https://mcp.example.com/mcp", McpOAuthClient.canonicalResourceUrl(" https://mcp.example.com/mcp#fragment "))
    }

    /** 解析 Bearer 挑战支持引号转义、大小写、参数排序与资源元数据地址。 */
    @Test
    fun `解析Bearer挑战`() {
        val challenge = assertNotNull(
            McpOAuthClient.parseBearerChallenge(
                listOf("Basic abc, Bearer error=\"insufficient_scope\", scope=\"notes:read notes:write\", resource_metadata=\"https://mcp.example.com/.well-known/oauth-protected-resource\", error_description=\"need \\\"write\\\"\""),
            ),
        )
        assertEquals("https://mcp.example.com/.well-known/oauth-protected-resource", challenge.resourceMetadataUrl)
        assertEquals("insufficient_scope", challenge.error)
        assertEquals("notes:read notes:write", challenge.scope)
        assertEquals("need \"write\"", challenge.errorDescription)
        assertNull(McpOAuthClient.parseBearerChallenge(listOf("Basic realm=\"test\"")))
        assertNull(McpOAuthClient.parseBearerChallenge(listOf("Bearer scope=\"\""))?.scope)
    }

    /** 授权服务不支持 PKCE S256 时终止发现。 */
    @Test
    fun `不支持PKCE S256时拒绝发现`() {
        val http = FakeOAuthHttp().apply { pkceMethods = listOf("plain") }
        val failure = assertFailsWith<McpOAuthException> {
            McpOAuthClient(http).discoverMetadata("https://mcp.example.com/mcp")
        }
        assertEquals("mcp_oauth_pkce_unsupported", failure.code)
    }

    /** 无动态注册端点且未填写预注册 Client ID 时给出明确错误。 */
    @Test
    fun `缺少注册端点且无预注册客户端时报错`() {
        val http = FakeOAuthHttp().apply { registrationEndpoint = null }
        val failure = assertFailsWith<McpOAuthException> {
            McpOAuthClient(http).authorize("https://mcp.example.com/mcp", onAuthorizationUrl = {})
        }
        assertEquals("mcp_oauth_registration_unsupported", failure.code)
    }

    /** 回环回调校验 state、iss、重复参数、错误参数与授权码长度。 */
    @Test
    fun `回环回调校验state与iss`() {
        McpLoopbackCallbackReceiver(expectedIssuer = "https://auth.example.com", requireIssuer = true).use { receiver ->
            assertEquals("code-1", receiver.validateCallback("/auth/callback?code=code-1&state=expected&iss=https://auth.example.com", "expected"))
            assertEquals("oauth_callback_invalid", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/auth/callback?code=code-1&state=wrong&iss=https://auth.example.com", "expected")
            }.code)
            assertEquals("oauth_callback_invalid", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/auth/callback?code=code-1&state=expected", "expected")
            }.code)
            assertEquals("oauth_callback_invalid", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/auth/callback?code=code-1&state=expected&iss=https://evil.example.com", "expected")
            }.code)
            assertEquals("oauth_callback_invalid", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/auth/callback?code=code-1&code=code-2&state=expected&iss=https://auth.example.com", "expected")
            }.code)
            assertEquals("oauth_callback_invalid", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/other?code=code-1&state=expected", "expected")
            }.code)
            assertEquals("oauth_access_denied", assertFailsWith<McpOAuthException> {
                receiver.validateCallback("/auth/callback?error=access_denied&state=expected&iss=https://auth.example.com", "expected")
            }.code)
        }
    }

    /** 取消信号后立即拒绝新步骤并执行已注册清理动作。 */
    @Test
    fun `取消信号执行清理并拒绝后续步骤`() {
        val cancellation = McpOAuthCancellation()
        var cleaned = 0
        cancellation.onCancel { cleaned++ }
        cancellation.cancel()
        cancellation.cancel()

        assertEquals(1, cleaned)
        val error = assertFailsWith<McpOAuthException> { cancellation.throwIfCancelled() }
        assertEquals("mcp_oauth_cancelled", error.code)
        var late = 0
        cancellation.onCancel { late++ }
        assertEquals(1, late)
    }
}
