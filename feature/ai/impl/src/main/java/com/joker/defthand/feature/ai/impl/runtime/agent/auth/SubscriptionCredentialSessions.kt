package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthException
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCredential
import com.joker.defthand.feature.ai.api.model.agent.ProviderCredentialBinding
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.withLock

/**
 * 订阅账号凭据会话管理。
 *
 * 以连接标识隔离会话：登录写入凭据并递增代次；令牌过期或收到 401 时用刷新锁合并刷新请求；
 * 断开登录会立即清除本地令牌并使旧代次的刷新结果失效，再尽力撤销远端令牌。
 */
/**
 * 检查订阅流程的取消状态。
 *
 * @throws java.util.concurrent.CancellationException 运行已取消时
 */
fun AgentRunControl.throwIfCancelled() {
    if (isCancelled) throw java.util.concurrent.CancellationException("订阅登录已取消")
}

@Singleton
class SubscriptionCredentialSessions @Inject constructor(
    private val oauth: SubscriptionOAuthClient,
) {
    /** 每个连接的会话锁与代次。 */
    private inner class Session {
        /** 凭据状态锁。 */
        val stateLock = ReentrantLock()
        /** 刷新互斥锁。 */
        val refreshLock = ReentrantLock()
        /** 凭据代次。 */
        var generation = 0L
        /** 登录尝试代次。 */
        var loginGeneration = 0L
    }

    /** 连接会话表。 */
    private val sessions = ConcurrentHashMap<String, Session>()

    /** 凭据存储，首次访问时按运行环境初始化。 */
    private val storage: ProviderCredentialStorage by lazy { KeystoreCredentialStorage() }

    /**
     * 获取连接的会话对象。
     *
     * @param providerId 连接标识
     * @return 会话
     */
    private fun session(providerId: String): Session {
        if (providerId.isBlank()) throw ProviderAuthException("oauth_provider_missing", "服务商连接不存在")
        return sessions.computeIfAbsent(providerId) { Session() }
    }

    /**
     * 读取连接在指定认证方式下的账号摘要。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @return 账号摘要，未登录或认证方式不一致时为 null
     */
    fun account(providerId: String, authMode: String): ProviderAccountSummary? {
        val session = session(providerId)
        return session.stateLock.withLock { storage.read(providerId)?.takeIf { it.authMode == authMode }?.summary() }
    }

    /**
     * 读取当前凭据绑定。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @return 凭据绑定
     */
    fun binding(providerId: String, authMode: String): ProviderCredentialBinding {
        val session = session(providerId)
        return session.stateLock.withLock {
            val credential = requireCredential(storage.read(providerId), authMode)
            ProviderCredentialBinding(providerId, authMode, session.generation, fingerprint(credential))
        }
    }

    /**
     * 判断绑定是否仍对应当前有效凭据。
     *
     * @param binding 凭据绑定
     * @return 仍有效时为 true
     */
    fun isCurrent(binding: ProviderCredentialBinding): Boolean {
        val session = session(binding.providerId)
        return session.stateLock.withLock {
            val credential = storage.read(binding.providerId)
            session.generation == binding.generation && credential?.authMode == binding.authMode &&
                credential.subject != null && credential.accessToken.isNotBlank() && credential.planEnabled &&
                fingerprint(credential) == binding.credentialFingerprint
        }
    }

    /**
     * 登录订阅账号并写入凭据。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 运行控制入口
     * @param onPrompt 授权提示回调
     * @return 登录后的账号摘要
     */
    fun login(
        providerId: String,
        authMode: String,
        controller: AgentRunControl,
        onPrompt: (ProviderLoginPrompt) -> Unit,
    ): ProviderAccountSummary {
        val provider = SubscriptionAuthProvider.forAuthMode(authMode)
            ?: throw ProviderAuthException("unsupported_auth_mode", "当前连接不支持账号登录")
        val session = session(providerId)
        val loginGeneration = session.stateLock.withLock { ++session.loginGeneration }
        val credential = oauth.login(provider, controller, onPrompt)
        controller.throwIfCancelled()
        val saved = session.stateLock.withLock {
            controller.throwIfCancelled()
            // 浏览器登录尚未成功时，原会话仍可刷新；取消登录不能丢掉已经轮换的凭据。
            requireGeneration(session.loginGeneration, loginGeneration)
            storage.write(providerId, credential)
            ++session.generation
            credential
        }
        return saved.summary()
    }

    /**
     * 解析可用访问令牌，过期或被拒绝时刷新。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 运行控制入口
     * @param rejectedAccessToken 被服务端拒绝的访问令牌
     * @return 有效访问令牌
     */
    fun accessToken(
        providerId: String,
        authMode: String,
        controller: AgentRunControl,
        rejectedAccessToken: String? = null,
    ): String {
        val session = session(providerId)
        while (!session.refreshLock.tryLock(100, TimeUnit.MILLISECONDS)) controller.throwIfCancelled()
        try {
            controller.throwIfCancelled()
            val (generation, credential) = session.stateLock.withLock {
                session.generation to requireCredential(storage.read(providerId), authMode)
            }
            val rejected = rejectedAccessToken != null && rejectedAccessToken == credential.accessToken
            val expiresSoon = credential.expiresAt <= System.currentTimeMillis() + REFRESH_MARGIN_MS
            if (!rejected && !expiresSoon && credential.expiresAt > System.currentTimeMillis()) return credential.accessToken
            if (credential.refreshToken.isBlank()) {
                invalidate(providerId, session, generation)
                throw ProviderAuthException("oauth_session_expired", "登录已失效，请重新登录")
            }
            val refreshed = try {
                oauth.refresh(credential, controller)
            } catch (error: ProviderAuthException) {
                if (error.code == "oauth_session_expired") invalidate(providerId, session, generation)
                throw error
            }
            // 轮换已在服务端完成，即使调用方刚取消，也先保存有效结果，避免丢失新的 refresh token。
            session.stateLock.withLock {
                requireGeneration(session.generation, generation)
                storage.write(providerId, refreshed)
            }
            controller.throwIfCancelled()
            return requireCredential(refreshed, authMode).accessToken
        } finally {
            session.refreshLock.unlock()
        }
    }

    /**
     * 断开登录并清除本地令牌。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param controller 运行控制入口
     * @return 远端撤销结果，无撤销端点时为 null
     */
    fun disconnect(providerId: String, authMode: String, controller: AgentRunControl): Boolean? {
        val session = session(providerId)
        val credential = session.stateLock.withLock {
            ++session.generation
            ++session.loginGeneration
            val current = try {
                storage.read(providerId)
            } catch (_: ProviderAuthException) {
                storage.delete(providerId)
                return false
            }
            if (current != null && current.authMode == authMode) storage.write(providerId, current.withoutTokens())
            current?.takeIf { it.authMode == authMode }
        } ?: return true
        return try {
            oauth.revoke(credential, controller)
        } catch (_: ProviderAuthException) {
            false
        }
    }

    /**
     * 删除连接的订阅凭据。
     *
     * @param providerId 连接标识
     */
    fun forget(providerId: String) {
        val session = session(providerId)
        session.stateLock.withLock {
            ++session.generation
            ++session.loginGeneration
            storage.delete(providerId)
        }
    }

    /**
     * 使指定代次的访问令牌失效。
     *
     * @param providerId 连接标识
     * @param session 会话
     * @param generation 凭据代次
     */
    private fun invalidate(providerId: String, session: Session, generation: Long) {
        session.stateLock.withLock {
            if (session.generation != generation) return
            storage.read(providerId)?.let { storage.write(providerId, it.withoutTokens()) }
            ++session.generation
        }
    }

    /**
     * 校验凭据可用于指定认证方式的请求。
     *
     * @param credential 凭据
     * @param authMode 认证方式
     * @return 有效凭据
     */
    private fun requireCredential(credential: ProviderCredential?, authMode: String): ProviderCredential {
        if (credential == null || credential.subject == null || credential.authMode != authMode || credential.accessToken.isBlank()) {
            throw ProviderAuthException("oauth_login_required", "请先登录此服务商账号")
        }
        if (!credential.planEnabled) {
            throw ProviderAuthException("oauth_plan_permission_required", "账号凭据不能用于当前订阅连接，请重新登录")
        }
        return credential
    }

    /**
     * 校验会话代次一致。
     *
     * @param current 当前代次
     * @param expected 预期代次
     */
    private fun requireGeneration(current: Long, expected: Long) {
        if (current != expected) throw ProviderAuthException("oauth_session_changed", "登录状态已变更，请重试")
    }

    /**
     * 构造凭据指纹，用于判断目录绑定是否对应当前令牌。
     *
     * @param credential 凭据
     * @return 指纹文本
     */
    private fun fingerprint(credential: ProviderCredential): String =
        credential.accessToken.hashCode().toString() + ":" + credential.expiresAt

    private companion object {
        /** 访问令牌提前刷新余量。 */
        const val REFRESH_MARGIN_MS = 60_000L
    }
}
