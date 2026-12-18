package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.impl.runtime.mcp.runtime.TestMcpRepository
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP OAuth 凭据协调器测试。
 *
 * 覆盖 Bearer 令牌读取、OAuth 凭据未过期直接使用、临近过期自动单飞刷新、401 被拒后刷新、刷新响应轮换保存、
 * 终止错误清空令牌并标记需要重新授权、无刷新令牌时直接要求重新授权以及尽力撤销。
 *
 * @author Joker.X
 */
class McpOAuthManagerTest {

    /** 构造测试服务器。 */
    private fun server(id: String = "s1", type: String = McpAuthorizationType.OAUTH): McpServerConfig =
        McpServerConfig(id = id, name = "S", url = "https://mcp.example.com/mcp", protocolMode = McpProtocolMode.LATEST, authorizationType = type)

    /** 构造授权凭据。 */
    private fun credential(
        accessToken: String = "access-old",
        refreshToken: String = "refresh-old",
        expiresAt: Long? = null,
    ): McpOAuthCredential = McpOAuthCredential(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAt = expiresAt,
        scope = "notes:read",
        clientId = "client-1",
        tokenEndpointAuthMethod = "none",
        issuer = "https://auth.example.com",
        authorizationEndpoint = "https://auth.example.com/authorize",
        tokenEndpoint = "https://auth.example.com/token",
        revocationEndpoint = "https://auth.example.com/revoke",
        resource = "https://mcp.example.com/mcp",
        customClientId = "custom-client",
        customScope = "notes:read notes:write",
    )

    /** 普通 Bearer 认证直接读取安全存储令牌。 */
    @Test
    fun `Bearer认证直接读取存储令牌`() = runBlocking {
        val repository = TestMcpRepository().apply { bearerTokens["s1"] = "stored-token" }
        val manager = McpOAuthManager(repository, McpOAuthClient(FakeOAuthHttp()), Dispatchers.Unconfined, { 1_000L })

        assertEquals("stored-token", manager.resolveAccessToken(server(type = McpAuthorizationType.BEARER)))
        assertNull(manager.resolveAccessToken(server(type = McpAuthorizationType.NONE)))
        assertNull(manager.refreshOnUnauthorized(server(type = McpAuthorizationType.BEARER), "stored-token"))
    }

    /** 未过期且未被拒绝的 OAuth 令牌不触发刷新。 */
    @Test
    fun `未过期令牌直接使用不刷新`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository().apply { oauthCredentials["s1"] = credential(expiresAt = 10_000_000L) }
        val manager = McpOAuthManager(repository, McpOAuthClient(http, nowMillis = { 1_000L }), Dispatchers.Unconfined, { 1_000L })

        assertEquals("access-old", manager.resolveAccessToken(server()))
        assertTrue(http.formRequests.isEmpty())
    }

    /** 临近过期的令牌自动刷新并保存轮换后的凭据，保留自定义覆盖项。 */
    @Test
    fun `临近过期自动刷新并保存轮换凭据`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository().apply { oauthCredentials["s1"] = credential(expiresAt = 50_000L) }
        val now = 1_000L
        val manager = McpOAuthManager(repository, McpOAuthClient(http, nowMillis = { now }), Dispatchers.Unconfined, { now })
        http.tokenResponses += McpOAuthHttpResponse(
            200,
            buildJsonObject {
                put("access_token", "access-new")
                put("refresh_token", "refresh-new")
                put("token_type", "Bearer")
                put("expires_in", 3600)
            },
        )

        val token = manager.resolveAccessToken(server())

        assertEquals("access-new", token)
        val saved = assertNotNull(repository.oauthCredentials["s1"])
        assertEquals("refresh-new", saved.refreshToken)
        assertEquals(now + 3_600_000L, saved.expiresAt)
        assertEquals("notes:read", saved.scope)
        assertEquals("custom-client", saved.customClientId)
        assertEquals("notes:read notes:write", saved.customScope)
        val form = http.lastTokenForm()
        assertEquals("refresh_token", form["grant_type"])
        assertEquals("refresh-old", form["refresh_token"])
        assertEquals("client-1", form["client_id"])
        assertEquals("https://mcp.example.com/mcp", form["resource"])
        // 高级覆盖项在刷新请求中仍保留在凭据快照中。
        assertEquals("notes:read notes:write", saved.customScope)
    }

    /** 被服务器拒绝的令牌即使未过期也强制刷新。 */
    @Test
    fun `401被拒令牌强制刷新`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository().apply { oauthCredentials["s1"] = credential(expiresAt = 10_000_000L) }
        val manager = McpOAuthManager(repository, McpOAuthClient(http, nowMillis = { 1_000L }), Dispatchers.Unconfined, { 1_000L })
        http.tokenResponses += McpOAuthHttpResponse(
            200,
            buildJsonObject { put("access_token", "access-rotated"); put("token_type", "Bearer") },
        )

        val refreshed = manager.refreshOnUnauthorized(server(), "access-old")

        assertEquals("access-rotated", refreshed)
        assertEquals("access-rotated", repository.oauthCredentials["s1"]?.accessToken)
        assertEquals("refresh-old", repository.oauthCredentials["s1"]?.refreshToken)
    }

    /** 并发解析同一过期凭据只发起一次刷新，其他调用复用新令牌。 */
    @Test
    fun `并发过期刷新只消耗一次刷新令牌`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository().apply { oauthCredentials["s1"] = credential(expiresAt = 50_000L) }
        val manager = McpOAuthManager(
            repository,
            McpOAuthClient(http, nowMillis = { 1_000L }),
            Dispatchers.Default,
            { 1_000L },
        )
        http.tokenResponses += McpOAuthHttpResponse(
            200,
            buildJsonObject { put("access_token", "access-concurrent"); put("refresh_token", "refresh-concurrent") },
        )

        val tokens = List(5) { async(Dispatchers.Default) { manager.resolveAccessToken(server()) } }.awaitAll()

        assertEquals(List(5) { "access-concurrent" }, tokens)
        assertEquals(1, http.formRequests.count { it.second["grant_type"] == "refresh_token" })
    }

    /** 终止性刷新错误清空令牌、保留客户端信息并标记需要重新授权。 */
    @Test
    fun `终止性刷新错误清空令牌并标记重新授权`() = runBlocking {
        val http = FakeOAuthHttp().apply {
            tokenResponses += McpOAuthHttpResponse(400, buildJsonObject { put("error", "invalid_grant") })
        }
        val repository = TestMcpRepository().apply { oauthCredentials["s1"] = credential(expiresAt = 50_000L) }
        val manager = McpOAuthManager(repository, McpOAuthClient(http, nowMillis = { 1_000L }), Dispatchers.Unconfined, { 1_000L })

        val failure = assertFailsWith<McpOAuthException> { manager.resolveAccessToken(server()) }

        assertTrue(failure.requiresReauthorization)
        val cleared = assertNotNull(repository.oauthCredentials["s1"])
        assertFalseAuthorized(cleared)
        assertEquals("custom-client", cleared.customClientId)
        assertEquals("client-1", cleared.clientId)
    }

    /** 无刷新令牌且已过期时清空令牌并返回需重新授权；无凭据直接失败。 */
    @Test
    fun `缺少刷新令牌或无凭据要求重新授权`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository().apply {
            oauthCredentials["s1"] = credential(refreshToken = "", expiresAt = 2_000L)
        }
        val manager = McpOAuthManager(repository, McpOAuthClient(http, nowMillis = { 1_000L }), Dispatchers.Unconfined, { 1_000L })

        val failure = assertFailsWith<McpOAuthException> { manager.resolveAccessToken(server()) }

        assertTrue(failure.requiresReauthorization)
        assertFalseAuthorized(assertNotNull(repository.oauthCredentials["s1"]))
        assertTrue(http.formRequests.isEmpty())

        val missing = assertFailsWith<McpOAuthException> { manager.resolveAccessToken(server("missing")) }
        assertTrue(missing.requiresReauthorization)
    }

    /** 尽力撤销调用撤销端点并提交刷新令牌。 */
    @Test
    fun `撤销提交刷新令牌`() = runBlocking {
        val http = FakeOAuthHttp()
        val repository = TestMcpRepository()
        val manager = McpOAuthManager(repository, McpOAuthClient(http), Dispatchers.Unconfined, { 1_000L })

        manager.revokeBestEffort(credential())

        val revoke = http.formRequests.single { it.first.endsWith("/revoke") }
        assertEquals("refresh-old", revoke.second["token"])
        assertEquals("refresh_token", revoke.second["token_type_hint"])
        // 撤销失败不向调用方抛出。
        manager.revokeBestEffort(null)
        manager.revokeBestEffort(credential().copy(revocationEndpoint = null))
    }

    /** 断言凭据不可用且已标记需要重新授权。 */
    private fun assertFalseAuthorized(credential: McpOAuthCredential) {
        assertTrue(credential.accessToken.isEmpty())
        assertTrue(credential.refreshToken.isEmpty())
        assertNull(credential.expiresAt)
        assertTrue(credential.needsReauthorization)
    }
}
