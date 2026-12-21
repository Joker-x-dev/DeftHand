package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 基于 OkHttp 的 MCP 传输实现。
 *
 * 只做报文收发：请求头由客户端组装，响应正文按字节上限读取后原样返回；连接与读写失败以
 * [IOException] 上抛，由客户端统一归类为连接失败。
 *
 * 客户端由依赖注入提供，且不使用携带请求体日志的客户端：MCP 端点使用用户填写的 Bearer Token，
 * 请求体与请求头日志会把凭据写入日志文件。
 *
 * @param client OkHttp 客户端
 * @author Joker.X
 */
internal class OkHttpMcpHttpTransport(
    private val client: OkHttpClient,
) : McpHttpTransport {

    override suspend fun execute(request: McpHttpRequest): McpHttpResponse =
        withContext(Dispatchers.IO) {
            val url = request.url.toHttpUrlOrNull() ?: throw McpFailure.InvalidEndpoint()
            val builder = Request.Builder().url(url)
            request.headers.forEach { (name, value) -> builder.header(name, value) }
            // DELETE 不带正文，POST 必须携带正文对象。
            val body = request.body?.toRequestBody(JSON_MEDIA_TYPE)
            builder.method(request.method, body)
            val call = client.newCall(builder.build())
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { call.cancel() }
                continuation.resumeWith(runCatching {
                    call.execute().use { response ->
                        McpHttpResponse(
                            statusCode = response.code,
                            headers = response.headers.toMultimap()
                                .mapValues { (_, values) -> values.joinToString("\n") },
                            body = response.body.byteStream().use { stream -> readBounded(stream) },
                            statusMessage = response.message,
                        )
                    }
                })
            }
        }

    /**
     * 按上限读取响应正文。
     *
     * 逐块读取并在超过上限时立即失败，避免超大响应占满内存。
     *
     * @param stream 响应字节流
     * @return 响应正文
     * @throws McpFailure.InvalidResponse 正文超过大小限制时
     * @author Joker.X
     */
    private fun readBounded(stream: java.io.InputStream): String {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(READ_CHUNK_BYTES)
        while (true) {
            val read = stream.read(chunk)
            if (read == -1) break
            if (buffer.size() + read > McpProtocol.MAX_RESPONSE_BYTES) {
                throw McpFailure.InvalidResponse("响应正文超过大小限制")
            }
            buffer.write(chunk, 0, read)
        }
        return String(buffer.toByteArray(), Charsets.UTF_8)
    }

    private companion object {

        /** JSON 请求正文类型。 */
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** 单次读取块大小。 */
        const val READ_CHUNK_BYTES = 8 * 1024
    }
}
