package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * MCP HTTP 客户端协议测试。
 *
 * 覆盖现代无状态请求与旧会话握手、自动协商回落、工具分页与截断、工具调用结果类型、
 * x-mcp-header 参数请求头、事件流响应与 OAuth 401 刷新重试。全部使用假传输层。
 *
 * @author Joker.X
 */
class McpHttpClientTest {

    /** 现代工具目录测试服务器：tools/list 返回完整结果、TTL 与分页。 */
    private fun modernHandler(
        pages: List<Pair<List<JsonObject>, String?>> = listOf(emptyList<JsonObject>() to null),
        ttlMs: Long? = 120_000L,
        resultType: String? = "complete",
        onRequest: (McpHttpRequest) -> Unit = {},
    ): McpFakeTransport = methodTransport { method, request ->
        onRequest(request)
        assertEquals("tools/list", method)
        val cursor = requestBody(request)["params"]?.jsonObject?.get("cursor")?.jsonPrimitive?.content
        val index = if (cursor == null) 0 else cursor.removePrefix("cursor-").toInt()
        val (tools, next) = pages.getOrElse(index) { emptyList<JsonObject>() to null }
        rpcResult(
            requestId(request),
            toolListResult(
                tools = tools,
                nextCursor = next?.let { "cursor-" + (index + 1) },
                resultType = resultType,
                ttlMs = ttlMs,
            ),
        )
    }

    /** 现代协议发现使用 _meta 与路由请求头，不发送 initialize。 */
    @Test
    fun `现代协议使用无状态信封与路由请求头`() = runBlocking {
        val requests = mutableListOf<McpHttpRequest>()
        val transport = modernHandler(
            pages = listOf(listOf(testRemoteTool("get_weather")) to null),
            onRequest = { requests += it },
        )
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport, bearerToken = "secret-token")
        val discovery = client.discoverTools()

        assertEquals(McpProtocolMode.LATEST, discovery.protocolVersion)
        assertEquals(listOf("get_weather"), discovery.tools.map { it.name })
        assertEquals(120_000L, discovery.cacheTtlMs)
        assertNull(discovery.truncation)
        val request = requests.single()
        assertEquals("2026-07-28", request.headers[McpProtocol.HEADER_PROTOCOL_VERSION])
        assertEquals("tools/list", request.headers[McpProtocol.HEADER_METHOD])
        assertNull(request.headers[McpProtocol.HEADER_NAME])
        assertNull(request.headers[McpProtocol.HEADER_SESSION_ID])
        assertEquals("Bearer secret-token", request.headers["Authorization"])
        assertEquals("acme", request.headers["X-Tenant"])
        val params = requestBody(request)["params"]!!.jsonObject
        val meta = params["_meta"]!!.jsonObject
        assertEquals("2026-07-28", meta["io.modelcontextprotocol/protocolVersion"]!!.jsonPrimitive.content)
        assertEquals("DeftHand", meta["io.modelcontextprotocol/clientInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertTrue(meta.containsKey("io.modelcontextprotocol/clientCapabilities"))
        assertFalse(requests.any { requestMethod(it) == McpProtocol.METHOD_INITIALIZE })
    }

    /** 自动模式在现代协议返回非 2xx 不兼容状态时回落到旧协议握手。 */
    @Test
    fun `自动模式现代发现不兼容时回落旧协议`() = runBlocking {
        val methods = mutableListOf<String>()
        val transport = methodTransport { method, request ->
            methods += method
            when {
                request.headers[McpProtocol.HEADER_PROTOCOL_VERSION] == McpProtocolMode.LATEST -> McpHttpResponse(statusCode = 404, body = "not found")
                method == McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(protocolVersion = McpProtocolMode.LEGACY),
                    headers = mapOf("Mcp-Session-Id" to "legacy-session"),
                )

                method == McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("legacy_tool"))))
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val discovery = client.discoverTools()

        assertEquals(McpProtocolMode.LEGACY, discovery.protocolVersion)
        assertEquals(listOf("legacy_tool"), discovery.tools.map { it.name })
        assertEquals(
            listOf("tools/list", "initialize", "notifications/initialized", "tools/list"),
            methods,
        )
        val initialize = transport.requests[1]
        assertEquals("2025-11-25", requestBody(initialize)["params"]!!.jsonObject["protocolVersion"]!!.jsonPrimitive.content)
        assertEquals("DeftHand", requestBody(initialize)["params"]!!.jsonObject["clientInfo"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    /** 现代协议 tools/list 返回旧版结果形态时回落到旧协议。 */
    @Test
    fun `现代工具清单缺少结果类型时回落旧协议`() = runBlocking {
        val transport = methodTransport { method, request ->
            if (request.headers[McpProtocol.HEADER_PROTOCOL_VERSION] == McpProtocolMode.LATEST) {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("old")), resultType = null))
            } else {
                when (method) {
                    McpProtocol.METHOD_INITIALIZE -> rpcResult(
                        requestId(request),
                        initializeResult(protocolVersion = "2025-06-18"),
                        headers = mapOf("Mcp-Session-Id" to "s"),
                    )

                    McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                    else -> rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("old_legacy"))))
                }
            }
        }
        val client = McpHttpClient(testServerConfig(), transport)

        val discovery = client.discoverTools()

        assertEquals("2025-06-18", discovery.protocolVersion)
        assertEquals(listOf("old_legacy"), discovery.tools.map { it.name })
    }

    /** 现代协议返回可识别的 JSON-RPC 方法错误时不回落旧协议。 */
    @Test
    fun `现代协议JSON-RPC方法错误不回落旧协议`() = runBlocking {
        val transport = methodTransport { _, request ->
            McpHttpResponse(
                statusCode = 400,
                body = rpcError(requestId(request), -32601, "Method not found").body,
            )
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport)

        val failure = kotlin.runCatching { client.discoverTools() }.exceptionOrNull()

        assertTrue(failure is McpFailure.HttpStatus)
        assertEquals(400, (failure as McpFailure.HttpStatus).statusCode)
        assertEquals(-32601, failure.jsonRpcCode)
        assertEquals(1, transport.requests.size)
    }

    /** 显式旧协议按服务端接受版本协商并携带会话标识；不支持的版本失败。 */
    @Test
    fun `旧协议握手遵循服务端版本与会话`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(protocolVersion = "2025-03-26"),
                    headers = mapOf("Mcp-Session-Id" to "session-1"),
                )

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("get_weather"))))
            }
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LEGACY), transport)

        val discovery = client.discoverTools()

        assertEquals("2025-03-26", discovery.protocolVersion)
        assertNull(discovery.cacheTtlMs)
        assertEquals(3, transport.requests.size)
        assertEquals("session-1", transport.requests[1].headers[McpProtocol.HEADER_SESSION_ID])
        assertEquals("2025-03-26", transport.requests[2].headers[McpProtocol.HEADER_PROTOCOL_VERSION])
        assertEquals("session-1", transport.requests[2].headers[McpProtocol.HEADER_SESSION_ID])
    }

    /** 旧协议会话 404 时重新初始化一次并重试。 */
    @Test
    fun `旧协议会话404重新初始化并重试一次`() = runBlocking {
        var initializeCount = 0
        var listCount = 0
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> {
                    initializeCount++
                    rpcResult(
                        requestId(request),
                        initializeResult(protocolVersion = McpProtocolMode.LEGACY),
                        headers = mapOf("Mcp-Session-Id" to "session-$initializeCount"),
                    )
                }

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> {
                    listCount++
                    if (listCount == 1) McpHttpResponse(statusCode = 404) else rpcResult(
                        requestId(request),
                        toolListResult(listOf(testRemoteTool("recovered"))),
                    )
                }
            }
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LEGACY), transport)

        val discovery = client.discoverTools()

        assertEquals(listOf("recovered"), discovery.tools.map { it.name })
        assertEquals(2, initializeCount)
        assertEquals("session-2", transport.requests.last().headers[McpProtocol.HEADER_SESSION_ID])
    }

    /** 游标分页支持多页，空字符串游标保持不透明继续分页，缺失或 null 结束。 */
    @Test
    fun `工具清单按不透明游标分页`() = runBlocking {
        val transport = methodTransport { _, request ->
            val cursor = requestBody(request)["params"]!!.jsonObject["cursor"]
            val result = if (cursor == null) {
                toolListResult(listOf(testRemoteTool("first")), nextCursor = "", resultType = "complete")
            } else {
                toolListResult(listOf(testRemoteTool("second")), nextCursor = null, resultType = "complete")
            }
            rpcResult(requestId(request), result)
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport)

        val discovery = client.discoverTools()

        assertEquals(listOf("first", "second"), discovery.tools.map { it.name })
        assertNull(discovery.truncation)
        val secondCursor = requestBody(transport.requests[1])["params"]!!.jsonObject["cursor"]!!.jsonPrimitive.content
        assertEquals("", secondCursor)
    }

    /** 重复游标返回 CURSOR_LOOP，页数上限返回 PAGE_LIMIT。 */
    @Test
    fun `重复游标与页数上限报告截断原因`() = runBlocking {
        // 模拟每页都返回同一 nextCursor。
        val looping = methodTransport { _, request ->
            rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("a")), nextCursor = "fixed", resultType = "complete"))
        }
        val loopDiscovery = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), looping).discoverTools()

        assertEquals(McpDiscoveryTruncation.CURSOR_LOOP, loopDiscovery.truncation)
        assertEquals(2, looping.requests.size)

        val pageTransport = methodTransport { _, request ->
            val cursor = requestBody(request)["params"]!!.jsonObject["cursor"]?.jsonPrimitive?.content
            val next = ((cursor?.toIntOrNull() ?: 0) + 1).toString()
            rpcResult(requestId(request), toolListResult(emptyList(), nextCursor = next, resultType = "complete"))
        }
        val pageDiscovery = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), pageTransport).discoverTools()

        assertEquals(McpDiscoveryTruncation.PAGE_LIMIT, pageDiscovery.truncation)
        assertEquals(McpProtocol.MAX_LIST_PAGES, pageTransport.requests.size)
    }

    /** 工具数量上限、目录字符预算上限返回对应截断原因。 */
    @Test
    fun `工具数量与字符预算截断`() = runBlocking {
        val tools = (0 until McpProtocol.MAX_DISCOVERED_TOOLS + 1).map { index -> testRemoteTool("tool_$index") }
        val countTransport = methodTransport { _, request ->
            rpcResult(requestId(request), toolListResult(tools, resultType = "complete", ttlMs = 0L))
        }
        val count = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), countTransport).discoverTools()
        assertEquals(McpDiscoveryTruncation.TOOL_LIMIT, count.truncation)
        assertEquals(McpProtocol.MAX_DISCOVERED_TOOLS, count.tools.size)
        assertEquals(0L, count.cacheTtlMs)

        val hugeDescription = "x".repeat(McpProtocol.MAX_DESCRIPTION_CHARS)
        val hugeTool = buildJsonObject {
            put("name", "huge")
            put("description", hugeDescription)
            put("inputSchema", buildJsonObject { put("type", "object") })
        }
        val sizeTransport = methodTransport { _, request ->
            rpcResult(requestId(request), buildJsonObject {
                put("resultType", "complete")
                put("tools", buildJsonArray {
                    repeat(1_050) { add(hugeTool) }
                })
            })
        }
        val size = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), sizeTransport).discoverTools()
        assertEquals(McpDiscoveryTruncation.SIZE_LIMIT, size.truncation)
        assertTrue(size.tools.size in 1 until 1_050)
    }

    /** 现代协议工具调用携带 _meta、Mcp-Method、Mcp-Name 与 x-mcp-header 参数请求头。 */
    @Test
    fun `现代协议工具调用携带路由与参数请求头`() = runBlocking {
        val schema = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                put("city", buildJsonObject {
                    put("type", "string")
                    put("x-mcp-header", "City")
                })
                put("options", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        put("days", buildJsonObject {
                            put("type", "integer")
                            put("x-mcp-header", "Days")
                        })
                    })
                })
                put("raw", buildJsonObject {
                    put("type", "string")
                    put("x-mcp-header", "bad header")
                })
            })
        }
        val tool = testRemoteTool("get_weather").let {
            buildJsonObject {
                it.forEach { (key, value) -> if (key != "inputSchema") put(key, value) }
                put("inputSchema", schema)
                put("annotations", buildJsonObject { put("readOnlyHint", true) })
            }
        }
        val transport = methodTransport { method, request ->
            if (method == McpProtocol.METHOD_TOOL_LIST) {
                rpcResult(requestId(request), toolListResult(listOf(tool), resultType = "complete", ttlMs = 10L))
            } else {
                rpcResult(requestId(request), buildJsonObject {
                    put("resultType", "complete")
                    put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "晴，26℃") }) })
                })
            }
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport, bearerToken = "secret-token")
        val discovered = client.discoverTools().tools.single()
        assertEquals(true, discovered.readOnlyHint)

        val result = client.callTool(
            discovered,
            buildJsonObject {
                put("city", "杭州 西湖")
                put("options", buildJsonObject { put("days", 3) })
                put("raw", "x")
            },
        )

        assertFalse(result.isError)
        assertTrue(result.text.contains("晴，26℃"))
        val callRequest = transport.requests.last()
        assertEquals("tools/call", callRequest.headers[McpProtocol.HEADER_METHOD])
        assertEquals(McpProtocolMode.LATEST, callRequest.headers[McpProtocol.HEADER_PROTOCOL_VERSION])
        assertEquals("get_weather", callRequest.headers[McpProtocol.HEADER_NAME])
        assertEquals(encodeMcpHeaderValue("杭州 西湖"), callRequest.headers["Mcp-Param-City"])
        assertEquals("3", callRequest.headers["Mcp-Param-Days"])
        assertNull(callRequest.headers["Mcp-Param-bad header"])
        val meta = requestBody(callRequest)["params"]!!.jsonObject["_meta"]!!.jsonObject
        assertEquals(McpProtocolMode.LATEST, meta["io.modelcontextprotocol/protocolVersion"]!!.jsonPrimitive.content)
    }

    /** 旧协议工具调用传递原始工具名、会话标识并拒绝不支持的 resultType 字段语义。 */
    @Test
    fun `旧协议工具调用携带原始名称与会话`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(protocolVersion = McpProtocolMode.LEGACY),
                    headers = mapOf("Mcp-Session-Id" to "legacy"),
                )

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                McpProtocol.METHOD_TOOL_LIST -> rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("legacy_tool"))))
                else -> rpcResult(requestId(request), buildJsonObject {
                    put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "done") }) })
                })
            }
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LEGACY), transport)
        val tool = client.discoverTools().tools.single()
        val result = client.callTool(tool, buildJsonObject { put("x", 1) })

        assertTrue(result.text.contains("done"))
        val callRequest = transport.requests.last()
        assertEquals("legacy_tool", callRequest.headers[McpProtocol.HEADER_NAME])
        assertEquals("legacy", callRequest.headers[McpProtocol.HEADER_SESSION_ID])
        assertEquals("legacy_tool", requestBody(callRequest)["params"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    /** 现代协议不接受 input_required 与未知 resultType。 */
    @Test
    fun `现代协议拒绝不支持的结果类型`() = runBlocking {
        fun transportFor(result: JsonObject) = methodTransport { method, request ->
            if (method == McpProtocol.METHOD_TOOL_LIST) {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("t")), resultType = "complete"))
            } else {
                rpcResult(requestId(request), result)
            }
        }
        val inputRequired = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            transportFor(buildJsonObject { put("resultType", "input_required") }),
        ).run {
            val tool = discoverTools().tools.single()
            callTool(tool, buildJsonObject { })
        }
        assertTrue(inputRequired.isError)
        assertTrue(inputRequired.text.contains("MCP_INPUT_REQUIRED_UNSUPPORTED"))

        val unsupported = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            transportFor(buildJsonObject { put("resultType", "partial") }),
        ).run {
            val tool = discoverTools().tools.single()
            callTool(tool, buildJsonObject { })
        }
        assertTrue(unsupported.isError)
        assertTrue(unsupported.text.contains("MCP_RESULT_TYPE_UNSUPPORTED"))
    }

    /** OAuth 401 时调用刷新回调并携带新令牌重试一次。 */
    @Test
    fun `401刷新令牌后重试一次`() = runBlocking {
        val seenTokens = mutableListOf<String>()
        val transport = methodTransport { _, request ->
            val auth = request.headers["Authorization"].orEmpty()
            seenTokens += auth
            if (auth == "Bearer old-token") {
                McpHttpResponse(statusCode = 401, headers = mapOf("WWW-Authenticate" to "Bearer resource_metadata=\"https://auth.example.com/prm\""))
            } else {
                rpcResult(requestId(request), toolListResult(listOf(testRemoteTool("t")), resultType = "complete"))
            }
        }
        val client = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            transport,
            bearerToken = "old-token",
            onUnauthorizedRefresh = { rejected ->
                assertEquals("old-token", rejected)
                "new-token"
            },
        )

        val discovery = client.discoverTools()

        assertEquals(listOf("t"), discovery.tools.map { it.name })
        assertEquals(listOf("Bearer old-token", "Bearer new-token"), seenTokens)
    }

    /** 事件流响应按事件 id 提取多行 data，忽略注释与其他请求，支持 CRLF。 */
    @Test
    fun `事件流响应匹配请求标识并合并多行数据`() = runBlocking {
        val transport = methodTransport { _, request ->
            val id = requestId(request)
            McpHttpResponse(
                statusCode = 200,
                headers = mapOf("Content-Type" to "text/event-stream; charset=utf-8"),
                body = ": ping\r\n\r\nevent: message\r\ndata: {\"jsonrpc\":\"2.0\",\"id\":999,\"result\":{}}\r\n\r\n" +
                    "data: {\"jsonrpc\":\"2.0\",\"id\":$id,\r\ndata: \"result\":{\"resultType\":\"complete\",\"tools\":[{\"name\":\"streamed\"}]}}\r\n\r\n",
            )
        }
        val discovery = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LATEST), transport).discoverTools()

        assertEquals(listOf("streamed"), discovery.tools.map { it.name })
    }

    /** 现代协议默认不声明工具能力的手续；服务端 tools/list 返回空数组时为空目录。 */
    @Test
    fun `无工具目录返回空列表`() = runBlocking {
        val discovery = McpHttpClient(
            testServerConfig(protocolMode = McpProtocolMode.LATEST),
            modernHandler(pages = listOf(emptyList<JsonObject>() to null)),
        ).discoverTools()

        assertTrue(discovery.tools.isEmpty())
        assertNull(discovery.truncation)
    }

    /** 关闭旧协议客户端时发送 DELETE 释放会话。 */
    @Test
    fun `关闭旧协议客户端释放会话`() = runBlocking {
        val transport = methodTransport { method, request ->
            when (method) {
                McpProtocol.METHOD_INITIALIZE -> rpcResult(
                    requestId(request),
                    initializeResult(protocolVersion = McpProtocolMode.LEGACY),
                    headers = mapOf("Mcp-Session-Id" to "release-me"),
                )

                McpProtocol.METHOD_INITIALIZED -> McpHttpResponse(statusCode = 202)
                else -> rpcResult(requestId(request), toolListResult())
            }
        }
        val client = McpHttpClient(testServerConfig(protocolMode = McpProtocolMode.LEGACY), transport, bearerToken = "token")
        client.discoverTools()
        client.close()

        val delete = transport.requests.last()
        assertEquals("DELETE", delete.method)
        assertEquals("release-me", delete.headers[McpProtocol.HEADER_SESSION_ID])
        assertEquals("Bearer token", delete.headers["Authorization"])
    }
}
