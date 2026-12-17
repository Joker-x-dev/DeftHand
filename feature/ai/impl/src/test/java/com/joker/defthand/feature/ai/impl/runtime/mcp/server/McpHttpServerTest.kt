package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/**
 * 本地 MCP 服务真实 socket 集成测试。
 *
 * 在 JVM 上以回环地址的真实 ServerSocket 启动 HTTP 服务，通过真实 TCP 连接与 HTTP 报文覆盖两代协议握手、
 * Bearer 鉴权、令牌轮换、来源与 Host 校验、失败限速、工具清单、允许与拒绝调用、chunked 请求体、
 * keep-alive 复用、请求大小限制、端口占用回落与服务关闭。
 *
 * @author Joker.X
 */
class McpHttpServerTest {

    /** 工具来源替身。 */
    private val backend = FakeMcpServerBackend()

    /** 当前有效访问令牌，初始即缓存为服务启动后的有效值。 */
    @Volatile
    private var token: String = "dh_socket_token"

    /** 是否允许局域网来源。 */
    @Volatile
    private var lan = false

    /** 待测访问控制。 */
    private val access = McpServerAccess({ token }, { lan })

    /** 待测分发器。 */
    private val dispatcher = McpServerDispatcher(backend, access, "1.0.0")

    /** 正在运行的服务，测试结束关闭。 */
    private var server: McpHttpServer? = null

    /** 启动监听回环地址临时端口的服务，返回端口。 */
    private fun startServer(): Int {
        val started = McpHttpServer(InetAddress.getByName("127.0.0.1"), 0, dispatcher::handle).start()
        server = started
        return started.port
    }

    /** 关闭当前服务。 */
    private fun stopServer() {
        server?.close()
        server = null
    }

    /** 一个已解析的 HTTP 响应。 */
    private data class RawResponse(val status: Int, val headers: Map<String, String>, val body: String)

    /** 带缓冲读取的原始 socket 客户端，可在同一连接上连续收发请求。 */
    private class RawClient(port: Int) : AutoCloseable {
        /** 底层连接。 */
        private val socket = Socket("127.0.0.1", port).apply { soTimeout = 5_000 }
        /** 输入流。 */
        private val input = BufferedInputStream(socket.getInputStream())
        /** 输出流。 */
        private val output = socket.getOutputStream()

        /** 读取一行 ISO-8859-1 文本。 */
        private fun readLine(): String {
            val bytes = ByteArrayOutputStream()
            while (true) {
                val value = input.read()
                if (value < 0) throw IOException("unexpected end of stream")
                if (value == '\n'.code) {
                    val raw = bytes.toByteArray()
                    val length = if (raw.isNotEmpty() && raw.last() == '\r'.code.toByte()) raw.size - 1 else raw.size
                    return String(raw, 0, length, Charsets.ISO_8859_1)
                }
                bytes.write(value)
            }
        }

        /** 读取指定长度的正文。 */
        private fun readBody(length: Int): ByteArray {
            val buffer = ByteArray(length)
            var offset = 0
            while (offset < length) {
                val read = input.read(buffer, offset, length - offset)
                if (read < 0) throw IOException("unexpected end of stream")
                offset += read
            }
            return buffer
        }

        /**
         * 发送请求并读取完整响应。
         *
         * @param method 请求方法
         * @param path 请求路径
         * @param headers 请求头有序列表
         * @param body 请求体文本
         * @param chunked 是否以 chunked 编码发送正文
         * @return 解析后的响应
         */
        fun send(
            method: String,
            path: String,
            headers: List<Pair<String, String>>,
            body: String = "",
            chunked: Boolean = false,
        ): RawResponse {
            val builder = StringBuilder()
            builder.append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
            headers.forEach { (name, value) -> builder.append(name).append(": ").append(value).append("\r\n") }
            val bodyBytes = body.toByteArray(Charsets.UTF_8)
            if (chunked) {
                builder.append("Transfer-Encoding: chunked\r\n")
            } else if (bodyBytes.isNotEmpty()) {
                builder.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            }
            builder.append("\r\n")
            output.write(builder.toString().toByteArray(Charsets.ISO_8859_1))
            if (chunked) {
                var offset = 0
                while (offset < bodyBytes.size) {
                    val size = minOf(11, bodyBytes.size - offset)
                    output.write((Integer.toHexString(size) + "\r\n").toByteArray(Charsets.ISO_8859_1))
                    output.write(bodyBytes, offset, size)
                    output.write("\r\n".toByteArray(Charsets.ISO_8859_1))
                    offset += size
                }
                output.write("0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            } else if (bodyBytes.isNotEmpty()) {
                output.write(bodyBytes)
            }
            output.flush()
            val statusLine = readLine()
            val status = statusLine.split(' ')[1].toInt()
            val responseHeaders = linkedMapOf<String, String>()
            while (true) {
                val line = readLine()
                if (line.isEmpty()) break
                val separator = line.indexOf(':')
                responseHeaders[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
            }
            val length = responseHeaders["content-length"]?.toInt() ?: 0
            return RawResponse(status, responseHeaders, String(readBody(length), Charsets.UTF_8))
        }

        /** 关闭连接。 */
        override fun close() {
            runCatching { socket.close() }
        }
    }

    /** 便捷发送单次请求，连接用完即关。 */
    private fun call(
        port: Int,
        method: String = "POST",
        path: String = "/mcp",
        body: String = "",
        headers: List<Pair<String, String>> = emptyList(),
        chunked: Boolean = false,
        authorized: Boolean = true,
    ): RawResponse = RawClient(port).use { client ->
        val all = mutableListOf<Pair<String, String>>()
        // 显式传入的同名头优先，便于测试自定义 Host 场景
        val explicitNames = headers.map { it.first.lowercase() }.toSet()
        if ("host" !in explicitNames) all += "Host" to "127.0.0.1:8790"
        if ("connection" !in explicitNames) all += "Connection" to "close"
        if (authorized && "authorization" !in explicitNames) all += "Authorization" to "Bearer dh_socket_token"
        if (body.isNotEmpty() && "content-type" !in explicitNames) all += "Content-Type" to "application/json"
        all += headers
        client.send(method, path, all, body, chunked)
    }

    /** 解析响应正文为 JSON 对象。 */
    private fun json(response: RawResponse): JsonObject = Json.parseToJsonElement(response.body).jsonObject

    /** 旧版握手请求正文。 */
    private val initializeBody =
        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\",\"clientInfo\":{\"name\":\"socket-client\"}}}"

    /** 真实连接上完成旧版握手、工具发现、允许调用与拒绝调用。 */
    @Test
    fun `real socket completes handshake lists tools and handles allowed and denied calls`() {
        val port = startServer()
        try {
            val init = call(port, body = initializeBody)
            assertEquals(200, init.status)
            val sessionId = assertNotNull(init.headers["mcp-session-id"])
            val initResult = json(init).getValue("result").jsonObject
            assertEquals("2025-06-18", initResult.getValue("protocolVersion").jsonPrimitive.content)

            val list = call(port, body = "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}", headers = listOf("Mcp-Session-Id" to sessionId))
            assertEquals(200, list.status)
            val tools = json(list).getValue("result").jsonObject.getValue("tools").jsonArray
            assertEquals(listOf("device_status", "get_clipboard"), tools.map { it.jsonObject.getValue("name").jsonPrimitive.content })

            val allowed = call(
                port,
                body = "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"device_status\",\"arguments\":{\"include_screenshot\":false}}}",
                headers = listOf("Mcp-Session-Id" to sessionId),
            )
            assertEquals(200, allowed.status)
            val allowedResult = json(allowed).getValue("result").jsonObject
            assertEquals("false", allowedResult.getValue("isError").jsonPrimitive.content)
            val allowedText = allowedResult.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content
            assertTrue(allowedText.contains("test-device"))
            assertEquals("socket-client", backend.calls.last().third)
            assertEquals("false", backend.calls.last().second.getValue("include_screenshot").jsonPrimitive.content)

            val denied = call(
                port,
                body = "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"get_clipboard\"}}",
                headers = listOf("Mcp-Session-Id" to sessionId),
            )
            assertEquals(200, denied.status)
            val deniedResult = json(denied).getValue("result").jsonObject
            assertEquals("true", deniedResult.getValue("isError").jsonPrimitive.content)
            val deniedPayload = Json.parseToJsonElement(
                deniedResult.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content,
            ).jsonObject
            assertEquals("USER_DENIED", deniedPayload.getValue("code").jsonPrimitive.content)
            val unknown = call(port, body = "{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\",\"params\":{\"name\":\"not_a_tool\"}}")
            assertEquals(200, unknown.status)
            assertEquals(-32602, json(unknown).getValue("error").jsonObject.getValue("code").jsonPrimitive.content.toInt())
        } finally {
            stopServer()
        }
    }

    /** 同一连接上的 keep-alive 连续请求与 chunked 请求体均被正确解析。 */
    @Test
    fun `socket supports keep alive and chunked request bodies`() {
        val port = startServer()
        try {
            RawClient(port).use { client ->
                val headers = listOf(
                    "Host" to "127.0.0.1:$port",
                    "Authorization" to "Bearer dh_socket_token",
                    "Content-Type" to "application/json",
                    "Connection" to "keep-alive",
                )
                val init = client.send("POST", "/mcp", headers, initializeBody)
                assertEquals(200, init.status)
                val sessionId = init.headers.getValue("mcp-session-id")
                val withSession = headers + ("Mcp-Session-Id" to sessionId)

                val chunked = client.send(
                    "POST",
                    "/mcp",
                    withSession,
                    "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"device_status\",\"arguments\":{}}}",
                    chunked = true,
                )
                assertEquals(200, chunked.status)
                assertEquals("false", json(chunked).getValue("result").jsonObject.getValue("isError").jsonPrimitive.content)

                val ping = client.send("POST", "/mcp", withSession, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"ping\"}")
                assertEquals(200, ping.status)
                assertEquals("2.0", json(ping).getValue("jsonrpc").jsonPrimitive.content)
            }
        } finally {
            stopServer()
        }
    }

    /** 缺失令牌与错误令牌返回 401，令牌轮换后旧令牌立即拒绝而新令牌可用。 */
    @Test
    fun `socket rejects bad token and rotates token immediately`() {
        val port = startServer()
        try {
            val missing = call(port, body = initializeBody, authorized = false)
            assertEquals(401, missing.status)
            assertEquals("Bearer", missing.headers["www-authenticate"])
            val error = json(missing).getValue("error").jsonObject
            assertEquals(McpServerDispatcher.SERVER_ERROR.toString(), error.getValue("code").jsonPrimitive.content)

            val wrong = call(
                port,
                body = initializeBody,
                authorized = false,
                headers = listOf("Authorization" to "Bearer dh_old_token"),
            )
            assertEquals(401, wrong.status)

            token = "dh_rotated_token"
            val oldAfterRotation = call(port, body = initializeBody)
            assertEquals(401, oldAfterRotation.status)
            val fresh = call(
                port,
                body = initializeBody,
                authorized = false,
                headers = listOf("Authorization" to "Bearer dh_rotated_token"),
            )
            assertEquals(200, fresh.status)
            assertNotNull(fresh.headers["mcp-session-id"])
        } finally {
            stopServer()
        }
    }

    /** 连续十次错误令牌后限速：合法令牌也返回 429 与 Retry-After。 */
    @Test
    fun `socket rate limits repeated bearer failures`() {
        val port = startServer()
        try {
            repeat(10) {
                val failed = call(
                    port,
                    body = initializeBody,
                    authorized = false,
                    headers = listOf("Authorization" to "Bearer dh_wrong_token"),
                )
                assertEquals(401, failed.status)
            }
            val limited = call(port, body = initializeBody)
            assertEquals(429, limited.status)
            val retryAfter = assertNotNull(limited.headers["retry-after"]).toInt()
            assertTrue(retryAfter in 1..60)
            assertEquals(McpServerDispatcher.SERVER_ERROR.toString(), json(limited).getValue("error").jsonObject.getValue("code").jsonPrimitive.content)
        } finally {
            stopServer()
        }
    }

    /** 带 Origin 的请求与错误的 Host 请求均返回 403。 */
    @Test
    fun `socket enforces origin and host rules`() {
        val port = startServer()
        try {
            val origin = call(port, body = initializeBody, headers = listOf("Origin" to "http://127.0.0.1:$port"))
            assertEquals(403, origin.status)
            val originDenied = call(port, body = initializeBody, headers = listOf("Origin" to "null"))
            assertEquals(403, originDenied.status)
            val badHost = call(port, body = initializeBody, headers = listOf("Host" to "192.168.1.9:8790"))
            assertEquals(403, badHost.status)
            val localhostHost = call(port, body = initializeBody, headers = listOf("Host" to "localhost:8790"))
            assertEquals(200, localhostHost.status)
            assertTrue(backend.calls.isEmpty())
        } finally {
            stopServer()
        }
    }

    /** 错误路径 404、错误方法 405、超大请求体 413、非法请求行 400。 */
    @Test
    fun `socket rejects invalid paths methods and oversized bodies`() {
        val port = startServer()
        try {
            val wrongPath = call(port, body = initializeBody, path = "/mcp/extra")
            assertEquals(404, wrongPath.status)
            val get = call(port, method = "GET", path = "/mcp")
            assertEquals(405, get.status)
            assertEquals("POST", get.headers["allow"])
            val tooLarge = call(
                port,
                body = "{}",
                headers = listOf("Content-Length" to (1_048_577).toString()),
            )
            assertEquals(413, tooLarge.status)
            RawClient(port).use { client ->
                val malformed = client.send("GET /mcp", "", emptyList(), "")
                assertEquals(400, malformed.status)
            }
        } finally {
            stopServer()
        }
    }

    /** 首选端口被占用时抛出绑定异常，交由宿主回落到系统分配的空闲端口。 */
    @Test
    fun `occupied preferred port raises bind exception and fallback port works`() {
        ServerSocket().use { occupied ->
            occupied.reuseAddress = true
            occupied.bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            assertFailsWith<BindException> {
                McpHttpServer(InetAddress.getByName("127.0.0.1"), occupied.localPort, dispatcher::handle)
            }
            val fallback = McpHttpServer(InetAddress.getByName("127.0.0.1"), 0, dispatcher::handle).start()
            try {
                assertTrue(fallback.port > 0 && fallback.port != occupied.localPort)
                val response = call(fallback.port, body = initializeBody)
                assertEquals(200, response.status)
            } finally {
                fallback.close()
            }
        }
    }

    /** 服务关闭后连接被拒绝，无法继续访问端点。 */
    @Test
    fun `closing server stops accepting connections`() {
        val port = startServer()
        assertEquals(200, call(port, body = initializeBody).status)
        stopServer()
        assertFailsWith<IOException> { call(port, body = initializeBody) }
    }
}
