package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.McpServerConfigStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.McpServerSecretStore
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * MCP 服务器配置仓库测试。
 *
 * 覆盖新增排序与标识分配、工具启停与批量启停、认证方式切换时凭据隔离和发现状态重置、
 * 删除清理凭据，以及持久化失败时恢复先前的内存与凭据状态。
 *
 * @author Joker.X
 */
class McpServerRepositoryImplTest {

    /** 配置数据源替身。 */
    private val dataSource = FakeConfigDataSource()

    /** 凭据安全存储替身。 */
    private val secrets = FakeSecretStore()

    /** 被测仓库。 */
    private val repository = McpServerRepositoryImpl(
        storeDataSource = dataSource,
        secretStore = secrets,
        applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    )

    /** 新增分配标识和递增排序序号，Bearer 令牌进入安全存储而不进入配置。 */
    @Test
    fun `新增分配排序并隔离Bearer凭据`() = runBlocking {
        val first = repository.addServer(
            McpServerConfig(name = "A", url = "https://a.example.com", authorizationType = McpAuthorizationType.BEARER),
            bearerToken = " token-a ",
        ).getOrThrow()
        val second = repository.addServer(
            McpServerConfig(name = "B", url = "https://b.example.com"),
        ).getOrThrow()

        assertTrue(first.id.isNotBlank())
        assertEquals(0, first.sortOrder)
        assertEquals(1, second.sortOrder)
        assertEquals("token-a", secrets.bearer[first.id])
        assertNull(secrets.bearer[second.id])
        assertFalse(dataSource.saved.toString().contains("token-a"))
    }

    /** 认证方式切换清理旧凭据、写入新凭据并重置发现状态。 */
    @Test
    fun `切换认证方式清理旧凭据并重置发现状态`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(
                name = "A",
                url = "https://a.example.com",
                authorizationType = McpAuthorizationType.BEARER,
                lastProtocolVersion = "2026-07-28",
                toolsExpireAt = 99L,
            ),
            bearerToken = "token-a",
        ).getOrThrow()
        val credential = McpOAuthCredential(accessToken = "access", refreshToken = "refresh", tokenEndpoint = "https://auth.example.com/token")

        repository.updateServer(
            added.copy(authorizationType = McpAuthorizationType.OAUTH),
            oauthCredential = credential,
        ).getOrThrow()

        assertNull(secrets.bearer[added.id])
        assertEquals("access", secrets.oauth[added.id]?.accessToken)
        val stored = repository.servers.value.single()
        assertEquals(McpAuthorizationType.OAUTH, stored.authorizationType)
        assertNull(stored.lastProtocolVersion)
        assertNull(stored.toolsExpireAt)

        repository.updateServer(stored.copy(authorizationType = McpAuthorizationType.NONE)).getOrThrow()
        assertNull(secrets.bearer[added.id])
        assertNull(secrets.oauth[added.id])
    }

    /** 单个与批量工具启停持久化到配置。 */
    @Test
    fun `工具启停与批量启停持久化`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(
                name = "A",
                url = "https://a.example.com",
                tools = listOf(McpToolDefinition(name = "t1"), McpToolDefinition(name = "t2")),
            ),
        ).getOrThrow()

        repository.setToolEnabled(added.id, "t1", true).getOrThrow()
        assertEquals(setOf("t1"), repository.servers.value.single().enabledToolNames)
        repository.setAllToolsEnabled(added.id, true).getOrThrow()
        assertEquals(setOf("t1", "t2"), repository.servers.value.single().enabledToolNames)
        repository.setToolEnabled(added.id, "t2", false).getOrThrow()
        assertEquals(setOf("t1"), repository.servers.value.single().enabledToolNames)
        repository.setAllServersToolsEnabled(false).getOrThrow()
        assertTrue(repository.servers.value.single().enabledToolNames.isEmpty())
        repository.setAllServersToolsEnabled(true).getOrThrow()
        assertEquals(setOf("t1", "t2"), repository.servers.value.single().enabledToolNames)
    }

    /** 删除清除配置与全部凭据。 */
    @Test
    fun `删除清除配置与凭据`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(
                name = "A",
                url = "https://a.example.com",
                authorizationType = McpAuthorizationType.OAUTH,
            ),
            oauthCredential = McpOAuthCredential(accessToken = "access"),
        ).getOrThrow()

        repository.deleteServer(added.id).getOrThrow()

        assertTrue(repository.servers.value.isEmpty())
        assertNull(secrets.oauth[added.id])
        assertNull(secrets.bearer[added.id])
    }

    /** 持久化失败时内存状态与凭据均保持原值。 */
    @Test
    fun `持久化失败恢复凭据与内存状态`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(
                name = "A",
                url = "https://a.example.com",
                authorizationType = McpAuthorizationType.BEARER,
            ),
            bearerToken = "old-token",
        ).getOrThrow()
        dataSource.failWrites = true

        val result = repository.updateServer(
            added.copy(authorizationType = McpAuthorizationType.NONE),
            bearerToken = "",
        )

        assertTrue(result.isFailure)
        assertEquals("old-token", secrets.bearer[added.id])
        assertEquals(McpAuthorizationType.BEARER, repository.servers.value.single().authorizationType)
    }

    /** 单独保存与清除 OAuth 凭据。 */
    @Test
    fun `保存与清除OAuth凭据`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(name = "A", url = "https://a.example.com", authorizationType = McpAuthorizationType.OAUTH),
        ).getOrThrow()

        repository.saveOAuthCredential(added.id, McpOAuthCredential(accessToken = "a")).getOrThrow()
        assertEquals("a", repository.oauthCredential(added.id)?.accessToken)
        repository.clearOAuthCredential(added.id).getOrThrow()
        assertNull(repository.oauthCredential(added.id))
    }

    /** 编辑保留工具目录并原位替换。 */
    @Test
    fun `编辑配置保留工具并原位替换`() = runBlocking {
        val added = repository.addServer(
            McpServerConfig(name = "A", url = "https://a.example.com", tools = listOf(McpToolDefinition(name = "t"))),
        ).getOrThrow()

        repository.updateServer(
            added.copy(name = "Renamed").copy(lastProtocolVersion = "2026-07-28", toolsExpireAt = 100L),
        ).getOrThrow()

        val stored = repository.servers.value.single()
        assertEquals("Renamed", stored.name)
        assertEquals(listOf("t"), stored.tools.map { it.name })
        assertEquals("2026-07-28", stored.lastProtocolVersion)
        assertEquals(100L, stored.toolsExpireAt)
    }

    /** 配置数据源内存替身。 */
    private class FakeConfigDataSource : McpServerConfigStoreDataSource {
        var saved: McpServerConfigEntries? = null
        var failWrites = false

        override suspend fun readEntries(): McpServerConfigEntries? = saved

        override suspend fun writeEntries(entries: McpServerConfigEntries): Result<Unit> =
            if (failWrites) Result.failure(IllegalStateException("write failed")) else Result.success(Unit).also { saved = entries }

        override suspend fun clearEntries(): Result<Unit> {
            saved = null
            return Result.success(Unit)
        }
    }

    /** 凭据安全存储内存替身。 */
    private class FakeSecretStore : McpServerSecretStore {
        val bearer = mutableMapOf<String, String>()
        val oauth = mutableMapOf<String, McpOAuthCredential>()

        override suspend fun readBearerToken(serverId: String): String? = bearer[serverId]

        override suspend fun writeBearerToken(serverId: String, token: String): Result<Unit> {
            if (token.isBlank()) bearer.remove(serverId) else bearer[serverId] = token.trim()
            return Result.success(Unit)
        }

        override suspend fun removeBearerToken(serverId: String): Result<Unit> {
            bearer.remove(serverId)
            return Result.success(Unit)
        }

        override suspend fun readOAuthCredential(serverId: String): McpOAuthCredential? = oauth[serverId]

        override suspend fun writeOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit> {
            oauth[serverId] = credential
            return Result.success(Unit)
        }

        override suspend fun removeOAuthCredential(serverId: String): Result<Unit> {
            oauth.remove(serverId)
            return Result.success(Unit)
        }

        override suspend fun clear(serverId: String): Result<Unit> {
            bearer.remove(serverId)
            oauth.remove(serverId)
            return Result.success(Unit)
        }
    }
}
