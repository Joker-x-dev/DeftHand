package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.repository.McpServerRepository
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * MCP OAuth 凭据协调器。
 *
 * 负责按服务器解析访问令牌、在令牌过期或收到 401 时以单飞互斥静默刷新、在授权流程中以浏览器回调换取
 * 凭据并尽力撤销旧令牌。同一服务器的并发刷新只会消耗一次刷新令牌；普通 Bearer 令牌从安全存储读取。
 *
 * @param repository 服务器配置与凭据仓库
 * @param client OAuth 客户端
 * @param dispatcher 阻塞网络与存储操作使用的调度器
 * @param nowMillis 当前时间来源
 * @author Joker.X
 */
@Singleton
internal class McpOAuthManager(
    private val repository: McpServerRepository,
    private val client: McpOAuthClient,
    private val dispatcher: CoroutineDispatcher,
    private val nowMillis: () -> Long,
) {

    /** 依赖注入入口，使用 IO 调度器与系统时钟。 */
    @Inject
    constructor(repository: McpServerRepository, client: McpOAuthClient) : this(
        repository = repository,
        client = client,
        dispatcher = Dispatchers.IO,
        nowMillis = System::currentTimeMillis,
    )

    /** 按服务器标识串行化令牌读取与刷新。 */
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * 解析服务器的访问令牌。
     *
     * Bearer 认证读取安全存储中的令牌；OAuth 认证读取并必要时刷新凭据；其他认证方式返回 null。
     *
     * @param server 服务器配置
     * @param cancellation 取消信号
     * @return 访问令牌，无认证或未授权时为 null
     * @author Joker.X
     */
    suspend fun resolveAccessToken(
        server: McpServerConfig,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
    ): String? = when (server.authorizationType) {
        McpAuthorizationType.BEARER -> repository.bearerToken(server.id)
        McpAuthorizationType.OAUTH -> resolveOAuthToken(server.id, rejectedToken = null, cancellation = cancellation)
        else -> null
    }

    /**
     * 收到服务器拒绝后刷新令牌。
     *
     * 仅对 OAuth 认证生效；若当前令牌已由其他调用刷新，则直接返回新的访问令牌，否则强制刷新一次。
     *
     * @param server 服务器配置
     * @param rejectedToken 被服务器拒绝的旧令牌
     * @param cancellation 取消信号
     * @return 新访问令牌，刷新失败时为 null
     * @author Joker.X
     */
    suspend fun refreshOnUnauthorized(
        server: McpServerConfig,
        rejectedToken: String,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
    ): String? {
        if (server.authorizationType != McpAuthorizationType.OAUTH) return null
        return runCatching {
            resolveOAuthToken(server.id, rejectedToken = rejectedToken, cancellation = cancellation)
        }.getOrNull()
    }

    /**
     * 执行 OAuth 浏览器授权。
     *
     * @param serverUrl MCP 端点地址
     * @param overrides 高级覆盖项
     * @param initialChallenge 预解析的 Bearer 挑战
     * @param cancellation 取消信号
     * @param onAuthorizationUrl 授权地址回调
     * @return 授权凭据
     * @author Joker.X
     */
    suspend fun authorize(
        serverUrl: String,
        overrides: McpOAuthClientOverrides = McpOAuthClientOverrides(),
        initialChallenge: McpBearerChallenge? = null,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
        onAuthorizationUrl: (String) -> Unit,
    ): McpOAuthCredential = withContext(dispatcher) {
        client.authorize(
            serverUrl = serverUrl,
            overrides = overrides,
            initialChallenge = initialChallenge,
            cancellation = cancellation,
            onAuthorizationUrl = onAuthorizationUrl,
        )
    }

    /**
     * 尽力撤销旧凭据。
     *
     * 撤销失败不影响本地凭据清理，授权服务按其自身超时回收令牌。
     *
     * @param credential 待撤销凭据
     * @author Joker.X
     */
    suspend fun revokeBestEffort(credential: McpOAuthCredential?) {
        if (credential == null || credential.revocationEndpoint.isNullOrBlank()) return
        withContext(dispatcher) {
            runCatching { client.revoke(credential) }
        }
    }

    /**
     * 读取并必要时刷新 OAuth 访问令牌。
     *
     * @param serverId 服务器标识
     * @param rejectedToken 服务器拒绝的旧令牌
     * @param cancellation 取消信号
     * @return 可用访问令牌
     * @throws McpOAuthException 缺少凭据、刷新失败或需要重新授权时
     * @author Joker.X
     */
    private suspend fun resolveOAuthToken(
        serverId: String,
        rejectedToken: String?,
        cancellation: McpOAuthCancellation,
    ): String {
        val lock = locks.computeIfAbsent(serverId) { Mutex() }
        return lock.withLock {
            cancellation.throwIfCancelled()
            val credential = withContext(dispatcher) { repository.oauthCredential(serverId) }
                ?: throw McpOAuthException("mcp_oauth_reauth_required", "OAuth 授权已失效，请重新授权", requiresReauthorization = true)
            val now = nowMillis()
            val rejected = rejectedToken != null && rejectedToken == credential.accessToken
            if (credential.isAuthorized && !rejected && !credential.isExpiredOrExpiring(now)) {
                return@withLock credential.accessToken
            }
            if (credential.refreshToken.isBlank()) {
                if (credential.isAuthorized || !credential.needsReauthorization) {
                    withContext(dispatcher) {
                        runCatching { repository.saveOAuthCredential(serverId, credential.withoutTokens()) }
                    }
                }
                throw McpOAuthException("mcp_oauth_reauth_required", "OAuth 授权已失效，请重新授权", requiresReauthorization = true)
            }
            val refreshed = try {
                withContext(dispatcher) { client.refresh(credential, cancellation) }
            } catch (error: McpOAuthException) {
                if (error.requiresReauthorization) {
                    withContext(dispatcher) {
                        runCatching { repository.saveOAuthCredential(serverId, credential.withoutTokens()) }
                    }
                }
                throw error
            }
            withContext(dispatcher) {
                repository.saveOAuthCredential(serverId, refreshed).getOrThrow()
            }
            refreshed.accessToken
        }
    }
}
