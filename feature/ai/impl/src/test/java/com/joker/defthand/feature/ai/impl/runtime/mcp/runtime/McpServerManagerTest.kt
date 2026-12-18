package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFakeTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpRequest
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestId
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.requestMethod
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.rpcResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.testRemoteTool
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.toolListResult
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthHttp
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Test

/**
 * MCP 服务器发现与刷新编排测试。
 *
 * 覆盖工具目录刷新持久化、启用工具与新目录取交集、刷新时间与 TTL 计算、截断原因记录、失败运行期状态、
 * 新增服务器前发现并保存凭据、草稿令牌测试连接、OAuth 授权完成后的凭据保存，
 * 以及刷新过程中用户修改配置时的并发保护。
 *
 * @author Joker.X
 */
class McpServerManagerTest {

    /** 构造服务器配置。 */
    private fun server(
        id: String = "s1",
        authorizationType: String = McpAuthorizationType.NONE,
        enabledToolNames: Set<String> = emptySet(),
    ): McpServerConfig = McpServerConfig(
        id = id,
        name = "Weather",
        url = "https://mcp.example.com/$id",
        protocolMode = McpProtocolMode.LATEST,
        authorizationType = authorizationType,
        enabledToolNames = enabledToolNames,
    )

    /** 不发起 OAuth 网络请求的协调器。 */
    private fun oauthManager(repository: TestMcpRepository): McpOAuthManager =
        McpOAuthManager(
            repository = repository,
            client = McpOAuthClient(NoNetworkHttp),
            dispatcher = Dispatchers.Unconfined,
            nowMillis = { 5_000L },
        )

    /** 构造管理器与独立作用域，执行后取消作用域。 */
    private fun manager(
        repository: TestMcpRepository,
        transport: McpFakeTransport,
        now: () -> Long = { 5_000L },
    ): Pair<McpServerManager, CoroutineScope> {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return McpServerManager(repository, oauthManager(repository), transport, scope, now) to scope
    }

    /** 刷新持久化工具目录、交集启用工具、时间戳、TTL、协议版本与连接状态。 */
    @Test
    fun `刷新持久化工具目录与TTL并取启用工具交集`() = runBlocking {
        val repository = TestMcpRepository(listOf(server(enabledToolNames = setOf("t2", "removed"))))
        val transport = McpFakeTransport { request ->
            assertEquals("tools/list", requestMethod(request))
            rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("t1"), testRemoteTool("t2")), resultType = "complete", ttlMs = 60_000L))
        }
        val (manager, scope) = manager(repository, transport)
        try {
            val refreshed = manager.refresh("s1").getOrThrow()

            assertEquals(listOf("t1", "t2"), refreshed.tools.map { it.name })
            assertEquals(setOf("t2"), refreshed.enabledToolNames)
            assertEquals(5_000L, refreshed.lastRefreshedAt)
            assertEquals(McpProtocolMode.LATEST, refreshed.lastProtocolVersion)
            assertEquals(65_000L, refreshed.toolsExpireAt)
            assertNull(refreshed.toolsTruncationReason)
            assertEquals(refreshed, repository.updated.last())
            val state = assertNotNull(manager.states.value["s1"])
            assertEquals(McpConnectionStatus.CONNECTED, state.status)
            assertEquals(2, state.toolCount)
            // 现代无状态协议不交换 serverInfo，服务端名称留空。
            assertEquals("", state.remoteServerName)
        } finally {
            scope.cancel()
        }
    }

    /** 目录截断原因与运行期截断标记同时记录。 */
    @Test
    fun `截断原因持久化并进入运行期状态`() = runBlocking {
        val repository = TestMcpRepository(listOf(server()))
        val transport = McpFakeTransport { request ->
            if (requestMethod(request) == "tools/list") {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("a")), nextCursor = "same", resultType = "complete"))
            } else {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("a")), nextCursor = "same", resultType = "complete"))
            }
        }
        val (manager, scope) = manager(repository, transport)
        try {
            val refreshed = manager.refresh("s1").getOrThrow()
            assertEquals(com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation.CURSOR_LOOP, refreshed.toolsTruncationReason)
            val state = assertNotNull(manager.states.value["s1"])
            assertTrue(state.truncated)
            assertEquals("cursor_loop", state.truncationReason)
        } finally {
            scope.cancel()
        }
    }

    /** 远端失败不覆盖既有工具目录，运行期状态记录分类失败。 */
    @Test
    fun `刷新失败记录失败状态且不覆盖旧目录`() = runBlocking {
        val existing = listOf(McpToolDefinition(name = "old"))
        val repository = TestMcpRepository(listOf(server().copy(tools = existing)))
        val transport = McpFakeTransport { McpHttpResponse(statusCode = 500, body = "boom") }
        val (manager, scope) = manager(repository, transport)
        try {
            val result = manager.refresh("s1")

            assertTrue(result.isFailure)
            assertTrue(repository.updated.isEmpty())
            assertEquals(existing, repository.servers.value.single().tools)
            val state = assertNotNull(manager.states.value["s1"])
            assertEquals(McpConnectionStatus.FAILED, state.status)
            assertEquals(McpFailureCode.HTTP_STATUS, state.failureCode)
            assertTrue(state.failureDetail.isNotBlank())
        } finally {
            scope.cancel()
        }
    }

    /** 新增服务器先发现工具再保存配置与 Bearer 令牌。 */
    @Test
    fun `新增服务器发现并保存凭据`() = runBlocking {
        val repository = TestMcpRepository()
        val requests = mutableListOf<com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpRequest>()
        val transport = McpFakeTransport { request ->
            requests += request
            rpcResult(
                requestId(request),
                toolListResult(listOf(testRemoteTool("t1")), resultType = "complete", ttlMs = 10_000L),
            )
        }
        val (manager, scope) = manager(repository, transport)
        try {
            val config = server(id = "", authorizationType = McpAuthorizationType.BEARER).copy(id = "")
            val saved = manager.addServer(config, bearerToken = " secret ").getOrThrow()

            assertEquals("Bearer secret", requests.single().headers["Authorization"])
            assertEquals(listOf("t1"), saved.tools.map { it.name })
            assertEquals(15_000L, saved.toolsExpireAt)
            assertEquals(saved, repository.added.single())
            assertEquals("secret", repository.bearerTokens[saved.id])
        } finally {
            scope.cancel()
        }
    }

    /** OAuth 授权完成后以新令牌发现工具并保存凭据，保留 TTL。 */
    @Test
    fun `OAuth授权完成后发现工具并保存凭据`() = runBlocking {
        val repository = TestMcpRepository(listOf(server(authorizationType = McpAuthorizationType.BEARER)))
        repository.updated.clear()
        val transport = McpFakeTransport { request ->
            assertEquals("Bearer access-token", request.headers["Authorization"])
            rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("note")), resultType = "complete", ttlMs = 30_000L))
        }
        val (manager, scope) = manager(repository, transport)
        try {
            val credential = McpOAuthCredential(accessToken = "access-token", refreshToken = "refresh-token", tokenEndpoint = "https://auth.example.com/token")
            val saved = manager.completeOAuthAuthorization(server(authorizationType = McpAuthorizationType.BEARER), credential).getOrThrow()

            assertEquals(McpAuthorizationType.OAUTH, saved.authorizationType)
            assertEquals("access-token", repository.oauthCredentials["s1"]?.accessToken)
            assertEquals("refresh-token", repository.oauthCredentials["s1"]?.refreshToken)
            // 凭据更新后另存新协议版本与 TTL，避免被重置的发现状态覆盖。
            assertEquals(McpProtocolMode.LATEST, repository.servers.value.single().lastProtocolVersion)
            assertEquals(35_000L, repository.servers.value.single().toolsExpireAt)
        } finally {
            scope.cancel()
        }
    }

    /** 草稿令牌测试连接不落库；失败时带上 OAuth 挑战。 */
    @Test
    fun `测试连接使用草稿令牌且失败保留OAuth挑战`() = runBlocking {
        val repository = TestMcpRepository().apply { bearerTokens["s1"] = "stored" }
        val transport = McpFakeTransport { request ->
            if (request.headers["Authorization"] == "Bearer draft" || request.headers["Authorization"] == "Bearer stored") {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("t")), resultType = "complete"))
            } else {
                McpHttpResponse(
                    statusCode = 401,
                    headers = mapOf("WWW-Authenticate" to "Bearer resource_metadata=\"https://auth.example.com/prm\", scope=\"mcp:use\""),
                )
            }
        }
        val (manager, scope) = manager(repository, transport)
        try {
            val config = server(authorizationType = McpAuthorizationType.BEARER)
            val success = manager.testConnection(config, draftBearerToken = "draft")
            assertTrue(success is McpConnectionTest.Success)
            assertEquals(McpProtocolMode.LATEST, success.protocolVersion)
            assertEquals(1, success.toolCount)
            assertTrue(repository.added.isEmpty())

            // 草稿令牌框留空时使用安全存储中的既有 Bearer 令牌测试。
            val stored = manager.testConnection(config, draftBearerToken = null)
            assertTrue(stored is McpConnectionTest.Success)

            val failure = manager.testConnection(config, draftBearerToken = "wrong")
            assertTrue(failure is McpConnectionTest.Failure)
            assertEquals(McpFailureCode.HTTP_STATUS, failure.code)
            assertEquals("https://auth.example.com/prm", failure.oauthChallenge?.resourceMetadataUrl)
            assertEquals("mcp:use", failure.oauthChallenge?.scope)
        } finally {
            scope.cancel()
        }
    }

    /** 刷新网络请求进行期间的用户修改不被旧发现结果覆盖。 */
    @Test
    fun `刷新期间的用户修改在写回时保留`() = runBlocking {
        val repository = TestMcpRepository(listOf(server(enabledToolNames = setOf("t1", "t2"))))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val transport = object : McpHttpTransport {
            override suspend fun execute(request: McpHttpRequest): McpHttpResponse {
                started.complete(Unit)
                release.await()
                return rpcResult(
                    requestId(request),
                    toolListResult(listOf(testRemoteTool("t1"), testRemoteTool("t2")), resultType = "complete"),
                )
            }
        }
        val manager = McpServerManager(repository, oauthManager(repository), transport, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val job = async(Dispatchers.Default) { manager.refresh("s1") }
        started.await()
        // 网络请求尚未返回时，用户修改名称并关闭一个工具。
        repository.updateServer(repository.servers.value.single().copy(name = "Renamed"))
        repository.setToolEnabled("s1", "t2", false)
        release.complete(Unit)

        val refreshed = job.await().getOrThrow()

        assertEquals("Renamed", refreshed.name)
        assertEquals(true, refreshed.enabled)
        assertEquals(setOf("t1"), refreshed.enabledToolNames)
        assertEquals(listOf("t1", "t2"), refreshed.tools.map(McpToolDefinition::name))
        assertEquals(refreshed, repository.servers.value.single())
        assertEquals(McpConnectionStatus.CONNECTED, manager.states.value["s1"]?.status)
    }

    /** 发现期间服务器被停用时丢弃发现结果并清除连接状态。 */
    @Test
    fun `发现期间停用服务器不发布连接结果`() = runBlocking {
        val repository = TestMcpRepository(listOf(server()))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val transport = object : McpHttpTransport {
            override suspend fun execute(request: McpHttpRequest): McpHttpResponse {
                started.complete(Unit)
                release.await()
                return rpcResult(
                    requestId(request),
                    toolListResult(listOf(testRemoteTool("t1")), resultType = "complete"),
                )
            }
        }
        val manager = McpServerManager(repository, oauthManager(repository), transport, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val job = async(Dispatchers.Default) { manager.refresh("s1") }
        started.await()
        repository.setServerEnabled("s1", false)
        release.complete(Unit)

        val refreshed = job.await().getOrThrow()

        assertEquals(false, refreshed.enabled)
        assertTrue(refreshed.tools.isEmpty())
        assertEquals(refreshed, repository.servers.value.single())
        assertNull(manager.states.value["s1"])
    }

    /** 地址在发现期间变化时丢弃旧结果并按最新地址重新发现。 */
    @Test
    fun `发现目标变化时按最新地址重新发现`() = runBlocking {
        val repository = TestMcpRepository(listOf(server()))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var blockFirst = true
        val transport = object : McpHttpTransport {
            override suspend fun execute(request: McpHttpRequest): McpHttpResponse {
                if (blockFirst) {
                    blockFirst = false
                    started.complete(Unit)
                    release.await()
                }
                return rpcResult(
                    requestId(request),
                    toolListResult(listOf(testRemoteTool("t1")), resultType = "complete"),
                )
            }
        }
        val manager = McpServerManager(repository, oauthManager(repository), transport, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val job = async(Dispatchers.Default) { manager.refresh("s1") }
        started.await()
        // 首轮发现期间地址改变，旧地址的发现结果不可写入新配置。
        repository.updateServer(repository.servers.value.single().copy(url = "https://mcp.example.com/new"))
        release.complete(Unit)

        val refreshed = job.await().getOrThrow()

        assertEquals("https://mcp.example.com/new", refreshed.url)
        assertEquals(listOf("t1"), refreshed.tools.map(McpToolDefinition::name))
        assertEquals(refreshed, repository.servers.value.single())
    }

    /** 不发起 OAuth 网络请求的假 HTTP 实现。 */
    private object NoNetworkHttp : McpOAuthHttp {
        override fun get(url: String, cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation): McpOAuthHttpResponse =
            error("OAuth 网络请求未预期")

        override fun postForm(
            url: String,
            form: Map<String, String>,
            headers: Map<String, String>,
            cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation,
        ): McpOAuthHttpResponse = error("OAuth 网络请求未预期")

        override fun postJson(
            url: String,
            json: JsonObject,
            cancellation: com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthCancellation,
        ): McpOAuthHttpResponse = error("OAuth 网络请求未预期")
    }
}
