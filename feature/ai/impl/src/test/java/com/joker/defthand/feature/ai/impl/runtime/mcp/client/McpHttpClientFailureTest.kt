package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * MCP HTTP 客户端失败分类测试。
 *
 * 覆盖地址非法、传输异常、HTTP 错误与可识别的 JSON-RPC 错误码、结构不符、旧协议版本不受支持、
 * OAuth 挑战保留以及刷新失败后仅重试一次。全部用例使用假传输层。
 *
 * @author Joker.X
 */
class McpHttpClientFailureTest {

    /** 非 HTTP 地址在构造客户端时失败。 */
    @Test
    fun `非法端点被拒绝`() {
        assertFailsWith<McpFailure.InvalidEndpoint> {
            McpHttpClient(testServerConfig(url = "ftp://example.com"), McpFakeTransport { McpHttpResponse(200) })
        }
    }

    /** 传输异常归类为连接失败。 */
    @Test
    fun `传输异常归类为连接失败`() = runBlocking {
        val client = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            McpFakeTransport { throw IOException("connection refused") },
        )
        val failure = assertFailsWith<McpFailure.Connection> { client.discoverTools() }
        assertEquals(McpFailureCode.CONNECTION, failure.code)
    }

    /** 非 2xx 状态码归类为 HTTP 失败并保留服务端错误摘要与挑战头。 */
    @Test
    fun `非成功状态码归类为HTTP失败`() = runBlocking {
        val transport = methodTransport { _, _ ->
            McpHttpResponse(
                statusCode = 500,
                body = rpcError(1, -32000, "server exploded").body,
                headers = mapOf("WWW-Authenticate" to "Bearer error=\"invalid_token\""),
            )
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport)

        val failure = assertFailsWith<McpFailure.HttpStatus> { client.discoverTools() }

        assertEquals(McpFailureCode.HTTP_STATUS, failure.code)
        assertEquals(500, failure.statusCode)
        assertEquals(-32000, failure.jsonRpcCode)
        assertTrue(failure.message.orEmpty().contains("HTTP 500"))
        assertTrue(failure.wwwAuthenticate.orEmpty().contains("invalid_token"))
    }

    /** 2xx 响应中的 JSON-RPC error 归类为协议失败并保留错误码。 */
    @Test
    fun `协议错误归类为协议失败`() = runBlocking {
        val transport = methodTransport { _, request ->
            rpcError(requestId(request), code = -32020, message = "Bad result")
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport)

        val failure = assertFailsWith<McpFailure.Protocol> { client.discoverTools() }

        assertEquals(-32020, failure.rpcCode)
        assertEquals("Bad result", failure.rpcMessage)
        assertEquals(McpFailureCode.PROTOCOL, failure.code)
    }

    /** 非 JSON 或缺少 result 的 2xx 响应归类为响应结构不符。 */
    @Test
    fun `无法解析的正文与缺少结果归类为结构不符`() = runBlocking {
        val badJson = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            McpFakeTransport { McpHttpResponse(statusCode = 200, body = "not-json") },
        )
        assertEquals(
            McpFailureCode.INVALID_RESPONSE,
            assertFailsWith<McpFailure.InvalidResponse> { badJson.discoverTools() }.code,
        )
        val missingResult = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            McpFakeTransport { McpHttpResponse(statusCode = 200, body = "{\"jsonrpc\":\"2.0\",\"id\":1}") },
        )
        assertEquals(
            McpFailureCode.INVALID_RESPONSE,
            assertFailsWith<McpFailure.InvalidResponse> { missingResult.discoverTools() }.code,
        )
    }

    /** 旧协议初始化返回不支持的版本时终止握手。 */
    @Test
    fun `不支持的旧协议版本按失败处理`() = runBlocking {
        val transport = methodTransport { _, request ->
            rpcResult(requestId(request), initializeResult(protocolVersion = "2020-01-01"))
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LEGACY), transport)

        val failure = assertFailsWith<McpFailure.UnsupportedProtocol> { client.discoverTools() }

        assertEquals(McpFailureCode.UNSUPPORTED_PROTOCOL, failure.code)
        assertEquals("2020-01-01", failure.version)
    }

    /** 401 且无可用刷新时返回带挑战的 HTTP 失败；刷新回调失败后不再重复重试。 */
    @Test
    fun `401无刷新或刷新失败不无限重试`() = runBlocking {
        var attempts = 0
        val transport = methodTransport { _, _ ->
            attempts++
            McpHttpResponse(
                statusCode = 401,
                headers = mapOf("WWW-Authenticate" to "Bearer resource_metadata=\"https://auth.example.com/.well-known/oauth-protected-resource\""),
            )
        }
        val withoutRefresh = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport)
        val first = assertFailsWith<McpFailure.HttpStatus> { withoutRefresh.discoverTools() }
        assertEquals(401, first.statusCode)
        assertTrue(first.wwwAuthenticate.orEmpty().contains("resource_metadata"))
        assertEquals(1, attempts)

        val failingRefresh = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            transport,
            bearerToken = "token",
            onUnauthorizedRefresh = { null },
        )
        assertFailsWith<McpFailure.HttpStatus> { failingRefresh.discoverTools() }
        assertEquals(2, attempts)
    }

    /** 已关闭客户端拒绝新的请求。 */
    @Test
    fun `关闭后拒绝新请求`() = runBlocking {
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), McpFakeTransport { McpHttpResponse(200) })
        client.close()
        val failure = assertFailsWith<McpFailure.Closed> { client.discoverTools() }
        assertEquals(McpFailureCode.CLOSED, failure.code)
    }
}
