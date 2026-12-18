package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.McpServerConfigStoreDataSource
import com.joker.defthand.feature.ai.api.datastore.McpServerSecretStore
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfigEntries
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * MCP 服务器配置仓库实现。
 *
 * 配置唯一持久化来源是 [McpServerConfigStoreDataSource]，Bearer 令牌与 OAuth 凭据由
 * [McpServerSecretStore] 独立加密保存。内存状态承载服务器列表，对外以只读状态流下发，
 * 读取完成前保持空集合。
 *
 * 写入串行化：并发保存通过互斥锁排队，写入失败时不更新内存状态；凭据更新与配置保存失败时
 * 恢复先前的凭据，避免配置与凭据不一致。日志只记录操作与异常类型，不记录地址、令牌与配置内容。
 *
 * @param storeDataSource 配置本地数据源
 * @param secretStore 凭据安全存储
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class McpServerRepositoryImpl @Inject constructor(
    private val storeDataSource: McpServerConfigStoreDataSource,
    private val secretStore: McpServerSecretStore,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : McpServerRepository {

    /** 写入互斥锁，串行化新增、更新、删除与启停。 */
    private val mutex = Mutex()

    /** 内存中的服务器集合。 */
    private val _entries = MutableStateFlow(McpServerConfigEntries())

    /** 对外暴露的只读服务器列表。 */
    override val servers: StateFlow<List<McpServerConfig>> = _entries
        .map { entries -> entries.servers }
        .stateIn(
            scope = applicationScope,
            started = kotlinx.coroutines.flow.SharingStarted.Eagerly,
            initialValue = _entries.value.servers,
        )

    init {
        applicationScope.launch { reload() }
    }

    /** 新增服务器，默认写入安全存储并分配标识与排序序号。 */
    override suspend fun addServer(
        config: McpServerConfig,
        bearerToken: String,
        oauthCredential: McpOAuthCredential?,
    ): Result<McpServerConfig> = mutex.withLock {
        val normalized = config.normalized()
        val target = normalized.copy(
            id = normalized.id.ifEmpty { UUID.randomUUID().toString() },
            sortOrder = (_entries.value.servers.maxOfOrNull { item -> item.sortOrder } ?: -1) + 1,
        )
        val entries = _entries.value
        // 凭据先写入安全存储，配置持久化失败时恢复先前凭据，保证两侧不出现半提交状态。
        val previousToken = secretStore.readBearerToken(target.id)
        val previousOAuth = secretStore.oauthCredentialCompat(target.id)
        val secretResult = updateSecret(target, bearerToken, oauthCredential)
        if (secretResult.isFailure) {
            runCatching { restoreSecrets(target.id, previousToken, previousOAuth) }
            return@withLock Result.failure(secretResult.exceptionOrNull() ?: IllegalStateException("MCP 凭据保存失败"))
        }
        val result = mutate(entries) { current ->
            McpServerConfigEntries(
                servers = current.servers.filterNot { item -> item.id == target.id } + target,
            )
        }
        if (result.isFailure) {
            runCatching { restoreSecrets(target.id, previousToken, previousOAuth) }
            return@withLock Result.failure(result.exceptionOrNull() ?: IllegalStateException("MCP 服务器保存失败"))
        }
        val stored = result.getOrThrow().servers.first { item -> item.id == target.id }
        Result.success(stored)
    }

    /** 更新服务器，认证方式变化或写入凭据时重置发现状态并清理旧凭据。 */
    override suspend fun updateServer(
        config: McpServerConfig,
        bearerToken: String?,
        oauthCredential: McpOAuthCredential?,
    ): Result<Unit> = mutex.withLock {
        val normalized = config.normalized()
        val entries = _entries.value
        if (normalized.id.isEmpty()) return@withLock Result.failure(IllegalArgumentException("服务器标识为空"))
        val previous = entries.servers.firstOrNull { item -> item.id == normalized.id }
        if (previous == null) {
            return@withLock Result.failure(NoSuchElementException("服务器不存在"))
        }
        val authModeChanged = previous.authorizationType != normalized.authorizationType
        // OAuth 凭据绑定资源地址，端点变化后旧令牌不再适用，按凭据变更清理授权并要求重新授权。
        val oauthEndpointChanged = previous.url != normalized.url &&
            (previous.authorizationType == McpAuthorizationType.OAUTH || normalized.authorizationType == McpAuthorizationType.OAUTH)
        val changesSecret = bearerToken != null || oauthCredential != null || authModeChanged || oauthEndpointChanged
        val updated = if (changesSecret) {
            normalized.copy(lastProtocolVersion = null, toolsExpireAt = null)
        } else {
            normalized
        }
        val previousToken = secretStore.readBearerToken(normalized.id)
        val previousOAuth = secretStore.oauthCredentialCompat(normalized.id)
        if (changesSecret) {
            // OAuth 端点变更后清除令牌但保留客户端高级覆盖项，重新授权时无需重新填写预注册信息。
            val replacementOAuth = oauthCredential ?: if (oauthEndpointChanged &&
                updated.authorizationType == McpAuthorizationType.OAUTH && previousOAuth != null
            ) {
                previousOAuth.withoutTokens(needsReauth = true)
            } else {
                null
            }
            val secretResult = updateSecret(updated, bearerToken.orEmpty(), replacementOAuth)
            if (secretResult.isFailure) {
                // 认证方式切换中写入失败时恢复先前凭据，避免两侧认证状态丢失。
                runCatching { restoreSecrets(updated.id, previousToken, previousOAuth) }
                return@withLock secretResult
            }
        }
        val result = mutate(entries) { current ->
            McpServerConfigEntries(
                servers = current.servers.map { item -> if (item.id == updated.id) updated else item },
            )
        }
        if (result.isFailure && changesSecret) {
            runCatching { restoreSecrets(updated.id, previousToken, previousOAuth) }
        }
        result.map { }
    }

    /** 删除服务器并清除其全部凭据，持久化失败时恢复凭据。 */
    override suspend fun deleteServer(serverId: String): Result<Unit> = mutex.withLock {
        val previous = _entries.value.servers.firstOrNull { item -> item.id == serverId }
        if (previous == null) return@withLock Result.failure(NoSuchElementException("服务器不存在"))
        val previousToken = secretStore.readBearerToken(serverId)
        val previousOAuth = secretStore.oauthCredentialCompat(serverId)
        val cleared = secretStore.clear(serverId)
        if (cleared.isFailure) return@withLock cleared
        val result = mutate(_entries.value) { entries ->
            McpServerConfigEntries(servers = entries.servers.filterNot { item -> item.id == serverId })
        }
        if (result.isFailure) {
            runCatching { restoreSecrets(serverId, previousToken, previousOAuth) }
        }
        result.map { }
    }

    /** 启用或停用服务器。 */
    override suspend fun setServerEnabled(serverId: String, enabled: Boolean): Result<Unit> = mutex.withLock {
        val current = _entries.value.servers.firstOrNull { item -> item.id == serverId }
            ?: return@withLock Result.failure(NoSuchElementException("服务器不存在"))
        updateConfig(current.copy(enabled = enabled))
    }

    /** 启用或停用单个工具。 */
    override suspend fun setToolEnabled(serverId: String, toolName: String, enabled: Boolean): Result<Unit> =
        mutex.withLock {
            val current = _entries.value.servers.firstOrNull { item -> item.id == serverId }
                ?: return@withLock Result.failure(NoSuchElementException("服务器不存在"))
            val names = current.enabledToolNames.toMutableSet()
            if (enabled) names += toolName else names -= toolName
            updateConfig(current.copy(enabledToolNames = names))
        }

    /** 批量启用或停用一台服务器的工具。 */
    override suspend fun setAllToolsEnabled(serverId: String, enabled: Boolean): Result<Unit> = mutex.withLock {
        val current = _entries.value.servers.firstOrNull { item -> item.id == serverId }
            ?: return@withLock Result.failure(NoSuchElementException("服务器不存在"))
        val names = if (enabled) current.tools.mapTo(linkedSetOf()) { tool -> tool.name } else emptySet()
        updateConfig(current.copy(enabledToolNames = names))
    }

    /** 批量启用或停用所有服务器的工具。 */
    override suspend fun setAllServersToolsEnabled(enabled: Boolean): Result<Unit> = mutex.withLock {
        mutate(_entries.value) { entries ->
            McpServerConfigEntries(
                servers = entries.servers.map { server ->
                    val names = if (enabled) server.tools.mapTo(linkedSetOf()) { tool -> tool.name } else emptySet()
                    if (names != server.enabledToolNames) server.copy(enabledToolNames = names) else server
                },
            )
        }.map { }
    }

    /** 重新读取持久化配置。 */
    override suspend fun reload(): Result<List<McpServerConfig>> = mutex.withLock {
        runCatching { storeDataSource.readEntries() }
            .map { stored -> stored ?: McpServerConfigEntries() }
            .onSuccess { resolved -> _entries.value = resolved.normalized() }
            .onFailure { logFailure("读取", it) }
            .map { entries -> entries.servers }
    }

    /** 读取 Bearer 令牌。 */
    override suspend fun bearerToken(serverId: String): String? =
        secretStore.readBearerToken(serverId)?.takeIf { it.isNotBlank() }

    /** 读取 OAuth 凭据快照。 */
    override suspend fun oauthCredential(serverId: String): McpOAuthCredential? =
        secretStore.readOAuthCredential(serverId)

    /** 保存 OAuth 凭据快照；仅当服务器仍处于 OAuth 认证时写入，避免令牌刷新覆盖认证方式切换。 */
    override suspend fun saveOAuthCredential(serverId: String, credential: McpOAuthCredential): Result<Unit> =
        mutex.withLock {
            val current = _entries.value.servers.firstOrNull { server -> server.id == serverId }
                ?: return@withLock Result.failure(NoSuchElementException("服务器不存在"))
            if (current.authorizationType != McpAuthorizationType.OAUTH) {
                return@withLock Result.failure(IllegalStateException("服务器未使用 OAuth 认证"))
            }
            secretStore.writeOAuthCredential(serverId, credential)
        }

    /** 清除 OAuth 凭据快照。 */
    override suspend fun clearOAuthCredential(serverId: String): Result<Unit> =
        secretStore.removeOAuthCredential(serverId)

    /**
     * 更新不涉及凭据的配置字段。
     *
     * @param updated 更新后的配置
     * @return 保存结果
     * @author Joker.X
     */
    private suspend fun updateConfig(updated: McpServerConfig): Result<Unit> = mutate(_entries.value) { entries ->
        McpServerConfigEntries(
            servers = entries.servers.map { item -> if (item.id == updated.id) updated else item },
        )
    }.map { }

    /**
     * 按认证方式写入或清理安全存储中的凭据。
     *
     * @param server 更新后的配置
     * @param bearerToken 新 Bearer 令牌，空字符串表示清除
     * @param oauthCredential 新 OAuth 凭据，null 表示不写入新值
     * @return 保存结果
     * @author Joker.X
     */
    private suspend fun updateSecret(
        server: McpServerConfig,
        bearerToken: String,
        oauthCredential: McpOAuthCredential?,
    ): Result<Unit> = when (server.authorizationType) {
        McpAuthorizationType.BEARER -> {
            secretStore.removeOAuthCredential(server.id).getOrElse { return Result.failure(it) }
            secretStore.writeBearerToken(server.id, bearerToken)
        }

        McpAuthorizationType.OAUTH -> {
            secretStore.removeBearerToken(server.id).getOrElse { return Result.failure(it) }
            if (oauthCredential != null) {
                secretStore.writeOAuthCredential(server.id, oauthCredential)
            } else {
                // 切换为 OAuth 且未提供新凭据时清除旧快照，避免沿用脱离当前认证配置的令牌。
                secretStore.removeOAuthCredential(server.id)
            }
        }

        else -> secretStore.clear(server.id)
    }

    /**
     * 恢复先前保存的凭据。
     *
     * @param serverId 服务器标识
     * @param bearerToken 先前 Bearer 令牌
     * @param oauthCredential 先前 OAuth 凭据
     * @author Joker.X
     */
    private suspend fun restoreSecrets(
        serverId: String,
        bearerToken: String?,
        oauthCredential: McpOAuthCredential?,
    ) {
        secretStore.clear(serverId)
        if (!bearerToken.isNullOrBlank()) secretStore.writeBearerToken(serverId, bearerToken)
        if (oauthCredential != null) secretStore.writeOAuthCredential(serverId, oauthCredential)
    }

    /**
     * 读取 OAuth 凭据，兼容测试替身未实现的旧回调。
     *
     * @param serverId 服务器标识
     * @return 凭据快照或 null
     * @author Joker.X
     */
    private suspend fun McpServerSecretStore.oauthCredentialCompat(serverId: String): McpOAuthCredential? =
        runCatching { readOAuthCredential(serverId) }.getOrNull()

    /**
     * 持久化变换后的集合，成功后同步内存状态。
     *
     * @param current 当前集合
     * @param transform 由当前集合生成新集合的变换
     * @return 保存结果，成功时携带收敛后的集合
     * @author Joker.X
     */
    private suspend fun mutate(
        current: McpServerConfigEntries,
        transform: (McpServerConfigEntries) -> McpServerConfigEntries,
    ): Result<McpServerConfigEntries> {
        val target = transform(current).normalized()
        if (target == current) return Result.success(target)
        val result = storeDataSource.writeEntries(target)
        result.onSuccess { _entries.value = target }
        result.onFailure { logFailure("保存", it) }
        return result.map { target }
    }

    /**
     * 记录存储操作失败。
     *
     * @param operation 操作名称
     * @param throwable 异常
     * @author Joker.X
     */
    private fun logFailure(operation: String, throwable: Throwable) {
        // 只记录操作与异常，服务器地址与令牌不进入日志。
        AppLogger.e("MCP 服务器配置", operation, "失败", throwable)
    }
}
