package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * OAuth 流程 HTTP 内存替身。
 *
 * 依据请求地址返回受保护资源元数据或授权服务元数据，记录动态注册、令牌交换、刷新与撤销请求，
 * 并允许测试自定义响应与错误码，不访问真实网络。
 *
 * @param challengeHeaders 探测端点返回的 WWW-Authenticate 头
 * @author Joker.X
 */
internal class FakeOAuthHttp(
    var challengeHeaders: List<String>? = listOf(
        "Bearer resource_metadata=\"https://mcp.example.com/.well-known/oauth-protected-resource\", scope=\"notes:read notes:write\"",
    ),
) : McpOAuthHttp {

    /** 已发出的 GET 地址。 */
    val getUrls = mutableListOf<String>()

    /** 动态注册请求体。 */
    val registrations = mutableListOf<JsonObject>()

    /** 令牌或撤销表单请求。 */
    val formRequests = mutableListOf<Pair<String, Map<String, String>>>()

    /** 表单请求头。 */
    val formHeaders = mutableListOf<Map<String, String>>()

    /** 授权服务元数据可覆盖项。 */
    var pkceMethods: List<String> = listOf("S256")

    /** 授权服务元数据可覆盖项。 */
    var tokenAuthMethods: List<String> = listOf("none")

    /** 授权服务元数据可覆盖项。 */
    var issParameterSupported: Boolean = true

    /** 是否提供动态注册端点。 */
    var registrationEndpoint: String? = "https://auth.example.com/register"

    /** 令牌响应序列：按顺序返回，默认成功。 */
    var tokenResponses: MutableList<McpOAuthHttpResponse> = mutableListOf()

    /** 记录最近一次授权码交换请求的 code_verifier。 */
    var lastCodeVerifier: String? = null

    /** 记录最近一次授权码交换请求的 code。 */
    var lastCode: String? = null

    /** 动态注册响应。 */
    var registrationResponse: McpOAuthHttpResponse = McpOAuthHttpResponse(
        status = 201,
        json = buildJsonObject {
            put("client_id", "client-1")
            put("token_endpoint_auth_method", "none")
        },
    )

    override fun get(url: String, cancellation: McpOAuthCancellation): McpOAuthHttpResponse {
        getUrls += url
        return when {
            url.contains("oauth-protected-resource") -> McpOAuthHttpResponse(
                200,
                buildJsonObject {
                    put("resource", "https://mcp.example.com/mcp")
                    put("authorization_servers", buildJsonArray { add(JsonPrimitive("https://auth.example.com")) })
                    put("scopes_supported", buildJsonArray {
                        add(JsonPrimitive("notes:read"))
                        add(JsonPrimitive("notes:write"))
                    })
                },
            )

            url.contains("oauth-authorization-server") || url.contains("openid-configuration") -> McpOAuthHttpResponse(
                200,
                buildJsonObject {
                    put("issuer", "https://auth.example.com")
                    put("authorization_endpoint", "https://auth.example.com/authorize")
                    put("token_endpoint", "https://auth.example.com/token")
                    registrationEndpoint?.let { put("registration_endpoint", it) }
                    put("revocation_endpoint", "https://auth.example.com/revoke")
                    put("code_challenge_methods_supported", buildJsonArray { pkceMethods.forEach { add(JsonPrimitive(it)) } })
                    put("token_endpoint_auth_methods_supported", buildJsonArray { tokenAuthMethods.forEach { add(JsonPrimitive(it)) } })
                    put("authorization_response_iss_parameter_supported", issParameterSupported)
                },
            )

            else -> McpOAuthHttpResponse(404)
        }
    }

    override fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse {
        formRequests += url to form.toMap()
        formHeaders += headers.toMap()
        if (url.endsWith("/revoke")) return McpOAuthHttpResponse(200, JsonObject(emptyMap()))
        if (form["grant_type"] == "authorization_code") {
            lastCodeVerifier = form["code_verifier"]
            lastCode = form["code"]
        }
        return tokenResponses.removeFirstOrNull() ?: McpOAuthHttpResponse(
            status = 200,
            json = buildJsonObject {
                put("access_token", "access-1")
                put("refresh_token", "refresh-1")
                put("token_type", "Bearer")
                put("expires_in", 3600)
            },
        )
    }

    override fun postJson(
        url: String,
        json: JsonObject,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse {
        registrations += json
        return registrationResponse
    }

    override fun probeBearerHeaders(url: String, cancellation: McpOAuthCancellation): List<String>? = challengeHeaders

    /** 最近一次授权码交换表单。 */
    fun lastTokenForm(): Map<String, String> = formRequests.last { it.first.endsWith("/token") }.second
}
