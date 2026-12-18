package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderConnectionProfile
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import java.util.UUID
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Provider 请求头构建。
 *
 * 统一设置客户端身份与用户自定义请求头，并按服务商主机补充会话路由头。
 * 账号订阅通道的认证头由订阅凭据层在发送前补充，不属于本类的职责。
 *
 * @author Joker.X
 */
internal object ProviderRequestHeaders {

    /** 客户端身份，服务商据此识别调用来源。 */
    const val USER_AGENT = "DeftHand"

    /** 需要按会话路由的主机。 */
    private const val SESSION_ROUTING_HOST = "opencode.ai"

    /** Grok 订阅代理协议版本号。 */
    private const val GROK_PROTOCOL_VERSION = "1.0.77"

    /**
     * 合并请求头。
     *
     * @param builder 请求头构建器
     * @param baseUrl 服务商基础地址，用于判断会话路由需求
     * @param customHeaders 用户声明的自定义请求头
     * @param sessionId 会话标识，同一会话路由到同一后端即可保持连续性
     * @author Joker.X
     */
    fun mergeInto(
        builder: Headers.Builder,
        baseUrl: String,
        customHeaders: List<ProviderCustomHeader>,
        sessionId: String = UUID.randomUUID().toString(),
        authMode: String = ProviderAuthModes.API_KEY,
        model: String? = null,
    ) {
        val profile = ProviderConnectionProfile.forAuthMode(authMode)
        if (profile != null) {
            require(customHeaders.none { isSubscriptionManagedHeader(it.name) }) {
                "订阅连接的认证、Cookie 与路由请求头由应用管理，不能自定义覆盖"
            }
        }
        builder.set("User-Agent", USER_AGENT)
        CustomHeaderFilter.mergeInto(builder, customHeaders)
        if (profile == ProviderConnectionProfile.XAI_GROK) {
            builder.set("X-XAI-Token-Auth", "xai-grok-cli")
            builder.set("x-grok-client-version", GROK_PROTOCOL_VERSION)
            model?.let { builder.set("x-grok-model-override", it) }
        }
        if (profile == ProviderConnectionProfile.OPENAI_CODEX) {
            builder.set("originator", "defthand")
            builder.set("OpenAI-Beta", "responses=experimental")
            builder.set("session-id", sessionId)
        }
        if (baseUrl.toHttpUrlOrNull()?.host.equals("openrouter.ai", ignoreCase = true) && builder["x-session-id"] == null) {
            builder.set("x-session-id", UUID.nameUUIDFromBytes(sessionId.toByteArray(Charsets.UTF_8)).toString())
        }
        if (baseUrl.toHttpUrlOrNull()?.host == SESSION_ROUTING_HOST) {
            builder.set(
                "x-opencode-session",
                UUID.nameUUIDFromBytes(sessionId.toByteArray(Charsets.UTF_8)).toString(),
            )
        }
    }

    /**
     * 判断名称是否由订阅通道托管。
     *
     * @param name 请求头名称
     * @return 由认证、Cookie 或路由层托管时为 true
     */
    private fun isSubscriptionManagedHeader(name: String): Boolean {
        val normalized = name.trim().lowercase()
        return CustomHeaderFilter.isForbidden(normalized) || normalized in setOf(
            "cookie", "proxy-authorization", "api-key", "user-agent", "origin", "referer", "originator", "session-id",
        ) || normalized.startsWith("x-grok-") || normalized.startsWith("x-xai-") ||
            normalized.startsWith("openai-") || normalized.startsWith("x-openai-") ||
            normalized.startsWith("chatgpt-") || normalized == "x-authenticateresponse"
    }
}