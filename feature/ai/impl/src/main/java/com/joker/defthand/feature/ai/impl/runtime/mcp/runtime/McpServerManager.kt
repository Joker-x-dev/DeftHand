package com.joker.defthand.feature.ai.impl.runtime.mcp.runtime

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpDiscovery
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailure
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpHttpTransport
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthClient
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthException
import com.joker.defthand.feature.ai.impl.runtime.mcp.oauth.McpOAuthManager
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * MCP 服务器发现与刷新编排。
 *
 * 负责刷新单台服务器的工具目录：解析认证令牌、调用发现协议、把得到的工具、协议版本、刷新时间、
 * TTL 与截断原因写回配置。刷新后仅保留仍然存在的已启用工具名。连接状态只保留在进程内，
 * 供服务器页展示；配置与工具目录由仓库持久化，运行期快照从仓库读取。
 *
 * @param repository 服务器配置与凭据仓库
 * @param oauthManager OAuth 令牌协调器
 * @param transport 传输层实现
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class McpServerManager(
    private val repository: McpServerRepository,
    private val oauthManager: McpOAuthManager,
    private val transport: McpHttpTransport,
    private val applicationScope: CoroutineScope,
    private val nowMillis: () -> Long,
) {

    /** 依赖注入入口，使用系统时钟。 */
    @Inject
    constructor(
        repository: McpServerRepository,
        oauthManager: McpOAuthManager,
        transport: McpHttpTransport,
        @ApplicationScope applicationScope: CoroutineScope,
    ) : this(repository, oauthManager, transport, applicationScope, System::currentTimeMillis)

    /** 服务器标识到运行期连接状态的映射。 */
    private val _states = MutableStateFlow<Map<String, McpServerRuntimeState>>(emptyMap())

    /** 对外暴露的只读运行期状态。 */
    val states: StateFlow<Map<String, McpServerRuntimeState>> = _states.asStateFlow()

    /** 是否已启动首次刷新。 */
    private var started: Boolean = false

    /** 是否已有进行中的全量刷新任务。 */
    private val refreshAllInFlight = AtomicBoolean(false)

    /**
     * 启动首次刷新。
     *
     * 幂等入口：数据库重新读取后在应用级作用域内刷新已启用服务器的目录；
     * 仅刷新尚未发现或现代协议目录已过期的服务器，避免每次进入页面重复访问外部服务。
     *
     * @author Joker.X
     */
    fun start() {
        if (started) return
        started = true
        applicationScope.launch {
            repository.reload()
            scheduleRefreshEnabled()
        }
    }

    /**
     * 在应用级作用域内安排启用服务器的目录刷新。
     *
     * 仅在当前没有进行中的全量刷新任务时启动，避免发送消息等调用路径重复排队。
     *
     * @author Joker.X
     */
    fun scheduleRefreshEnabled() {
        if (!refreshAllInFlight.compareAndSet(false, true)) return
        applicationScope.launch {
            try {
                refreshEnabled()
            } finally {
                refreshAllInFlight.set(false)
            }
        }
    }

    /**
     * 在应用级作用域内释放单台服务器的运行期状态。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    fun scheduleRelease(serverId: String) {
        applicationScope.launch { release(serverId) }
    }

    /**
     * 在应用级作用域内刷新单台服务器。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    fun scheduleRefresh(serverId: String) {
        applicationScope.launch { refresh(serverId) }
    }

    /**
     * 刷新全部启用服务器中目录缺失或过期的条目。
     *
     * @author Joker.X
     */
    suspend fun refreshEnabled() {
        val now = nowMillis()
        repository.servers.value
            .filter { server -> server.enabled }
            .forEach { server ->
                val expireAt = server.toolsExpireAt
                val needsRefresh = server.lastProtocolVersion == null ||
                    (server.lastProtocolVersion == MODERN_STATELESS_PROTOCOL &&
                        (expireAt == null || expireAt <= now))
                if (needsRefresh) refresh(server.id)
            }
    }

    /**
     * 刷新单台服务器的工具目录并持久化。
     *
     * @param serverId 服务器标识
     * @return 刷新后的配置，失败时携带分类异常
     * @author Joker.X
     */
    suspend fun refresh(serverId: String): Result<McpServerConfig> {
        var attempt = 0
        while (true) {
            val config = repository.servers.value.firstOrNull { server -> server.id == serverId }
                ?: return Result.failure(IllegalStateException("MCP 服务器不存在"))
            if (!config.ready) return Result.failure(McpFailure.InvalidEndpoint())
            updateState(McpServerRuntimeState(serverId = serverId, status = McpConnectionStatus.CONNECTING))
            try {
                val token = resolveToken(config)
                val discovery = discover(
                    server = config,
                    bearerToken = token,
                    onUnauthorizedRefresh = { rejected ->
                        if (config.authorizationType == McpAuthorizationType.OAUTH) {
                            oauthManager.refreshOnUnauthorized(config, rejected)
                        } else {
                            null
                        }
                    },
                )
                // 网络请求期间服务器可能被改名、启停或调整工具开关，发现结果写回前读取最新配置，
                // 只合入目录与协议元数据，避免覆盖并发发生的用户修改。
                val latest = repository.servers.value.firstOrNull { server -> server.id == serverId }
                    ?: return Result.failure(IllegalStateException("MCP 服务器不存在"))
                if (!sameDiscoveryTarget(config, latest)) {
                    // 地址、认证方式或协议模式变化后旧发现结果不再适用，按最新配置重新发现一次。
                    if (attempt++ == 0) continue
                    throw IllegalStateException("MCP 服务器配置已变化")
                }
                if (!latest.enabled) {
                    // 发现期间服务器被停用：保留最新配置并清除运行期状态，不发布已停用服务器的连接结果。
                    release(serverId)
                    return Result.success(latest)
                }
                val refreshed = applyDiscovery(latest, discovery)
                val saved = repository.updateServer(refreshed)
                saved.exceptionOrNull()?.let { throw it }
                updateState(
                    McpServerRuntimeState(
                        serverId = serverId,
                        status = McpConnectionStatus.CONNECTED,
                        protocolVersion = discovery.protocolVersion,
                        remoteServerName = discovery.serverName,
                        toolCount = discovery.tools.size,
                        registeredCount = discovery.tools.size,
                        truncated = discovery.truncation != null,
                        truncationReason = discovery.truncation?.wireValue,
                    ),
                )
                return Result.success(refreshed)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                val classified = classify(failure)
                // 只记录服务器标识与失败类别，配置内容与凭据不进入日志。
                AppLogger.e("MCP 服务器连接失败：server=" + serverId + ", code=" + classified.first)
                val latest = repository.servers.value.firstOrNull { server -> server.id == serverId }
                if (latest != null && !latest.enabled) {
                    release(serverId)
                } else {
                    updateState(
                        McpServerRuntimeState(
                            serverId = serverId,
                            status = McpConnectionStatus.FAILED,
                            failureCode = classified.first,
                            failureDetail = classified.second,
                        ),
                    )
                }
                return Result.failure(failure)
            }
        }
    }

    /**
     * 判断两次配置快照是否指向同一发现目标。
     *
     * @param started 发起发现时的配置
     * @param latest 写回前的最新配置
     * @return 地址、认证方式与协议模式均未变化时为 true
     * @author Joker.X
     */
    private fun sameDiscoveryTarget(started: McpServerConfig, latest: McpServerConfig): Boolean =
        started.url == latest.url &&
            started.authorizationType == latest.authorizationType &&
            started.protocolMode == latest.protocolMode

    /**
     * 加载本次运行冻结的 MCP 工具快照。
     *
     * 仅使用本地缓存的工具目录构建快照，远端目录发现转入后台刷新，消息受理不等待网络。
     *
     * @return 冻结快照，不包含可变全局登记表
     * @author Joker.X
     */
    suspend fun loadRunSnapshot(): McpRunSnapshot {
        // 进程重启后受理运行前先确保仓库已从持久化存储读取配置。
        repository.reload()
        val snapshot = McpRunSnapshotLoader(repository).load()
        // 目录缺失或过期的服务器转入应用级后台刷新，结果供后续运行使用。
        scheduleRefreshEnabled()
        return snapshot
    }

    /**
     * 为本次运行冻结快照创建专属工具执行器。
     *
     * @param snapshot 运行快照
     * @return MCP 工具执行器
     * @author Joker.X
     */
    fun createRunExecutor(snapshot: McpRunSnapshot): McpRunToolExecutor =
        McpRunToolExecutor(snapshot, transport, oauthManager)

    /**
     * 释放一台服务器的运行期状态。
     *
     * @param serverId 服务器标识
     * @author Joker.X
     */
    suspend fun release(serverId: String) {
        if (_states.value.containsKey(serverId)) {
            _states.value = _states.value - serverId
        }
    }

    /**
     * 新增服务器：先按草稿认证信息发现工具目录，成功后才保存配置与凭据。
     *
     * @param config 新服务器配置草稿
     * @param bearerToken Bearer 令牌
     * @param oauthCredential OAuth 授权凭据
     * @return 已保存且包含发现结果的配置
     * @author Joker.X
     */
    suspend fun addServer(
        config: McpServerConfig,
        bearerToken: String = "",
        oauthCredential: McpOAuthCredential? = null,
    ): Result<McpServerConfig> {
        if (!config.ready) return Result.failure(McpFailure.InvalidEndpoint())
        return try {
            val token = when (config.authorizationType) {
                McpAuthorizationType.BEARER -> bearerToken.trim().ifBlank { null }
                McpAuthorizationType.OAUTH -> oauthCredential?.accessToken
                else -> null
            }
            val discovery = discover(config, token, onUnauthorizedRefresh = null)
            val withTools = applyDiscovery(config, discovery)
            val saved = repository.addServer(withTools, bearerToken, oauthCredential).getOrThrow()
            updateState(
                McpServerRuntimeState(
                    serverId = saved.id,
                    status = McpConnectionStatus.CONNECTED,
                    protocolVersion = discovery.protocolVersion,
                    remoteServerName = discovery.serverName,
                    toolCount = discovery.tools.size,
                    registeredCount = discovery.tools.size,
                    truncated = discovery.truncation != null,
                    truncationReason = discovery.truncation?.wireValue,
                ),
            )
            Result.success(saved)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    /**
     * 完成 OAuth 授权后以新凭据发现工具并保存。
     *
     * @param server 服务器配置
     * @param credential 新授权凭据
     * @return 保存后的配置
     * @author Joker.X
     */
    suspend fun completeOAuthAuthorization(
        server: McpServerConfig,
        credential: McpOAuthCredential,
    ): Result<McpServerConfig> = try {
        val oauthServer = server.copy(authorizationType = McpAuthorizationType.OAUTH)
        val discovery = discover(oauthServer, credential.accessToken, onUnauthorizedRefresh = null)
        val withTools = applyDiscovery(oauthServer, discovery)
        repository.updateServer(withTools, oauthCredential = credential).getOrThrow()
        // 凭据变更会重置发现状态，另存一次刷新结果以保留协议版本与 TTL。
        repository.updateServer(withTools).getOrThrow()
        updateState(
            McpServerRuntimeState(
                serverId = server.id,
                status = McpConnectionStatus.CONNECTED,
                protocolVersion = discovery.protocolVersion,
                remoteServerName = discovery.serverName,
                toolCount = discovery.tools.size,
                registeredCount = discovery.tools.size,
                truncated = discovery.truncation != null,
                truncationReason = discovery.truncation?.wireValue,
            ),
        )
        Result.success(withTools)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    /**
     * 编辑已有服务器：按草稿配置与可选新凭据发现工具目录，并持久化配置与凭据。
     *
     * @param config 草稿配置
     * @param bearerToken 非 null 时写入的新 Bearer 令牌，空白表示切换为无认证
     * @return 保存后的配置
     * @author Joker.X
     */
    suspend fun refreshWithCredentials(config: McpServerConfig, bearerToken: String? = null): Result<McpServerConfig> {
        if (!config.ready) return Result.failure(McpFailure.InvalidEndpoint())
        return try {
            val effective = if (bearerToken != null) {
                config.copy(
                    authorizationType = if (bearerToken.isBlank()) McpAuthorizationType.NONE else McpAuthorizationType.BEARER,
                )
            } else {
                config
            }
            val token = when (effective.authorizationType) {
                McpAuthorizationType.BEARER -> bearerToken?.trim()?.ifBlank { null } ?: repository.bearerToken(effective.id)
                McpAuthorizationType.OAUTH -> oauthManager.resolveAccessToken(effective)
                else -> null
            }
            val discovery = discover(
                server = effective,
                bearerToken = token,
                onUnauthorizedRefresh = if (effective.authorizationType == McpAuthorizationType.OAUTH) {
                    { rejected -> oauthManager.refreshOnUnauthorized(effective, rejected) }
                } else {
                    null
                },
            )
            val withTools = applyDiscovery(effective, discovery)
            if (bearerToken != null) {
                repository.updateServer(withTools, bearerToken = bearerToken).getOrThrow()
                // 凭据变更后的首次保存会重置发现状态，刷新结果再单独持久化一次以保留协议版本与 TTL。
                repository.updateServer(withTools).getOrThrow()
            } else {
                repository.updateServer(withTools).getOrThrow()
            }
            updateState(
                McpServerRuntimeState(
                    serverId = effective.id,
                    status = McpConnectionStatus.CONNECTED,
                    protocolVersion = discovery.protocolVersion,
                    remoteServerName = discovery.serverName,
                    toolCount = discovery.tools.size,
                    registeredCount = discovery.tools.size,
                    truncated = discovery.truncation != null,
                    truncationReason = discovery.truncation?.wireValue,
                ),
            )
            Result.success(withTools)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    /**
     * 把发现结果合并进配置：工具目录、保留的启用工具、刷新时间、协议版本、TTL 与截断原因。
     *
     * @param config 原配置
     * @param discovery 发现结果
     * @return 合并后的配置
     * @author Joker.X
     */
    internal fun applyDiscovery(config: McpServerConfig, discovery: McpDiscovery): McpServerConfig {
        val refreshedAt = nowMillis()
        val available = discovery.tools.mapTo(mutableSetOf()) { tool -> tool.name }
        return config.copy(
            tools = discovery.tools,
            enabledToolNames = config.enabledToolNames.intersect(available),
            lastRefreshedAt = refreshedAt,
            lastProtocolVersion = discovery.protocolVersion,
            toolsExpireAt = discovery.cacheTtlMs?.let { ttl ->
                if (ttl > Long.MAX_VALUE - refreshedAt) Long.MAX_VALUE else refreshedAt + ttl
            },
            toolsTruncationReason = discovery.truncation,
        )
    }

    /**
     * 测试连接可用性。
     *
     * 只执行发现流程，不登记或持久化工具目录。草稿填写了 Bearer 令牌时使用草稿令牌；
     * OAuth 与其他情况读取安全存储中的凭据。
     *
     * @param config 待测试的服务器配置
     * @param draftBearerToken 草稿中的 Bearer 令牌，null 表示使用已保存凭据
     * @return 连接测试结果
     * @author Joker.X
     */
    suspend fun testConnection(config: McpServerConfig, draftBearerToken: String? = null): McpConnectionTest {
        if (!config.ready) {
            return McpConnectionTest.Failure(
                code = McpFailureCode.INVALID_ENDPOINT,
                detail = "服务器名称或地址为空",
            )
        }
        return try {
            val token = when {
                config.authorizationType == McpAuthorizationType.BEARER && draftBearerToken != null -> draftBearerToken.trim().ifBlank { null }
                else -> resolveToken(config)
            }
            val discovery = discover(
                server = config,
                bearerToken = token,
                onUnauthorizedRefresh = { rejected ->
                    if (config.authorizationType == McpAuthorizationType.OAUTH) {
                        oauthManager.refreshOnUnauthorized(config, rejected)
                    } else {
                        null
                    }
                },
            )
            McpConnectionTest.Success(
                protocolVersion = discovery.protocolVersion,
                serverName = discovery.serverName,
                toolCount = discovery.tools.size,
                truncated = discovery.truncation != null,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            val classified = classify(failure)
            val challenge = (failure as? McpFailure.HttpStatus)?.wwwAuthenticate
                ?.lines()?.let(McpOAuthClient::parseBearerChallenge)
            McpConnectionTest.Failure(
                code = classified.first,
                detail = classified.second,
                oauthChallenge = challenge,
            )
        }
    }

    /**
     * 使用指定凭据发现工具目录。
     *
     * @param server 服务器配置
     * @param bearerToken 访问令牌
     * @param onUnauthorizedRefresh 收到 401 时的刷新回调
     * @return 发现结果
     * @author Joker.X
     */
    private suspend fun discover(
        server: McpServerConfig,
        bearerToken: String?,
        onUnauthorizedRefresh: (suspend (String) -> String?)?,
    ): McpDiscovery {
        val client = McpHttpClient(
            server = server,
            transport = transport,
            bearerToken = bearerToken,
            onUnauthorizedRefresh = onUnauthorizedRefresh,
        )
        return try {
            val discovery = client.discoverTools()
            // 发现完成后释放旧协议会话，避免残留服务端会话占用连接资源。
            runCatching { client.close() }
            discovery
        } catch (failure: Exception) {
            runCatching { client.close() }
            throw failure
        }
    }

    /**
     * 解析服务器访问令牌。
     *
     * @param config 服务器配置
     * @return 访问令牌；无认证为 null
     * @author Joker.X
     */
    private suspend fun resolveToken(config: McpServerConfig): String? = when (config.authorizationType) {
        McpAuthorizationType.BEARER -> repository.bearerToken(config.id)
        McpAuthorizationType.OAUTH -> oauthManager.resolveAccessToken(config)
        else -> null
    }

    /**
     * 更新单台服务器的运行期状态。
     *
     * @param state 最新状态
     * @author Joker.X
     */
    private fun updateState(state: McpServerRuntimeState) {
        _states.value = _states.value + (state.serverId to state)
    }

    /**
     * 把异常归类为失败类别与说明。
     *
     * @param failure 原始异常
     * @return 失败类别与说明
     * @author Joker.X
     */
    private fun classify(failure: Throwable): Pair<McpFailureCode, String> {
        when (failure) {
            is McpFailure -> return failure.code to failure.message.orEmpty()
            is McpOAuthException -> return McpFailureCode.OAUTH_REAUTH_REQUIRED to failure.message.orEmpty()
        }
        return McpFailureCode.UNKNOWN to (failure.message ?: failure.javaClass.simpleName).take(MAX_DETAIL_CHARS)
    }

    private companion object {

        /** 未归类异常的说明最大字符数。 */
        const val MAX_DETAIL_CHARS = 200

        /** 现代无状态协议版本；该协议目录按 TTL 判断过期。 */
        const val MODERN_STATELESS_PROTOCOL = "2026-07-28"
    }
}
