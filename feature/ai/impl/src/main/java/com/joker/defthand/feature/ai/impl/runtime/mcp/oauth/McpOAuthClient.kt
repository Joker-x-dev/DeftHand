package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import com.joker.defthand.feature.ai.api.model.mcp.McpOAuthCredential
import java.io.IOException
import java.net.InetAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * MCP OAuth 2.1 客户端。
 *
 * 覆盖受保护资源元数据发现（RFC 9728）、授权服务元数据发现（RFC 8414 / OIDC Discovery）、
 * 动态客户端注册（RFC 7591）、PKCE S256、资源指示（RFC 8707）、iss 参数（RFC 9207）与令牌撤销（RFC 7009）。
 * 所有网络访问经由 [http]，时钟与回调接收器可替换，以便单元测试用假实现与假时钟验证。
 *
 * @param http OAuth 流程 HTTP 实现
 * @param callbackReceiverFactory 本地回调接收器工厂
 * @param nowMillis 当前时间来源
 * @author Joker.X
 */
internal class McpOAuthClient(
    private val http: McpOAuthHttp,
    private val callbackReceiverFactory: (expectedIssuer: String, requireIssuer: Boolean) -> McpLoopbackCallbackReceiver =
        { issuer, requireIssuer -> McpLoopbackCallbackReceiver(expectedIssuer = issuer, requireIssuer = requireIssuer) },
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    /**
     * 发现 OAuth 授权元数据。
     *
     * 先探测受保护资源挑战或从 401/403 响应头解析，再按 RFC 9728 顺序获取受保护资源元数据，
     * 按 RFC 8414 / OIDC Discovery 顺序获取授权服务元数据，最后确定默认 Scope。
     *
     * @param serverUrl MCP 端点地址
     * @param initialChallenge 预解析的 Bearer 挑战
     * @param cancellation 取消信号
     * @return 授权元数据
     * @author Joker.X
     */
    fun discoverMetadata(
        serverUrl: String,
        initialChallenge: McpBearerChallenge? = null,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
    ): McpOAuthMetadata {
        val canonicalResource = canonicalResourceUrl(serverUrl)
        val challenge = initialChallenge ?: probeChallenge(canonicalResource, cancellation)
        val prm = fetchProtectedResourceMetadata(canonicalResource, challenge?.resourceMetadataUrl, cancellation)
        val resource = prm?.resource ?: canonicalResource
        val issuerUrl = prm?.authorizationServers?.firstOrNull()
            ?: canonicalResource.toHttpUrlOrNull()?.let { url ->
                url.scheme + "://" + url.host + explicitPortSuffix(url)
            }
            ?: throw McpOAuthException("mcp_oauth_discovery_failed", "无法发现此 MCP 服务器的 OAuth 授权配置")
        val asMetadata = fetchAuthorizationServerMetadata(issuerUrl, cancellation)
            ?: throw McpOAuthException("mcp_oauth_discovery_failed", "无法发现此 MCP 服务器的 OAuth 授权配置")
        val scope = challenge?.scope?.takeIf(String::isNotBlank)
            ?: prm?.scopesSupported?.takeIf(List<String>::isNotEmpty)?.joinToString(" ")
            ?: asMetadata.scopesSupported.takeIf(List<String>::isNotEmpty)?.joinToString(" ")
            ?: ""
        return McpOAuthMetadata(
            resource = resource,
            issuer = asMetadata.issuer,
            authorizationEndpoint = asMetadata.authorizationEndpoint,
            tokenEndpoint = asMetadata.tokenEndpoint,
            registrationEndpoint = asMetadata.registrationEndpoint,
            revocationEndpoint = asMetadata.revocationEndpoint,
            tokenEndpointAuthMethods = asMetadata.tokenEndpointAuthMethods,
            issParameterSupported = asMetadata.issParameterSupported,
            defaultScope = scope,
        )
    }

    /**
     * 执行浏览器授权流程并返回 OAuth 凭据。
     *
     * 发现元数据、启动本地回环回调接收器、解析或动态注册客户端，生成 PKCE verifier/challenge 与 state，
     * 通过 [onAuthorizationUrl] 把授权地址交给界面打开浏览器，等待回调后用授权码换取令牌。
     *
     * @param serverUrl MCP 端点地址
     * @param overrides 用户高级覆盖项
     * @param initialChallenge 预解析的 Bearer 挑战
     * @param cancellation 取消信号
     * @param onAuthorizationUrl 授权地址回调
     * @return 授权凭据
     * @author Joker.X
     */
    fun authorize(
        serverUrl: String,
        overrides: McpOAuthClientOverrides = McpOAuthClientOverrides(),
        initialChallenge: McpBearerChallenge? = null,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
        onAuthorizationUrl: (String) -> Unit,
    ): McpOAuthCredential {
        val metadata = discoverMetadata(serverUrl, initialChallenge, cancellation)
        val receiver = try {
            callbackReceiverFactory(metadata.issuer, metadata.issParameterSupported)
        } catch (_: IOException) {
            throw McpOAuthException("mcp_oauth_callback_unavailable", "无法接收登录回调，请重试")
        }
        return receiver.use { loopback ->
            val client = resolveClient(metadata, overrides, loopback.redirectUri, cancellation)
            val state = randomBase64Url()
            val codeVerifier = randomBase64Url()
            val codeChallenge = sha256Base64Url(codeVerifier)
            val scope = overrides.scope.trim().ifEmpty { metadata.defaultScope }
            val authUrl = metadata.authorizationEndpoint.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("response_type", "code")
                ?.addQueryParameter("client_id", client.clientId)
                ?.addQueryParameter("redirect_uri", loopback.redirectUri)
                ?.addQueryParameter("state", state)
                ?.addQueryParameter("code_challenge", codeChallenge)
                ?.addQueryParameter("code_challenge_method", "S256")
                ?.addQueryParameter("resource", metadata.resource)
                ?.apply { if (scope.isNotBlank()) addQueryParameter("scope", scope) }
                ?.build()
                ?.toString()
                ?: throw McpOAuthException("mcp_oauth_invalid_metadata", "OAuth 授权元数据无效")
            cancellation.throwIfCancelled()
            onAuthorizationUrl(authUrl)
            val code = loopback.awaitCode(state, cancellation)
            val tokenForm = linkedMapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to loopback.redirectUri,
                "code_verifier" to codeVerifier,
                "resource" to metadata.resource,
            )
            val response = postTokenRequest(
                endpoint = metadata.tokenEndpoint,
                form = tokenForm,
                clientId = client.clientId,
                clientSecret = client.clientSecret,
                authMethod = client.tokenEndpointAuthMethod,
                cancellation = cancellation,
            )
            requireTokenSuccess(response, refreshing = false)
            parseCredential(
                json = response.json,
                metadata = metadata,
                client = client,
                overrides = overrides,
                fallbackScope = scope,
                previous = null,
            )
        }
    }

    /**
     * 使用刷新令牌换取新凭据。
     *
     * @param credential 旧凭据
     * @param cancellation 取消信号
     * @return 更新后的凭据，未返回刷新令牌时沿用旧值
     * @author Joker.X
     */
    fun refresh(
        credential: McpOAuthCredential,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
    ): McpOAuthCredential {
        if (credential.refreshToken.isBlank() || credential.tokenEndpoint.isBlank() || credential.clientId.isBlank()) {
            throw McpOAuthException("mcp_oauth_reauth_required", "OAuth 授权已失效，请重新授权", requiresReauthorization = true)
        }
        val safeTokenEndpoint = validateOAuthUrl(credential.tokenEndpoint)
            ?: throw McpOAuthException("mcp_oauth_invalid_metadata", "OAuth 授权元数据无效", requiresReauthorization = true)
        val form = linkedMapOf(
            "grant_type" to "refresh_token",
            "refresh_token" to credential.refreshToken,
        )
        if (credential.resource.isNotBlank()) form["resource"] = credential.resource
        val response = postTokenRequest(
            endpoint = safeTokenEndpoint,
            form = form,
            clientId = credential.clientId,
            clientSecret = credential.clientSecret,
            authMethod = credential.tokenEndpointAuthMethod,
            cancellation = cancellation,
        )
        requireTokenSuccess(response, refreshing = true)
        val metadata = McpOAuthMetadata(
            resource = credential.resource,
            issuer = credential.issuer,
            authorizationEndpoint = credential.authorizationEndpoint,
            tokenEndpoint = safeTokenEndpoint,
            revocationEndpoint = credential.revocationEndpoint,
            defaultScope = credential.scope,
        )
        val client = RegisteredClient(
            clientId = credential.clientId,
            clientSecret = credential.clientSecret,
            tokenEndpointAuthMethod = credential.tokenEndpointAuthMethod,
        )
        val overrides = McpOAuthClientOverrides(
            clientId = credential.customClientId,
            clientSecret = credential.customClientSecret,
            scope = credential.customScope,
        )
        return parseCredential(
            json = response.json,
            metadata = metadata,
            client = client,
            overrides = overrides,
            fallbackScope = credential.scope,
            previous = credential,
        )
    }

    /**
     * 尽力撤销令牌。
     *
     * 优先撤销刷新令牌，其次访问令牌；未配置撤销端点或缺少必要字段时视为成功。
     *
     * @param credential 凭据
     * @param cancellation 取消信号
     * @return 授权服务确认撤销时为 true
     * @author Joker.X
     */
    fun revoke(
        credential: McpOAuthCredential,
        cancellation: McpOAuthCancellation = McpOAuthCancellation(),
    ): Boolean {
        val endpoint = credential.revocationEndpoint?.let(::validateOAuthUrl) ?: return true
        val token = credential.refreshToken.ifBlank { credential.accessToken }
        if (token.isBlank() || credential.clientId.isBlank()) return true
        val form = linkedMapOf(
            "token" to token,
            "token_type_hint" to if (credential.refreshToken.isNotBlank()) "refresh_token" else "access_token",
        )
        return runCatching {
            postTokenRequest(
                endpoint = endpoint,
                form = form,
                clientId = credential.clientId,
                clientSecret = credential.clientSecret,
                authMethod = credential.tokenEndpointAuthMethod,
                cancellation = cancellation,
            ).successful
        }.getOrDefault(false)
    }

    /**
     * 解析客户端：高级选项提供 Client ID 时使用预注册客户端，否则动态注册。
     *
     * @param metadata 授权元数据
     * @param overrides 覆盖项
     * @param redirectUri 回调地址
     * @param cancellation 取消信号
     * @return 已注册客户端
     * @author Joker.X
     */
    private fun resolveClient(
        metadata: McpOAuthMetadata,
        overrides: McpOAuthClientOverrides,
        redirectUri: String,
        cancellation: McpOAuthCancellation,
    ): RegisteredClient {
        val manualClientId = overrides.clientId.trim()
        val manualSecret = overrides.clientSecret.trim()
        if (manualClientId.isNotEmpty()) {
            val authMethod = chooseTokenAuthMethod(
                hasSecret = manualSecret.isNotEmpty(),
                supported = metadata.tokenEndpointAuthMethods,
            )
            return RegisteredClient(manualClientId, manualSecret, authMethod)
        }
        val registrationEndpoint = metadata.registrationEndpoint ?: throw McpOAuthException(
            "mcp_oauth_registration_unsupported",
            "此服务器不支持动态客户端注册，请在高级选项中填写预注册的 Client ID",
        )
        val preferredAuth = if (metadata.tokenEndpointAuthMethods.isEmpty() || "none" in metadata.tokenEndpointAuthMethods) {
            "none"
        } else {
            metadata.tokenEndpointAuthMethods.first()
        }
        val requestBody = buildJsonObject {
            put("client_name", "DeftHand")
            put("redirect_uris", buildJsonArray { add(JsonPrimitive(redirectUri)) })
            put("grant_types", buildJsonArray { add(JsonPrimitive("authorization_code")); add(JsonPrimitive("refresh_token")) })
            put("response_types", buildJsonArray { add(JsonPrimitive("code")) })
            put("token_endpoint_auth_method", preferredAuth)
        }
        val response = try {
            http.postJson(registrationEndpoint, requestBody, cancellation)
        } catch (error: McpOAuthException) {
            throw McpOAuthException(error.code, error.message ?: "无法连接 MCP 服务器")
        }
        if (!response.successful) {
            throw McpOAuthException(
                "mcp_oauth_registration_failed",
                "动态注册 OAuth 客户端失败（HTTP " + response.status + "）",
            )
        }
        val clientId = response.json.stringOrNull("client_id")?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 2_048 }
            ?: throw McpOAuthException("mcp_oauth_registration_failed", "OAuth 授权元数据无效")
        val clientSecret = response.json.stringOrNull("client_secret")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val declaredMethod = response.json.stringOrNull("token_endpoint_auth_method")
            ?.takeIf { it.isNotBlank() && it != "null" }
        val effectiveMethod = declaredMethod ?: chooseTokenAuthMethod(
            hasSecret = clientSecret.isNotEmpty(),
            supported = metadata.tokenEndpointAuthMethods,
        )
        return RegisteredClient(clientId, clientSecret, effectiveMethod)
    }

    /**
     * 发送令牌端点表单请求并组装客户端认证信息。
     *
     * @param endpoint 令牌或撤销端点
     * @param form 表单字段（可被追加客户端字段）
     * @param clientId 客户端标识
     * @param clientSecret 客户端密钥
     * @param authMethod 令牌端点认证方式
     * @param cancellation 取消信号
     * @return 响应
     * @author Joker.X
     */
    private fun postTokenRequest(
        endpoint: String,
        form: MutableMap<String, String>,
        clientId: String,
        clientSecret: String,
        authMethod: String,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse {
        val headers = mutableMapOf<String, String>()
        when {
            authMethod == "client_secret_basic" && clientSecret.isNotEmpty() -> {
                val encoded = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).toByteArray(Charsets.UTF_8))
                headers["Authorization"] = "Basic $encoded"
            }

            clientSecret.isNotEmpty() -> {
                form["client_id"] = clientId
                form["client_secret"] = clientSecret
            }

            else -> form["client_id"] = clientId
        }
        return try {
            http.postForm(endpoint, form, headers, cancellation)
        } catch (error: McpOAuthException) {
            throw McpOAuthException(error.code, error.message ?: "无法连接 MCP 服务器")
        }
    }

    /**
     * 校验令牌端点响应是否成功。
     *
     * @param response 响应
     * @param refreshing 是否为刷新请求
     * @throws McpOAuthException 失败时
     * @author Joker.X
     */
    private fun requireTokenSuccess(response: McpOAuthHttpResponse, refreshing: Boolean) {
        if (response.successful) return
        if (response.errorCode in TERMINAL_OAUTH_ERRORS) {
            throw McpOAuthException("mcp_oauth_reauth_required", "OAuth 授权已失效，请重新授权", requiresReauthorization = true)
        }
        throw McpOAuthException(
            if (refreshing) "mcp_oauth_refresh_failed" else "mcp_oauth_token_exchange_failed",
            "授权请求失败（HTTP " + response.status + "），请稍后重试",
        )
    }

    /**
     * 解析令牌响应并组装凭据快照。
     *
     * @param json 令牌响应 JSON
     * @param metadata 授权元数据
     * @param client 客户端信息
     * @param overrides 高级覆盖项
     * @param fallbackScope 默认 Scope
     * @param previous 刷新前的旧凭据
     * @return 凭据快照
     * @author Joker.X
     */
    private fun parseCredential(
        json: JsonObject,
        metadata: McpOAuthMetadata,
        client: RegisteredClient,
        overrides: McpOAuthClientOverrides,
        fallbackScope: String,
        previous: McpOAuthCredential?,
    ): McpOAuthCredential {
        val accessToken = json.stringOrNull("access_token")
            ?.takeIf { it.isNotBlank() && it != "null" && it.length <= 65_536 }
            ?: throw McpOAuthException("mcp_oauth_invalid_token", "授权服务返回的数据不完整")
        val tokenType = json.stringOrNull("token_type")?.takeIf { it.isNotBlank() && it != "null" }
        if (tokenType != null && !tokenType.equals("Bearer", ignoreCase = true)) {
            throw McpOAuthException("mcp_oauth_invalid_token", "授权服务返回的数据无效")
        }
        val expiresAt = when (val raw = json["expires_in"]) {
            is JsonPrimitive -> {
                val seconds = raw.content.toLongOrNull() ?: -1L
                if (seconds in 1L..31_536_000L) nowMillis() + seconds * 1_000L else null
            }

            else -> null
        }
        val refreshToken = json.stringOrNull("refresh_token")
            ?.takeIf { it.isNotBlank() && it != "null" && it.length <= 65_536 }
            ?: previous?.refreshToken.orEmpty()
        val scope = json.stringOrNull("scope")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: previous?.scope?.takeIf(String::isNotBlank)
            ?: fallbackScope
        return McpOAuthCredential(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expiresAt,
            scope = scope,
            clientId = client.clientId,
            clientSecret = client.clientSecret,
            tokenEndpointAuthMethod = client.tokenEndpointAuthMethod,
            issuer = metadata.issuer,
            authorizationEndpoint = metadata.authorizationEndpoint,
            tokenEndpoint = metadata.tokenEndpoint,
            revocationEndpoint = metadata.revocationEndpoint,
            resource = metadata.resource,
            customClientId = overrides.clientId.trim(),
            customClientSecret = overrides.clientSecret.trim(),
            customScope = overrides.scope.trim(),
            needsReauthorization = false,
        )
    }

    /**
     * 探测 MCP 端点是否返回 Bearer 挑战。
     *
     * @param serverUrl MCP 端点
     * @param cancellation 取消信号
     * @return 解析后的挑战，未返回 401/403 时为 null
     * @author Joker.X
     */
    private fun probeChallenge(serverUrl: String, cancellation: McpOAuthCancellation): McpBearerChallenge? {
        return try {
            http.probeBearerHeaders(serverUrl, cancellation)?.let(::parseBearerChallenge)
        } catch (_: IOException) {
            cancellation.throwIfCancelled()
            null
        }
    }

    /**
     * 获取受保护资源元数据。
     *
     * @param serverUrl 规范化后的资源地址
     * @param headerMetadataUrl 挑战给出的元数据地址
     * @param cancellation 取消信号
     * @return 元数据，未发现时为 null
     * @author Joker.X
     */
    private fun fetchProtectedResourceMetadata(
        serverUrl: String,
        headerMetadataUrl: String?,
        cancellation: McpOAuthCancellation,
    ): ProtectedResourceMetadata? {
        for (candidate in protectedResourceMetadataUrls(serverUrl, headerMetadataUrl)) {
            val response = try {
                http.get(candidate, cancellation)
            } catch (_: McpOAuthException) {
                cancellation.throwIfCancelled()
                continue
            }
            if (!response.successful) continue
            val json = response.json
            val servers = json.stringList("authorization_servers").mapNotNull(::validateOAuthUrl)
            if (servers.isEmpty()) continue
            val resource = json.stringOrNull("resource")?.takeIf(String::isNotBlank)?.let(::validateOAuthUrl)
            val scopes = json.stringList("scopes_supported")
            return ProtectedResourceMetadata(resource = resource, authorizationServers = servers, scopesSupported = scopes)
        }
        return null
    }

    /**
     * 获取授权服务元数据。
     *
     * @param issuerUrl 授权服务签发者地址
     * @param cancellation 取消信号
     * @return 元数据，未发现时为 null
     * @author Joker.X
     */
    private fun fetchAuthorizationServerMetadata(
        issuerUrl: String,
        cancellation: McpOAuthCancellation,
    ): AuthorizationServerMetadata? {
        for (candidate in authorizationServerMetadataUrls(issuerUrl)) {
            val response = try {
                http.get(candidate, cancellation)
            } catch (_: McpOAuthException) {
                cancellation.throwIfCancelled()
                continue
            }
            if (!response.successful) continue
            val json = response.json
            val authorizationEndpoint = validateOAuthUrl(json.stringOrNull("authorization_endpoint").orEmpty()) ?: continue
            val tokenEndpoint = validateOAuthUrl(json.stringOrNull("token_endpoint").orEmpty()) ?: continue
            val pkceMethods = json.stringList("code_challenge_methods_supported")
            if ("S256" !in pkceMethods) {
                throw McpOAuthException("mcp_oauth_pkce_unsupported", "该 OAuth 授权服务不支持必需的 PKCE S256 校验")
            }
            val issuer = json.stringOrNull("issuer")?.takeIf(String::isNotBlank)?.let(::validateOAuthUrl) ?: issuerUrl
            return AuthorizationServerMetadata(
                issuer = issuer,
                authorizationEndpoint = authorizationEndpoint,
                tokenEndpoint = tokenEndpoint,
                registrationEndpoint = json.stringOrNull("registration_endpoint")?.takeIf(String::isNotBlank)?.let(::validateOAuthUrl),
                revocationEndpoint = json.stringOrNull("revocation_endpoint")?.takeIf(String::isNotBlank)?.let(::validateOAuthUrl),
                scopesSupported = json.stringList("scopes_supported"),
                tokenEndpointAuthMethods = json.stringList("token_endpoint_auth_methods_supported"),
                issParameterSupported = (json["authorization_response_iss_parameter_supported"] as? JsonPrimitive)?.booleanOrNull ?: false,
            )
        }
        return null
    }

    /** 受保护资源元数据。 */
    private data class ProtectedResourceMetadata(
        val resource: String?,
        val authorizationServers: List<String>,
        val scopesSupported: List<String>,
    )

    /** 授权服务元数据。 */
    private data class AuthorizationServerMetadata(
        val issuer: String,
        val authorizationEndpoint: String,
        val tokenEndpoint: String,
        val registrationEndpoint: String?,
        val revocationEndpoint: String?,
        val scopesSupported: List<String>,
        val tokenEndpointAuthMethods: List<String>,
        val issParameterSupported: Boolean,
    )

    /** 已注册客户端信息。 */
    private data class RegisteredClient(
        val clientId: String,
        val clientSecret: String,
        val tokenEndpointAuthMethod: String,
    )

    companion object {

        /** 令牌端点终止性错误码，收到后需要重新授权。 */
        private val TERMINAL_OAUTH_ERRORS = setOf(
            "invalid_grant",
            "invalid_client",
            "unauthorized_client",
            "invalid_refresh_token",
            "token_expired",
            "refresh_token_expired",
        )

        /**
         * 解析 RFC 6750 / RFC 9728 WWW-Authenticate Bearer 挑战中的关键参数。
         *
         * @param headers 响应头列表
         * @return 挑战参数，未找到 Bearer 挑战时为 null
         * @author Joker.X
         */
        internal fun parseBearerChallenge(headers: List<String>): McpBearerChallenge? {
            for (header in headers) {
                val bearerStart = findBearerChallengeStart(header) ?: continue
                val params = parseAuthParams(header.substring(bearerStart))
                return McpBearerChallenge(
                    resourceMetadataUrl = params["resource_metadata"]?.let(::validateOAuthUrl),
                    scope = params["scope"]?.trim()?.takeIf(String::isNotEmpty),
                    error = params["error"]?.trim()?.takeIf(String::isNotEmpty),
                    errorDescription = params["error_description"]?.trim()?.takeIf(String::isNotEmpty),
                )
            }
            return null
        }

        /**
         * 按规范顺序生成受保护资源元数据探测地址。
         *
         * @param serverUrl MCP 端点
         * @param headerUrl 挑战给出的地址
         * @return 探测地址列表
         * @author Joker.X
         */
        internal fun protectedResourceMetadataUrls(serverUrl: String, headerUrl: String?): List<String> = buildList {
            headerUrl?.let(::validateOAuthUrl)?.let(::add)
            val parsed = serverUrl.toHttpUrlOrNull() ?: return@buildList
            val origin = parsed.scheme + "://" + parsed.host + explicitPortSuffix(parsed)
            val path = parsed.encodedPath.trimEnd('/')
            if (path.isNotEmpty() && path != "/") {
                validateOAuthUrl(origin + "/.well-known/oauth-protected-resource" + path)?.let(::add)
            }
            validateOAuthUrl(origin + "/.well-known/oauth-protected-resource")?.let(::add)
        }.distinct()

        /**
         * 按规范严格顺序生成授权服务元数据探测地址。
         *
         * @param issuerUrl 签发者地址
         * @return 探测地址列表
         * @author Joker.X
         */
        internal fun authorizationServerMetadataUrls(issuerUrl: String): List<String> = buildList {
            val parsed = issuerUrl.toHttpUrlOrNull() ?: return@buildList
            val origin = parsed.scheme + "://" + parsed.host + explicitPortSuffix(parsed)
            val path = parsed.encodedPath.trimEnd('/')
            if (path.isNotEmpty() && path != "/") {
                validateOAuthUrl(origin + "/.well-known/oauth-authorization-server" + path)?.let(::add)
                validateOAuthUrl(origin + "/.well-known/openid-configuration" + path)?.let(::add)
                validateOAuthUrl(origin + path + "/.well-known/openid-configuration")?.let(::add)
            } else {
                validateOAuthUrl(origin + "/.well-known/oauth-authorization-server")?.let(::add)
                validateOAuthUrl(origin + "/.well-known/openid-configuration")?.let(::add)
            }
        }.distinct()

        /**
         * 规范化资源地址：去除首尾空白与 fragment，并校验为合法 HTTP 端点。
         *
         * @param rawUrl 原始地址
         * @return 资源标识
         * @author Joker.X
         */
        internal fun canonicalResourceUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.toHttpUrlOrNull() == null) {
                throw McpOAuthException("mcp_oauth_invalid_metadata", "MCP 地址无效")
            }
            return trimmed.substringBefore('#')
        }

        /**
         * 校验 OAuth 相关地址：只允许 HTTPS 或回环地址的 HTTP，拒绝内嵌凭据与 fragment。
         *
         * @param raw 原始地址
         * @return 合法地址原文，非法时为 null
         * @author Joker.X
         */
        internal fun validateOAuthUrl(raw: String): String? {
            val trimmed = raw.trim()
            val url = trimmed.toHttpUrlOrNull() ?: return null
            if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) return null
            val allowed = url.isHttps || (url.scheme == "http" && isLoopbackHost(url.host))
            // 保留原始字面值，避免为根路径 issuer 自动补尾斜杠而破坏 iss 精确比对。
            return if (allowed) trimmed else null
        }

        /**
         * 判断主机是否为本机回环地址。
         *
         * @param host 主机名
         * @return 回环地址时为 true
         * @author Joker.X
         */
        private fun isLoopbackHost(host: String): Boolean {
            if (host.equals("localhost", ignoreCase = true)) return true
            return runCatching { InetAddress.getByName(host).isLoopbackAddress }.getOrDefault(false)
        }

        /**
         * 非默认端口后缀。
         *
         * @param url 地址
         * @return 非默认端口的 ":port" 后缀，默认端口为空字符串
         * @author Joker.X
         */
        private fun explicitPortSuffix(url: HttpUrl): String {
            val isDefault = (url.scheme == "https" && url.port == 443) || (url.scheme == "http" && url.port == 80)
            return if (isDefault) "" else ":" + url.port
        }

        /**
         * 选择令牌端点认证方式。
         *
         * @param hasSecret 是否有客户端密钥
         * @param supported 授权服务支持的方式
         * @return 认证方式名称
         * @author Joker.X
         */
        private fun chooseTokenAuthMethod(hasSecret: Boolean, supported: List<String>): String = when {
            !hasSecret -> "none"
            supported.isEmpty() || "client_secret_basic" in supported -> "client_secret_basic"
            "client_secret_post" in supported -> "client_secret_post"
            else -> supported.first()
        }

        /**
         * 定位 Bearer 挑战起始偏移。
         *
         * @param header 响应头取值
         * @return 挑战参数起始下标，未找到时为 null
         * @author Joker.X
         */
        private fun findBearerChallengeStart(header: String): Int? {
            val regex = Regex("(?i)(?:^|,\\s)Bearer(?:\\s+|$)")
            val match = regex.find(header) ?: return null
            return match.range.last + 1
        }

        /**
         * 解析 auth-param 列表，支持带转义的双引号字符串。
         *
         * @param segment 挑战参数段
         * @return 参数名到取值的映射
         * @author Joker.X
         */
        private fun parseAuthParams(segment: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            var index = 0
            while (index < segment.length) {
                while (index < segment.length && (segment[index] == ' ' || segment[index] == '\t' || segment[index] == ',')) {
                    index++
                }
                if (index >= segment.length) break
                val keyStart = index
                while (index < segment.length && segment[index] != '=' && segment[index] != ' ' && segment[index] != ',') {
                    index++
                }
                val key = segment.substring(keyStart, index).lowercase()
                if (index >= segment.length || segment[index] != '=') {
                    // 遇到下一个无等号的 auth-scheme，停止解析当前 Bearer 挑战。
                    break
                }
                index++
                if (index >= segment.length) break
                val value = if (segment[index] == '"') {
                    index++
                    val builder = StringBuilder()
                    while (index < segment.length && segment[index] != '"') {
                        if (segment[index] == '\\' && index + 1 < segment.length) index++
                        builder.append(segment[index])
                        index++
                    }
                    if (index < segment.length && segment[index] == '"') index++
                    builder.toString()
                } else {
                    val valueStart = index
                    while (index < segment.length && segment[index] != ',' && segment[index] != ' ' && segment[index] != '\t') {
                        index++
                    }
                    segment.substring(valueStart, index)
                }
                if (key.isNotEmpty()) result[key] = value
            }
            return result
        }

        /**
         * 读取 JSON 对象中指定键的字符串数组，忽略空值与非法元素。
         *
         * @param key 键名
         * @return 字符串列表
         * @author Joker.X
         */
        private fun JsonObject.stringList(key: String): List<String> {
            val array = this[key] as? JsonArray ?: return emptyList()
            return buildList {
                array.forEach { element ->
                    val item = (element as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
                    if (item.isNotEmpty() && item != "null") add(item)
                }
            }
        }

        /**
         * 读取 JSON 对象中指定键的字符串取值。
         *
         * @param key 键名
         * @return 字符串取值，缺失或非字符串时为 null
         * @author Joker.X
         */
        private fun JsonObject.stringOrNull(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

        /**
         * 生成随机 Base64URL 字符串。
         *
         * @return 32 字节随机数的无填充 Base64URL 文本
         * @author Joker.X
         */
        private fun randomBase64Url(): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

        /**
         * 计算 SHA-256 的 Base64URL 摘要。
         *
         * @param value 输入文本
         * @return 无填充 Base64URL 摘要
         * @author Joker.X
         */
        private fun sha256Base64Url(value: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.US_ASCII)))
    }
}
