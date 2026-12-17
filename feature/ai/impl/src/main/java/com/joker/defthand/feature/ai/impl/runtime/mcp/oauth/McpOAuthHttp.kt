package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * OAuth HTTP 响应。
 *
 * @param status HTTP 状态码
 * @param json 解析后的 JSON 对象，空正文或非对象时为空对象
 * @author Joker.X
 */
internal data class McpOAuthHttpResponse(
    val status: Int,
    val json: JsonObject = JsonObject(emptyMap()),
) {

    /** 是否成功状态码。 */
    val successful: Boolean
        get() = status in 200..299

    /** OAuth 错误码，仅保留合法的小写错误标识。 */
    val errorCode: String
        get() = (json["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.takeIf { it.matches(Regex("[a-z_]{1,80}")) }.orEmpty()
}

/**
 * OAuth 流程 HTTP 抽象。
 *
 * 元数据发现、动态客户端注册、令牌交换/刷新与撤销都经由本接口；实现方禁止跟随跨站重定向，
 * 响应正文有大小上限。测试可替换为内存假实现，不发起真实外部请求。
 *
 * @author Joker.X
 */
internal interface McpOAuthHttp {

    /**
     * 发送 GET 请求。
     *
     * @param url 地址
     * @param cancellation 取消信号
     * @return 响应
     * @author Joker.X
     */
    fun get(url: String, cancellation: McpOAuthCancellation): McpOAuthHttpResponse

    /**
     * 发送 application/x-www-form-urlencoded POST 请求。
     *
     * @param url 地址
     * @param form 表单字段
     * @param headers 附加请求头
     * @param cancellation 取消信号
     * @return 响应
     * @author Joker.X
     */
    fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse

    /**
     * 发送 JSON POST 请求。
     *
     * @param url 地址
     * @param json JSON 正文
     * @param cancellation 取消信号
     * @return 响应
     * @author Joker.X
     */
    fun postJson(
        url: String,
        json: JsonObject,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse

    /**
     * 探测 MCP 端点的 Bearer 挑战响应头。
     *
     * 向 MCP 端点发送 tools/list 探测请求，401/403 时返回全部 WWW-Authenticate 取值。
     *
     * @param url MCP 端点地址
     * @param cancellation 取消信号
     * @return WWW-Authenticate 取值列表，未受挑战或网络失败时为 null
     * @author Joker.X
     */
    fun probeBearerHeaders(url: String, cancellation: McpOAuthCancellation): List<String>? = null
}

/**
 * 基于 OkHttp 的 OAuth HTTP 实现。
 *
 * 不跟随重定向、不重试，避免授权码或令牌被重定向到其他主机或重复提交；响应正文按 256 KiB 上限读取。
 *
 * @param client OkHttp 客户端
 * @author Joker.X
 */
internal class OkHttpMcpOAuthHttp(
    private val client: OkHttpClient,
) : McpOAuthHttp {

    override fun get(url: String, cancellation: McpOAuthCancellation): McpOAuthHttpResponse =
        execute(Request.Builder().url(url).get().build(), cancellation)

    override fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse {
        val body = FormBody.Builder().apply {
            form.forEach { (key, value) -> add(key, value) }
        }.build()
        val builder = Request.Builder().url(url).post(body)
        headers.forEach { (name, value) -> builder.header(name, value) }
        return execute(builder.build(), cancellation)
    }

    override fun probeBearerHeaders(url: String, cancellation: McpOAuthCancellation): List<String>? {
        cancellation.throwIfCancelled()
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "tools/list")
            put("params", buildJsonObject { })
        }.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("Accept", "application/json, text/event-stream")
            .header("MCP-Protocol-Version", "2026-07-28")
            .build()
        val call = client.newCall(request)
        val binding = cancellation.onCancel { call.cancel() }
        return try {
            call.execute().use { response ->
                if (response.code == 401 || response.code == 403) response.headers("WWW-Authenticate") else null
            }
        } catch (_: IOException) {
            cancellation.throwIfCancelled()
            null
        } finally {
            binding.close()
        }
    }

    override fun postJson(
        url: String,
        json: JsonObject,
        cancellation: McpOAuthCancellation,
    ): McpOAuthHttpResponse {
        val body = json.toString().toRequestBody(JSON_MEDIA_TYPE)
        return execute(
            Request.Builder().url(url).post(body).header("Content-Type", JSON_MEDIA_TYPE.toString()).build(),
            cancellation,
        )
    }

    /**
     * 执行单次请求并解析 JSON 正文。
     *
     * @param request 请求
     * @param cancellation 取消信号
     * @return 响应
     * @throws McpOAuthException 网络失败、取消、响应过大或非法 JSON 时
     * @author Joker.X
     */
    private fun execute(request: Request, cancellation: McpOAuthCancellation): McpOAuthHttpResponse {
        cancellation.throwIfCancelled()
        val call = client.newCall(request.newBuilder().header("Accept", "application/json").header("User-Agent", "DeftHand").build())
        val binding = cancellation.onCancel { call.cancel() }
        try {
            call.execute().use { response ->
                cancellation.throwIfCancelled()
                val text = response.body.source().use { source -> readBounded(source) }
                val parsed = try {
                    if (text.isBlank()) JsonObject(emptyMap()) else JSON.decodeFromString(JsonObject.serializer(), text)
                } catch (_: Exception) {
                    throw McpOAuthException(
                        "oauth_invalid_response",
                        "授权服务返回了无效响应（HTTP " + response.code + "）",
                    )
                }
                return McpOAuthHttpResponse(response.code, parsed)
            }
        } catch (failure: McpOAuthException) {
            throw failure
        } catch (_: IOException) {
            cancellation.throwIfCancelled()
            throw McpOAuthException("oauth_network_error", "无法连接授权服务，请检查网络后重试")
        } finally {
            binding.close()
        }
    }

    /**
     * 按 256 KiB 上限读取响应正文。
     *
     * @param source 响应流
     * @return UTF-8 文本
     * @author Joker.X
     */
    private fun readBounded(source: okio.BufferedSource): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = source.read(buffer)
            if (read == -1) break
            if (output.size() + read > MAX_BYTES) {
                throw McpOAuthException("oauth_response_too_large", "授权服务返回的数据过大")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private companion object {

        /** 响应正文最大字节数。 */
        const val MAX_BYTES = 262_144

        /** JSON 正文类型。 */
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** JSON 编解码器。 */
        val JSON = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}
