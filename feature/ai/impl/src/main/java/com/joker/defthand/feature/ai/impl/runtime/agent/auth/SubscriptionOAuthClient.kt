package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import com.joker.defthand.core.network.annotation.ExternalApi
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.CodexOAuth
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthException
import com.joker.defthand.feature.ai.api.model.agent.ProviderCredential
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.SubscriptionAuthProvider
import java.net.ServerSocket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 订阅账号 OAuth 客户端。
 *
 * Codex 使用授权码加 PKCE，并由本机回环端口接收回调；Grok 使用设备码授权，展示验证码后轮询
 * 令牌端点。令牌直接从 TLS 令牌端点返回，账号资料取自响应中的 id_token 载荷，不缓存到配置。
 *
 * @param externalOkHttpClient 外部端点共享客户端
 */
@Singleton
class SubscriptionOAuthClient @Inject constructor(
    @ExternalApi externalOkHttpClient: OkHttpClient,
) {

    /** 网络客户端，订阅登录不走重定向以避免凭据被转发到其他主机。 */
    private val http: OkHttpClient = externalOkHttpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** JSON 解析器。 */
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 发起订阅登录并等待授权完成。
     *
     * @param provider 认证渠道
     * @param controller 运行控制入口，用于取消
     * @param onPrompt 授权提示回调
     * @return 登录后的凭据
     */
    fun login(
        provider: SubscriptionAuthProvider,
        controller: AgentRunControl,
        onPrompt: (ProviderLoginPrompt) -> Unit,
    ): ProviderCredential = when (provider) {
        SubscriptionAuthProvider.OPENAI_CODEX -> loginCodex(controller, onPrompt)
        SubscriptionAuthProvider.XAI_GROK -> loginXai(controller, onPrompt)
    }

    /**
     * Codex 授权码加 PKCE 登录。
     *
     * @param controller 运行控制入口
     * @param onPrompt 授权提示回调
     * @return 凭据
     */
    private fun loginCodex(controller: AgentRunControl, onPrompt: (ProviderLoginPrompt) -> Unit): ProviderCredential {
        val state = randomValue()
        val nonce = randomValue()
        val verifier = randomValue()
        val challenge = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val receiver = LoopbackCallbackReceiver(CodexOAuth.CALLBACK_PORT)
        return receiver.use {
            val redirect = receiver.redirectUri
            val url = "https://auth.openai.com/oauth/authorize?" + formEncode(
                linkedMapOf(
                    "client_id" to CodexOAuth.CLIENT_ID,
                    "response_type" to "code",
                    "redirect_uri" to redirect,
                    "scope" to CodexOAuth.SCOPE,
                    "state" to state,
                    "nonce" to nonce,
                    "code_challenge_method" to "S256",
                    "code_challenge" to challenge,
                    "id_token_add_organizations" to "true",
                    "codex_cli_simplified_flow" to "true",
                    "originator" to CodexOAuth.ORIGINATOR,
                ),
            )
            controller.throwIfCancelled()
            onPrompt(ProviderLoginPrompt(url))
            val code = receiver.awaitCode(state, controller)
            val response = postForm(
                SubscriptionAuthProvider.OPENAI_CODEX.tokenEndpoint,
                linkedMapOf(
                    "grant_type" to "authorization_code",
                    "client_id" to CodexOAuth.CLIENT_ID,
                    "code" to code,
                    "code_verifier" to verifier,
                    "redirect_uri" to redirect,
                ),
                controller,
            )
            credential(response, SubscriptionAuthProvider.OPENAI_CODEX, CodexOAuth.CLIENT_ID, nonce, controller, null)
        }
    }

    /**
     * Grok 设备码登录。
     *
     * @param controller 运行控制入口
     * @param onPrompt 授权提示回调
     * @return 凭据
     */
    private fun loginXai(controller: AgentRunControl, onPrompt: (ProviderLoginPrompt) -> Unit): ProviderCredential {
        val provider = SubscriptionAuthProvider.XAI_GROK
        val authorization = postForm(
            provider.deviceAuthorizationEndpoint ?: error("missing device endpoint"),
            linkedMapOf("client_id" to provider.clientId, "scope" to provider.scope),
            controller,
        )
        val deviceCode = requiredString(authorization, "device_code")
        val userCode = requiredString(authorization, "user_code")
        val verification = stringOf(authorization, "verification_uri_complete")
            ?: requiredString(authorization, "verification_uri")
        val expiresIn = positiveSeconds(authorization, "expires_in")
        var intervalSeconds = if (authorization.containsKey("interval")) positiveSeconds(authorization, "interval") else 5L
        val deadline = System.nanoTime() + expiresIn * 1_000_000_000L
        onPrompt(ProviderLoginPrompt(verification, userCode))
        while (true) {
            val remainingMs = (deadline - System.nanoTime()) / 1_000_000L
            if (remainingMs <= 0) throw ProviderAuthException("oauth_login_expired", "验证码已过期，请重新登录")
            val waitMs = minOf(intervalSeconds * 1_000L, remainingMs)
            val end = System.nanoTime() + waitMs * 1_000_000L
            while (System.nanoTime() < end) {
                controller.throwIfCancelled()
                Thread.sleep(minOf(200L, ((end - System.nanoTime()) / 1_000_000L).coerceAtLeast(1L)))
            }
            controller.throwIfCancelled()
            val response = postFormAllowError(
                provider.tokenEndpoint,
                linkedMapOf(
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    "client_id" to provider.clientId,
                    "device_code" to deviceCode,
                ),
                controller,
            )
            if (response.first) {
                return credential(response.second, provider, provider.clientId, null, controller, null)
            }
            when (stringOf(response.second, "error")) {
                "authorization_pending" -> Unit
                "slow_down" -> intervalSeconds += 5
                "access_denied" -> throw ProviderAuthException("oauth_access_denied", "登录未获授权")
                "expired_token" -> throw ProviderAuthException("oauth_login_expired", "验证码已过期，请重新登录")
                else -> requireSuccess(response.first, response.second)
            }
        }
    }

    /**
     * 刷新订阅凭据。
     *
     * @param credential 原凭据
     * @param controller 运行控制入口
     * @return 刷新后的凭据
     */
    fun refresh(credential: ProviderCredential, controller: AgentRunControl): ProviderCredential {
        val provider = SubscriptionAuthProvider.forAuthMode(credential.authMode)
            ?: throw ProviderAuthException("unsupported_auth_mode", "当前连接不支持账号登录")
        val response = postFormAllowError(
            provider.tokenEndpoint,
            linkedMapOf(
                "grant_type" to "refresh_token",
                "client_id" to credential.clientId,
                "refresh_token" to credential.refreshToken,
            ),
            controller,
        )
        requireSuccess(response.first, response.second)
        return credential(response.second, provider, credential.clientId, null, controller, credential, refreshing = true)
    }

    /**
     * 撤销订阅凭据刷新令牌。
     *
     * @param credential 凭据
     * @param controller 运行控制入口
     * @return 撤销是否成功，无撤销端点时为 null
     */
    fun revoke(credential: ProviderCredential, controller: AgentRunControl): Boolean? {
        if (credential.refreshToken.isBlank()) return true
        val provider = SubscriptionAuthProvider.forAuthMode(credential.authMode) ?: return null
        if (provider.revocationEndpoint.isBlank()) return null
        val response = postFormAllowError(
            provider.revocationEndpoint,
            linkedMapOf(
                "token" to credential.refreshToken,
                "token_type_hint" to "refresh_token",
                "client_id" to credential.clientId,
            ),
            controller,
        )
        return response.first
    }

    /**
     * 由令牌响应构造凭据。
     *
     * @param json 令牌响应
     * @param provider 认证渠道
     * @param clientId 客户端标识
     * @param nonce 预期 nonce，刷新时为 null
     * @param controller 运行控制入口
     * @param previous 刷新前的凭据
     * @param refreshing 是否为刷新
     * @return 凭据
     */
    private fun credential(
        json: JsonObject,
        provider: SubscriptionAuthProvider,
        clientId: String,
        nonce: String?,
        controller: AgentRunControl,
        previous: ProviderCredential?,
        refreshing: Boolean = false,
    ): ProviderCredential {
        controller.throwIfCancelled()
        val accessToken = requiredString(json, "access_token")
        val expiresIn = positiveSeconds(json, "expires_in")
        val idToken = stringOf(json, "id_token")
        val claims = idToken?.let { decodeJwtPayload(it) }
        if (claims != null && nonce != null && stringOf(claims, "nonce") != null && stringOf(claims, "nonce") != nonce) {
            throw ProviderAuthException("oauth_invalid_response", "授权服务返回的数据无效")
        }
        val subject = claims?.let { stringOf(it, "sub") } ?: previous?.subject
        if (subject.isNullOrBlank()) throw ProviderAuthException("oauth_invalid_response", "授权服务返回的数据不完整")
        if (previous?.subject != null && previous.subject != subject) {
            throw ProviderAuthException("oauth_account_mismatch", "登录账号与原账号不一致，请新建服务商连接")
        }
        val scope = stringOf(json, "scope")
        val scopes = scope?.split(' ')?.filter { it.isNotBlank() }?.toSet()
            ?: if (refreshing && previous != null) previous.scopes else provider.scope.split(' ').toSet()
        val accountId = if (provider == SubscriptionAuthProvider.OPENAI_CODEX) codexAccountId(accessToken) else null
        if (provider == SubscriptionAuthProvider.OPENAI_CODEX && accountId.isNullOrBlank()) {
            throw ProviderAuthException("codex_account_missing", "Codex 凭据缺少工作区信息，请重新登录")
        }
        if (refreshing && previous?.accountId != accountId) {
            throw ProviderAuthException("oauth_account_mismatch", "刷新后的账号上下文不一致，请重新登录")
        }
        return ProviderCredential(
            authMode = provider.authMode,
            clientId = clientId,
            subject = subject,
            email = claims?.let { stringOf(it, "email") } ?: previous?.email,
            displayName = claims?.let { stringOf(it, "name") } ?: previous?.displayName,
            accessToken = accessToken,
            refreshToken = stringOf(json, "refresh_token") ?: if (refreshing && previous != null) previous.refreshToken else "",
            idToken = idToken ?: previous?.idToken.orEmpty(),
            accountId = accountId,
            expiresAt = System.currentTimeMillis() + expiresIn * 1_000L,
            scopes = scopes,
        )
    }

    /**
     * 提交表单并返回成功 JSON。
     *
     * @param url 端点
     * @param fields 表单字段
     * @param controller 运行控制入口
     * @return JSON 对象
     */
    private fun postForm(url: String, fields: Map<String, String>, controller: AgentRunControl): JsonObject {
        val response = postFormAllowError(url, fields, controller)
        requireSuccess(response.first, response.second)
        return response.second
    }

    /**
     * 提交表单并返回状态码与 JSON。
     *
     * @param url 端点
     * @param fields 表单字段
     * @param controller 运行控制入口
     * @return HTTP 是否成功与响应 JSON
     */
    private fun postFormAllowError(url: String, fields: Map<String, String>, controller: AgentRunControl): Pair<Boolean, JsonObject> {
        controller.throwIfCancelled()
        val body = FormBody.Builder().apply { fields.forEach { (key, value) -> add(key, value) } }.build()
        val request = Request.Builder().url(url).post(body).header("Accept", "application/json").build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body.string()
                val parsed = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
                response.isSuccessful to parsed
            }
        } catch (cancelled: java.io.IOException) {
            controller.throwIfCancelled()
            throw ProviderAuthException("oauth_network_error", "授权请求失败，请检查网络后重试")
        }
    }

    /**
     * 校验令牌端点响应状态。
     *
     * @param successful HTTP 是否成功
     * @param json 响应 JSON
     */
    private fun requireSuccess(successful: Boolean, json: JsonObject) {
        if (successful) return
        val code = stringOf(json, "error").orEmpty()
        if (code in setOf("invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused")) {
            throw ProviderAuthException("oauth_session_expired", "登录已失效，请重新登录")
        }
        if (code == "invalid_client") throw ProviderAuthException("oauth_client_rejected", "授权服务未接受此客户端")
        throw ProviderAuthException("oauth_request_failed", "授权请求失败，请稍后重试")
    }

    /**
     * 解析凭据的 JWT 载荷。
     *
     * @param token JWT
     * @return 载荷对象，格式无效时为 null
     */
    private fun decodeJwtPayload(token: String): JsonObject? {
        val parts = token.split('.')
        if (parts.size != 3) return null
        return runCatching {
            val decoded = Base64.getUrlDecoder().decode(parts[1])
            json.parseToJsonElement(String(decoded, Charsets.UTF_8)) as? JsonObject
        }.getOrNull()
    }

    /**
     * 从访问令牌载荷读取 Codex 账号标识。
     *
     * @param accessToken 访问令牌
     * @return 账号标识，缺失时为 null
     */
    private fun codexAccountId(accessToken: String): String? =
        decodeJwtPayload(accessToken)?.get("https://api.openai.com/auth")?.let { it as? JsonObject }
            ?.let { stringOf(it, "chatgpt_account_id") }?.takeIf { it.isNotBlank() }

    /**
     * 读取 JSON 字符串字段。
     *
     * @param json 对象
     * @param key 字段名
     * @return 文本，缺失或非字符串时为 null
     */
    private fun stringOf(json: JsonObject, key: String): String? =
        (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

    /**
     * 读取必填字符串字段。
     *
     * @param json 对象
     * @param key 字段名
     * @return 文本
     */
    private fun requiredString(json: JsonObject, key: String): String = stringOf(json, key)
        ?: throw ProviderAuthException("oauth_invalid_response", "授权服务返回的数据不完整")

    /**
     * 读取正整数秒字段。
     *
     * @param json 对象
     * @param key 字段名
     * @return 秒数
     */
    private fun positiveSeconds(json: JsonObject, key: String): Long {
        val value = (json[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
        if (value == null || value !in 1..31_536_000) {
            throw ProviderAuthException("oauth_invalid_response", "授权服务返回的数据无效")
        }
        return value
    }

    /**
     * 生成 PKCE 与 state 随机值。
     *
     * @return URL 安全随机值
     */
    private fun randomValue(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /**
     * 编码查询或表单字段。
     *
     * @param fields 字段表
     * @return 编码后的字符串
     */
    private fun formEncode(fields: Map<String, String>): String =
        fields.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
}
