package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP HTTP 客户端正常路径测试。
 *
 * 覆盖协议协商、认证头与会话标识、能力声明、工具分页、工具调用与事件流响应定位。
 * 全部用例使用假传输层，不发送真实网络请求；凭据只出现在请求头断言中，不写入日志。
 *
 * @author Joker.X
 */
class McpHttpClientTest {

    /** 初始化协商版本并携带协议头、认证头与客户端信息。 */
    @Test
    fun `初始化协商版本并携带协议头`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    id = requestId(request),
                    result = initializeResult("2025-03-26"),
                    headers = mapOf("Mcp-Session-Id" to "session-1"),
                )

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> rpcResult(requestId(request), toolListResult())
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val init = client.initialize()

        assertEquals("2025-03-26", init.protocolVersion)
        assertEquals("test-server", init.serverName)
        assertEquals("1.2.3", init.serverVersion)
        assertTrue(init.toolsSupported)
        assertEquals(2, transport.requests.size)

        val initializeRequest = transport.requests[0]
        assertEquals("Bearer secret-token", initializeRequest.headers["Authorization"])
        assertEquals("acme", initializeRequest.headers["X-Tenant"])
        assertEquals("2025-06-18", initializeRequest.headers[McpProtocol.HEADER_PROTOCOL_VERSION])
        assertEquals("application/json", initializeRequest.headers["Content-Type"])
        val initializeBody = requestBody(initializeRequest)
        assertEquals("initialize", initializeBody["method"]?.jsonPrimitive?.content)
        assertEquals(
            "2025-06-18",
            initializeBody["params"]?.jsonObject?.get("protocolVersion")?.jsonPrimitive?.content,
        )
        assertEquals(
            "DeftHand",
            initializeBody["params"]?.jsonObject?.get("clientInfo")?.jsonObject?.get("name")
                ?.jsonPrimitive?.content,
        )

        val notification = transport.requests[1]
        assertEquals(null, requestBody(notification)["id"])
        assertEquals("2025-03-26", notification.headers[McpProtocol.HEADER_PROTOCOL_VERSION])
        assertEquals("session-1", notification.headers[McpProtocol.HEADER_SESSION_ID])
    }

    /** 已握手时重复初始化不再发起请求。 */
    @Test
    fun `重复初始化复用协商结果`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(requestId(request), initializeResult())
                else -> McpHttpResponse(statusCode = 202)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        client.initialize()
        client.initialize()

        assertEquals(2, transport.requests.size)
    }

    /** 服务端未声明工具能力时不发起工具清单请求。 */
    @Test
    fun `未声明工具能力时不拉取清单`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(toolsSupported = false),
                )

                else -> McpHttpResponse(statusCode = 202)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val list = client.listTools()

        assertTrue(list.tools.isEmpty())
        assertEquals(2, transport.requests.size)
    }

    /** 工具清单按游标分页并解析参数 Schema。 */
    @Test
    fun `工具清单按游标分页`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(requestId(request), initializeResult())
                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                McpProtocol.METHOD_TOOL_LIST -> {
                    val cursor = requestBody(request)["params"]?.jsonObject?.get("cursor")
                        ?.jsonPrimitive?.content
                    if (cursor == null) {
                        rpcResult(
                            requestId(request),
                            toolListResult(listOf(testRemoteTool("get_weather")), nextCursor = "page-2"),
                        )
                    } else {
                        rpcResult(
                            requestId(request),
                            toolListResult(listOf(testRemoteTool("get_forecast"))),
                        )
                    }
                }

                else -> error("未预期的方法：" + method)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val list = client.listTools()

        assertEquals(listOf("get_weather", "get_forecast"), list.tools.map { tool -> tool.name })
        assertEquals(null, list.truncation)
        assertEquals("object", list.tools.first().inputSchema["type"]?.jsonPrimitive?.content)
        assertEquals(4, transport.requests.size)
    }

    /** 工具调用携带名称与参数并返回文本结果。 */
    @Test
    fun `工具调用返回文本结果`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(requestId(request), initializeResult())
                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                McpProtocol.METHOD_TOOL_CALL -> rpcResult(
                    requestId(request),
                    toolContentResult("晴，26℃"),
                )

                else -> error("未预期的方法：" + method)
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val result = client.callTool("get_weather", buildJsonObject { put("city", "Hangzhou") })

        assertEquals("晴，26℃", result.text)
        assertFalse(result.isError)
        val callBody = requestBody(transport.requests.last())
        assertEquals("get_weather", callBody["params"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
        assertEquals(
            "Hangzhou",
            callBody["params"]?.jsonObject?.get("arguments")?.jsonObject?.get("city")
                ?.jsonPrimitive?.content,
        )
    }

    /** 服务端判定失败的调用按工具失败处理。 */
    @Test
    fun `服务端失败结果按工具失败处理`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(requestId(request), initializeResult())
                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> rpcResult(requestId(request), toolErrorResult("城市不存在"))
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val failure = assertFailsWith<McpFailure.ToolError> {
            client.callTool("get_weather", buildJsonObject { })
        }

        assertEquals(McpFailureCode.TOOL_ERROR, failure.code)
        assertTrue(failure.message.orEmpty().contains("城市不存在"))
    }
}
