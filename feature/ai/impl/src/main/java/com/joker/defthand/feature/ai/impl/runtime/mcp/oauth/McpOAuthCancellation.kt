package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * OAuth 授权流程的取消信号。
 *
 * 浏览器授权与令牌交换可能长时间等待，页面取消或销毁时通过本对象终止回调监听与进行中的请求。
 * 注册的清理动作在取消时立即执行一次，且可在注册时已经取消的情况下同步触发。
 *
 * @author Joker.X
 */
internal class McpOAuthCancellation {

    /** 是否已取消。 */
    private val cancelled = AtomicBoolean(false)

    /** 取消时执行的清理动作。 */
    private val actions = CopyOnWriteArrayList<() -> Unit>()

    /** 是否已取消。 */
    val isCancelled: Boolean
        get() = cancelled.get()

    /**
     * 请求取消并执行全部清理动作。
     *
     * @author Joker.X
     */
    fun cancel() {
        if (!cancelled.compareAndSet(false, true)) return
        actions.forEach { action -> runCatching { action() } }
        actions.clear()
    }

    /**
     * 注册取消时执行的清理动作。
     *
     * @param action 清理动作
     * @return 取消注册的句柄
     * @author Joker.X
     */
    fun onCancel(action: () -> Unit): AutoCloseable {
        if (cancelled.get()) {
            runCatching { action() }
            return AutoCloseable { }
        }
        actions += action
        if (cancelled.get()) {
            action()
            return AutoCloseable { }
        }
        return AutoCloseable { actions.remove(action) }
    }

    /**
     * 已取消时抛出授权取消异常。
     *
     * @throws McpOAuthException 已取消时
     * @author Joker.X
     */
    fun throwIfCancelled() {
        if (cancelled.get()) {
            throw McpOAuthException("mcp_oauth_cancelled", "OAuth 授权已取消")
        }
    }
}

/**
 * MCP OAuth 流程异常。
 *
 * [code] 为稳定原因码，[requiresReauthorization] 表示凭据已失效且需要用户重新授权。
 *
 * @param code 稳定原因码
 * @param message 可读说明
 * @param requiresReauthorization 是否需要重新授权
 * @author Joker.X
 */
internal class McpOAuthException(
    val code: String,
    message: String,
    val requiresReauthorization: Boolean = false,
) : java.io.IOException(message)

/**
 * OAuth 客户端高级覆盖项。
 *
 * @param clientId 用户预注册的 Client ID，非空时跳过动态客户端注册
 * @param clientSecret 用户预注册的 Client Secret
 * @param scope 用户填写的 Scope 覆盖
 * @author Joker.X
 */
internal data class McpOAuthClientOverrides(
    val clientId: String = "",
    val clientSecret: String = "",
    val scope: String = "",
)

/**
 * 解析后的 WWW-Authenticate Bearer 挑战。
 *
 * @param resourceMetadataUrl 受保护资源元数据地址
 * @param scope 挑战声明的 Scope
 * @param error 挑战错误码
 * @param errorDescription 挑战错误说明
 * @author Joker.X
 */
internal data class McpBearerChallenge(
    val resourceMetadataUrl: String? = null,
    val scope: String? = null,
    val error: String? = null,
    val errorDescription: String? = null,
)

/**
 * 发现得到的 OAuth 授权元数据。
 *
 * @param resource 受保护资源标识
 * @param issuer 授权服务签发者
 * @param authorizationEndpoint 授权端点
 * @param tokenEndpoint 令牌端点
 * @param registrationEndpoint 动态客户端注册端点
 * @param revocationEndpoint 令牌撤销端点
 * @param tokenEndpointAuthMethods 令牌端点支持的客户端认证方式
 * @param issParameterSupported 是否支持 RFC 9207 iss 参数
 * @param defaultScope 默认 Scope
 * @author Joker.X
 */
internal data class McpOAuthMetadata(
    val resource: String,
    val issuer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String? = null,
    val revocationEndpoint: String? = null,
    val tokenEndpointAuthMethods: List<String> = emptyList(),
    val issParameterSupported: Boolean = false,
    val defaultScope: String = "",
)
