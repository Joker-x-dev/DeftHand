package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP HTTP 客户端失败分类与事件流测试。
 *
 * 覆盖版本不受支持、HTTP 状态码、JSON-RPC 协议错误、响应结构不符、传输异常、地址非法与会话释放。
 * 失败分类决定界面展示与服务端排障方向，全部用例使用假传输层且不发送真实请求。
 *
 * @author Joker.X
 */
class McpHttpClientFailureTest {

    /** 服务端返回不受支持的版本时终止握手。 */
    @Test
    fun `不支持的协议版本按失败处理`() = runBlocking {
        val transport = methodTransport { _, request ->
            rpcResult(requestId(request), initializeResult("2020-01-01"))
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.UnsupportedProtocol> { client.initialize() }

        assertEquals(McpFailureCode.UNSUPPORTED_PROTOCOL, failure.code)
    }

    /** 非 2xx 状态码归类为 HTTP 失败并保留服务端错误说明。 */
    @Test
    fun `非成功状态码归类为 HTTP 失败`() = runBlocking {
        val transport = methodTransport { _, _ ->
            // 错误响应同时带 JSON-RPC error 正文，失败说明取自其中的 message。
            McpHttpResponse(statusCode = 500, body = rpcError(1, -32000, "server exploded").body)
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.HttpStatus> { client.initialize() }

        assertEquals(McpFailureCode.HTTP_STATUS, failure.code)
        assertEquals(500, failure.statusCode)
        assertTrue(failure.message.orEmpty().contains("server exploded"))
    }

    /** JSON-RPC error 归类为协议失败。 */
    @Test
    fun `协议错误归类为协议失败`() = runBlocking {
        val transport = methodTransport { _, request ->
            rpcError(requestId(request), code = -32601, message = "Method not found")
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.Protocol> { client.initialize() }

        assertEquals(-32601, failure.rpcCode)
        assertEquals(McpFailureCode.PROTOCOL, failure.code)
    }

    /** 响应正文不是 JSON 时归类为响应结构不符。 */
    @Test
    fun `无法解析的正文归类为响应结构不符`() = runBlocking {
        val transport = methodTransport { _, _ -> McpHttpResponse(statusCode = 200, body = "not-json") }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.InvalidResponse> { client.initialize() }

        assertEquals(McpFailureCode.INVALID_RESPONSE, failure.code)
    }

    /** 传输层异常归类为连接失败。 */
    @Test
    fun `传输异常归类为连接失败`() = runBlocking {
        val transport = McpFakeTransport { throw IOException("connection refused") }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.Connection> { client.initialize() }

        assertEquals(McpFailureCode.CONNECTION, failure.code)
    }

    /** 事件流响应同样可以解析。 */
    @Test
    fun `事件流响应可以解析`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> {
                    val body = rpcResult(requestId(request), initializeResult()).body
                    McpHttpResponse(
                        statusCode = 200,
                        headers = mapOf("Content-Type" to "text/event-stream"),
                        body = "event: message\ndata: " + body + "\n\n",
                    )
                }

                else -> McpHttpResponse(statusCode = 202)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        assertEquals("2025-03-26", client.initialize().protocolVersion)
    }

    /** 事件流包含服务端通知时仍然定位到本次响应。 */
    @Test
    fun `事件流中定位本次响应`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> {
                    val body = rpcResult(requestId(request), initializeResult()).body
                    McpHttpResponse(
                        statusCode = 200,
                        headers = mapOf("Content-Type" to "text/event-stream; charset=utf-8"),
                        body = "data: {\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\"}\n\n" +
                            "data: " + body + "\n\n",
                    )
                }

                else -> McpHttpResponse(statusCode = 202)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        assertEquals("2025-03-26", client.initialize().protocolVersion)
    }

    /** 地址非法时构造即失败。 */
    @Test
    fun `地址非法时构造失败`() {
        val failure = assertFailsWith<McpFailure.InvalidEndpoint> {
            McpHttpClient(
                testServerConfig(url = "mcp.example.com"),
                McpFakeTransport { McpHttpResponse(200) },
            )
        }

        assertEquals(McpFailureCode.INVALID_ENDPOINT, failure.code)
    }

    /** 关闭客户端时释放服务端会话。 */
    @Test
    fun `关闭客户端时释放会话`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(),
                    headers = mapOf("Mcp-Session-Id" to "session-1"),
                )

                else -> McpHttpResponse(statusCode = 202)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)
        client.initialize()

        client.close()

        val release = transport.requests.last()
        assertEquals("DELETE", release.method)
        assertEquals("session-1", release.headers[McpProtocol.HEADER_SESSION_ID])
    }
}