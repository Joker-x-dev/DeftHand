package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.Serializable

/**
 * 订阅账号登录状态。
 *
 * @param authMode 认证方式，API Key 时为 API_KEY
 * @param email 账号邮箱
 * @param displayName 账号显示名
 * @param needsReauthentication 是否需要重新登录
 * @param planEnabled 订阅是否可用
 */
data class ProviderAccountSummary(
    val email: String? = null,
    val displayName: String? = null,
    val needsReauthentication: Boolean = true,
    val planEnabled: Boolean = false,
)

/**
 * 正在等待用户完成的 OAuth 授权提示。
 *
 * @param authorizationUrl 浏览器授权地址
 * @param userCode 设备码登录时展示给用户的代码
 */
data class ProviderLoginPrompt(
    val authorizationUrl: String,
    val userCode: String? = null,
) {
    override fun toString(): String = "ProviderLoginPrompt(redacted)"
}

/**
 * 账号登录流程失败。
 *
 * @param code 稳定错误码
 * @param message 面向用户的失败说明
 */
class ProviderAuthException(val code: String, message: String) : RuntimeException(message)

/**
 * 订阅账号登录的持久化凭据。
 *
 * 只由凭据存储与认证服务读写，不进入供应商配置或模型配置，也不输出到日志。
 *
 * @param authMode 认证方式
 * @param clientId OAuth 客户端标识
 * @param subject 账号主体标识
 * @param email 账号邮箱
 * @param displayName 账号显示名
 * @param accessToken 访问令牌
 * @param refreshToken 刷新令牌
 * @param idToken 身份令牌
 * @param accountId 账号标识（Codex）
 * @param expiresAt 访问令牌过期时间戳（毫秒）
 * @param scopes 已授权范围
 */
@Serializable
data class ProviderCredential(
    val authMode: String,
    val clientId: String = "",
    val subject: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val accessToken: String = "",
    val refreshToken: String = "",
    val idToken: String = "",
    val accountId: String? = null,
    val expiresAt: Long = 0L,
    val scopes: Set<String> = emptySet(),
) {
    /** 订阅当前是否可用：Codex 需要账号标识，Grok 需要授权范围。 */
    val planEnabled: Boolean
        get() = when (authMode) {
            ProviderAuthModes.OPENAI_CHATGPT -> clientId == CodexOAuth.CLIENT_ID && !accountId.isNullOrBlank()
            ProviderAuthModes.XAI_GROK -> "grok-cli:access" in scopes
            else -> false
        }

    /** 构造可展示的账号摘要。 */
    fun summary(): ProviderAccountSummary = ProviderAccountSummary(
        email = email,
        displayName = displayName,
        needsReauthentication = subject == null || accessToken.isBlank() ||
            (authMode == ProviderAuthModes.OPENAI_CHATGPT && !planEnabled),
        planEnabled = planEnabled,
    )

    /** 去除所有令牌后的账号信息，用于更新账号资料时保留失效状态。 */
    fun withoutTokens(): ProviderCredential = copy(
        accessToken = "",
        refreshToken = "",
        idToken = "",
        accountId = null,
        expiresAt = 0L,
    )

    override fun toString(): String = "ProviderCredential(redacted)"
}

/**
 * 凭据绑定快照。
 *
 * 目录拉取时记录连接标识、认证方式与凭据代次，导入模型前再次核对，避免把旧账号的目录写入
 * 已切换认证方式的连接。
 *
 * @param providerId 连接标识
 * @param authMode 认证方式
 * @param generation 凭据代次
 * @param accessToken 发起拉取时使用的访问令牌摘要，仅用于比较
 */
data class ProviderCredentialBinding(
    val providerId: String,
    val authMode: String,
    val generation: Long = 0L,
    val credentialFingerprint: String = "",
)

/**
 * 订阅账号认证端点定义。
 *
 * @param authMode 认证方式
 * @param issuer OAuth 签发方
 * @param authorizationEndpoint 授权端点
 * @param tokenEndpoint 令牌端点
 * @param revocationEndpoint 撤销端点
 * @param clientId OAuth 客户端标识
 * @param scope 授权范围
 * @param deviceAuthorizationEndpoint 设备码授权端点
 * @param refreshable 是否支持刷新令牌
 */
enum class SubscriptionAuthProvider(
    val authMode: String,
    val brand: String,
    val issuer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val revocationEndpoint: String,
    val clientId: String,
    val scope: String,
    val redirectUri: String,
    val deviceAuthorizationEndpoint: String? = null,
    val refreshable: Boolean = false,
) {
    /** OpenAI ChatGPT Codex 订阅，使用授权码加 PKCE 回调。 */
    OPENAI_CODEX(
        authMode = ProviderAuthModes.OPENAI_CHATGPT,
        brand = "Codex",
        issuer = "https://auth.openai.com",
        authorizationEndpoint = "https://auth.openai.com/oauth/authorize",
        tokenEndpoint = "https://auth.openai.com/oauth/token",
        revocationEndpoint = "",
        clientId = CodexOAuth.CLIENT_ID,
        scope = CodexOAuth.SCOPE,
        redirectUri = "http://localhost:1455/auth/callback",
        deviceAuthorizationEndpoint = null,
        refreshable = false,
    ),

    /** xAI Grok 订阅，使用设备码轮询授权。 */
    XAI_GROK(
        authMode = ProviderAuthModes.XAI_GROK,
        brand = "Grok",
        issuer = "https://auth.x.ai",
        authorizationEndpoint = "",
        tokenEndpoint = "https://auth.x.ai/oauth2/token",
        revocationEndpoint = "https://auth.x.ai/oauth2/revoke",
        clientId = CodexOAuth.XAI_CLIENT_ID,
        scope = CodexOAuth.XAI_SCOPE,
        redirectUri = "",
        deviceAuthorizationEndpoint = "https://auth.x.ai/oauth2/device/code",
        refreshable = true,
    ),
    ;

    /** 是否可以发起账号登录：客户端标识、令牌端点与对应授权通道必须完整。 */
    val loginSupported: Boolean
        get() = clientId.isNotBlank() && tokenEndpoint.startsWith("https://") && when {
            deviceAuthorizationEndpoint != null -> deviceAuthorizationEndpoint.startsWith("https://")
            else -> authMode == ProviderAuthModes.OPENAI_CHATGPT && authorizationEndpoint.startsWith("https://")
        }

    companion object {
        /**
         * 按认证方式取认证端点定义。
         *
         * @param authMode 认证方式
         * @return 认证定义，API Key 或未知方式为 null
         */
        fun forAuthMode(authMode: String): SubscriptionAuthProvider? = entries.firstOrNull { it.authMode == authMode }
    }
}

/**
 * OpenAI Codex 订阅 OAuth 常量。
 */
object CodexOAuth {

    /** OAuth 客户端标识。 */
    const val CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann"

    /** 回调端口。 */
    const val CALLBACK_PORT = 1455

    /** 请求来源标识。 */
    const val ORIGINATOR = "defthand"

    /** 授权范围。 */
    const val SCOPE = "openid profile email offline_access"

    /** xAI Grok OAuth 客户端标识。 */
    const val XAI_CLIENT_ID = "b1a00492-073a-47ea-816f-4c329264a828"

    /** xAI Grok 授权范围，包含订阅通道访问所需权限。 */
    const val XAI_SCOPE = "openid profile email offline_access grok-cli:access api:access"
}

/**
 * 供表单使用的认证方式选项辅助。
 */
object ProviderAuthOptionSupport {
    /**
     * 解析连接是否可选择账号登录。
     *
     * @param config 连接配置
     * @return 可选的账号认证方式，仅 API Key 时为 null
     */
    fun accountAuthMode(config: AiProviderConfig): String? {
        if (ProviderAuthModes.isOAuth(config.authMode)) return config.authMode
        val builtin = BuiltinProviders.providerById(config.providerId)
        if (builtin != null && builtin.isBuiltIn) {
            return builtin.accountAuthMode.takeIf { it.isNotBlank() }
        }
        return null
    }
}