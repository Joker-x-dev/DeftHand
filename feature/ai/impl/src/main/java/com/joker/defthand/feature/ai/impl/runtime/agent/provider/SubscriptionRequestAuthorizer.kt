package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.CodexOAuth
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthException
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderConnectionProfile
import com.joker.defthand.feature.ai.impl.runtime.agent.auth.SubscriptionCredentialSessions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * 推送式订阅凭据请求入口。
 *
 * 订阅通道在发送前注入访问令牌；请求目标必须严格属于官方连接配置，订阅凭据不会发往自定义端点。
 * 收到 401 时先刷新一次令牌并只重放尚未消费响应头的请求，已经开始的流式响应不重放。
 *
 * @param sessions 订阅凭据会话
 */
@Singleton
class SubscriptionRequestAuthorizer @Inject constructor(
    private val sessions: SubscriptionCredentialSessions,

) {

    /**
     * 执行带订阅认证的请求。
     *
     * @param providerId 连接标识
     * @param authMode 认证方式
     * @param request 未认证请求
     * @param controller 运行控制入口
     * @param client 客户端
     * @param consume 响应处理
     * @return 响应处理结果
     */
    fun <T> execute(
        providerId: String,
        authMode: String,
        request: Request,
        controller: AgentRunControl,
        client: OkHttpClient,
        consume: (Response) -> T,
    ): T {
        val profile = ProviderConnectionProfile.forAuthMode(authMode)
        requireTarget(profile, request.url)
        val httpClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        var rejectedToken: String? = null
        var refreshed = false
        while (true) {
            controller.throwIfCancelled()
            val token = profile?.let { sessions.accessToken(providerId, authMode, controller, rejectedToken) }
            val authorized = if (token == null) request else request.newBuilder()
                .header("Authorization", "Bearer $token")
                .apply {
                    if (profile == ProviderConnectionProfile.OPENAI_CODEX) {
                        val accountId = codexAccountId(token)
                        header("ChatGPT-Account-Id", accountId)
                    }
                }
                .build()
            val call = httpClient.newCall(authorized)
            controller.addCancelListener { call.cancel() }.use {
                call.execute().use responseBlock@{ response ->
                    if (profile != null && response.code == 401 && !refreshed) {
                        rejectedToken = token
                        refreshed = true
                        return@responseBlock Unit
                    } else if (profile != null && response.code == 401) {
                        throw ProviderAuthException("oauth_unauthorized", "订阅登录已失效，请重新登录服务商账户")
                    } else {
                        return consume(response)
                    }
                }
            }
            // 仅重放尚未把响应交给调用方的 401 请求。
        }
    }

    /**
     * 校验请求目标为订阅通道官方端点。
     *
     * @param profile 订阅连接配置
     * @param url 实际请求地址
     */
    private fun requireTarget(profile: ProviderConnectionProfile?, url: HttpUrl) {
        if (profile == null) return
        val allowed = url.toString().trimEnd('/') == profile.modelsUrl || url.toString() == profile.inferenceUrl
        require(allowed) { "订阅凭据只能用于对应服务商的官方模型接口" }
    }

    /**
     * 从访问令牌读取 Codex 账号上下文。
     *
     * @param token 访问令牌
     * @return 账号标识
     */
    private fun codexAccountId(token: String): String {
        val parts = token.split('.')
        val payload = runCatching {
            val bytes = java.util.Base64.getUrlDecoder().decode(parts.getOrNull(1).orEmpty())
            kotlinx.serialization.json.Json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
        }.getOrNull() ?: throw ProviderAuthException("codex_account_missing", "Codex 凭据缺少工作区信息，请重新登录")
        val auth = payload["https://api.openai.com/auth"] as? JsonObject
        val id = (auth?.get("chatgpt_account_id") as? kotlinx.serialization.json.JsonPrimitive)?.content
        if (id.isNullOrBlank()) throw ProviderAuthException("codex_account_missing", "Codex 凭据缺少工作区信息，请重新登录")
        return id
    }
}
