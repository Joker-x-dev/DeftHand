package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * MCP 仓库测试替身。
 *
 * 在内存中保存配置、Bearer 令牌与 OAuth 凭据，支持按服务器读取与写入，不访问本地存储或网络。
 *
 * @author Joker.X
 */
internal class TestMcpRepository(
    initial: List<McpServerConfig> = emptyList(),
) : McpServerRepository {

    /** 当前服务器列表。 */
    override val servers: StateFlow<List<McpServerConfig>> = MutableStateFlow(initial)

    /** 服务器标识到 Bearer 令牌。 */
    val bearerTokens = mutableMapOf<String, String>()

    /** 服务器标识到 OAuth 凭据。 */
    val oauthCredentials = mutableMapOf<String, McpOAuthCredential>()

    /** 新增时的调用记录。 */
    val added = mutableListOf<McpServerConfig>()

    /** 更新时的调用记录。 */
    val updated = mutableListOf<McpServerConfig>()

    override suspend fun addServer(
        config: McpServerConfig,
        bearerToken: String,
        oauthCredential: McpOAuthCredential?,
    ): Result<McpServerConfig> {
        val stored = config.copy(id = config.id.ifEmpty { "generated-" + added.size })
        added += stored
        (servers as MutableStateFlow).value = servers.value + stored
        if (stored.authorizationType == com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType.BEARER && bearerToken.isNotBlank()) {
            bearerTokens[stored.id] = bearerToken.trim()
        }
        if (oauthCredential != null) oauthCredentials[stored.id] = oauthCredential
        return Result.success(stored)
    }

    override suspend fun updateServer(
        config: McpServerConfig,
        bearerToken: String?,
        oauthCredential: McpOAuthCredential?,
    ): Result<Unit> {
        updated += config
        (servers as MutableStateFlow).value = servers.value.map { if (it.id == config.id) config else it }
        if (bearerToken != null) {
            if (bearerToken.isBlank()) bearerTokens.remove(config.id) else bearerTokens[config.id] = bearerToken.trim()
        }
        if (oauthCredential != null) oauthCredentials[config.id] = oauthCredential
        return Result.success(Unit)
    }

    override suspend fun deleteServer(serverId: String): Result<Unit> {
        (servers as MutableStateFlow).value = servers.value.filterNot { it.id == serverId }
        bearerTokens.remove(serverId)
        oauthCredentials.remove(serverId)
        return Result.success(Unit)
    }

    override suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit> {
        (servers as MutableStateFlow).value = servers.value.map { if (it.id == serverId) it.copy(enabled = enabled) else it }
        return Result.success(Unit)
    }

    override suspend fun setToolEnabled(serverId: String, toolName: String, enabled: Boolean): Result<Unit> {
        (servers as MutableStateFlow).value = servers.value.map { server ->
            if (server.id != serverId) return@map server
            val names = server.enabledToolNames.toMutableSet()
            if (enabled) names += toolName else names -= toolName
            server.copy(enabledToolNames = names)
        }
        return Result.success(Unit)
    }

    override suspend fun setAllToolsEnabled(serverId: String, enabled: Boolean): Result<Unit> {
        (servers as MutableStateFlow).value = servers.value.map { server ->
            if (server.id != serverId) return@map server
            server.copy(enabledToolNames = if (enabled) server.tools.mapTo(mutableSetOf()) { it.name } else emptySet())
        }
        return Result.success(Unit)
    }

    override suspend fun setAllServersToolsEnabled(enabled: Boolean): Result<Unit> {
        (servers as MutableStateFlow).value = servers.value.map { server ->
            server.copy(enabledToolNames = if (enabled) server.tools.mapTo(mutableSetOf()) { it.name } else emptySet())
        }
        return Result.success(Unit)
    }

    override suspend fun reload(): Result<List<McpServerConfig>> = Result.success(servers.value)

    override suspend fun bearerToken(serverId: String): String? = bearerTokens[serverId]

    override suspend fun oauthCredential(serverId: String): McpOAuthCredential? = oauthCredentials[serverId]

    override suspend fun saveOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit> {
        oauthCredentials[serverId] = credential
        return Result.success(Unit)
    }

    override suspend fun clearOAuthCredential(serverId: String): Result<Unit> {
        oauthCredentials.remove(serverId)
        return Result.success(Unit)
    }
}
