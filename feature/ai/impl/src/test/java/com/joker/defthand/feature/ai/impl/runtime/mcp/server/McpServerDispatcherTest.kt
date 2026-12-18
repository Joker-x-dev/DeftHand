package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test

/**
 * 本地 MCP 服务协议分发测试。
 *
 * 覆盖现代无状态协议与旧版会话协议两代握手、版本协商、镜像请求头校验、工具清单、工具调用、
 * 错误响应结构、会话注销、通知请求与访问控制前置顺序，使用假后端验证调用参数与客户端名称传递。
 *
 * @author Joker.X
 */
class McpServerDispatcherTest {

    /** 工具来源替身。 */
    private val backend = FakeMcpServerBackend()

    /** 当前访问令牌。 */
    private var token = "dh_test_token"

    /** 是否允许局域网来源。 */
    private var lan = false

    /** 待测访问控制。 */
    private val access = McpServerAccess({ token }, { lan }, { 500_000L })

    /** 待测分发器。 */
    private val dispatcher = McpServerDispatcher(backend, access, "1.2.3")

    /** 默认请求头。 */
    private val baseHeaders = mapOf(
        "host" to "127.0.0.1:8790",
        "authorization" to "Bearer dh_test_token",
        "content-type" to "application/json",
    )

    /**
     * 构造并处理一次请求。
     *
     * @param body 请求体文本
     * @param headers 附加请求头，覆盖默认头
     * @param method 请求方法
     * @param path 请求路径
     * @return HTTP 响应
     */
    private fun send(
        body: String,
        headers: Map<String, String> = emptyMap(),
        method: String = "POST",
        path: String = "/mcp",
    ): McpHttpResponse = dispatcher.handle(
        McpHttpRequest(
            method = method,
            target = path,
            headers = baseHeaders + headers.mapKeys { it.key.lowercase() },
            body = body.toByteArray(Charsets.UTF_8),
            remoteAddress = java.net.InetAddress.getByName("127.0.0.1"),
        ),
    )

    /** 把响应体解析为 JSON 对象。 */
    private fun body(response: McpHttpResponse): JsonObject = Json.parseToJsonElement(response.body).jsonObject

    /** 读取错误对象。 */
    private fun errorOf(response: McpHttpResponse): JsonObject = body(response).getValue("error").jsonObject

    /**
     * 构造原始 JSON-RPC 请求文本。
     *
     * @param id 请求标识，null 表示通知请求
     * @param method 方法名
     * @param params 参数对象
     * @return 请求文本
     */
    private fun rpc(id: Any?, method: String, params: JsonObject = JsonObject(emptyMap())): String = buildJsonObject {
        put("jsonrpc", "2.0")
        when (id) {
            null -> Unit
            is Int -> put("id", id)
            else -> put("id", id.toString())
        }
        put("method", method)
        put("params", params)
    }.toString()

    /**
     * 构造现代协议参数，附带版本与可选客户端名称。
     *
     * @param clientName 客户端名称
     * @return 参数对象
     */
    private fun modernParams(clientName: String = "claw"): JsonObject = buildJsonObject {
        put(
            McpServerDispatcher.EXTENSION_KEY,
            buildJsonObject {
                put("io.modelcontextprotocol/protocolVersion", McpServerDispatcher.MODERN_VERSION)
                put(
                    "io.modelcontextprotocol/clientInfo",
                    buildJsonObject { put("name", clientName) },
                )
            },
        )
    }

    /**
     * 发送现代协议请求。
     *
     * @param method 方法名
     * @param params 参数对象
     * @param headers 附加请求头
     * @param id 请求标识，null 表示通知
     * @return HTTP 响应
     */
    private fun modern(
        method: String,
        params: JsonObject = modernParams(),
        headers: Map<String, String> = mapOf(
            "mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION,
            "mcp-method" to method,
        ),
        id: Any? = 1,
    ): McpHttpResponse = send(rpc(id, method, params), headers)

    /** 旧版握手返回协商版本、工具能力、服务身份与会话头。 */
    @Test
    fun `legacy initialize negotiates version and issues session`() {
        val response = send(
            rpc(
                1,
                "initialize",
                buildJsonObject {
                    put("protocolVersion", "2025-06-18")
                    put("clientInfo", buildJsonObject { put("name", "cli-tool") })
                },
            ),
        )
        assertEquals(200, response.status)
        val result = body(response).getValue("result").jsonObject
        assertEquals("2025-06-18", result.getValue("protocolVersion").jsonPrimitive.content)
        assertEquals("DeftHand", result.getValue("serverInfo").jsonObject.getValue("name").jsonPrimitive.content)
        assertEquals("1.2.3", result.getValue("serverInfo").jsonObject.getValue("version").jsonPrimitive.content)
        assertEquals("false", result.getValue("capabilities").jsonObject.getValue("tools").jsonObject.getValue("listChanged").jsonPrimitive.content)
        assertEquals(backend.instructions, result.getValue("instructions").jsonPrimitive.content)
        val sessionId = response.headers["Mcp-Session-Id"]
        assertNotNull(sessionId)
        assertTrue(sessionId.isNotBlank())
    }

    /** 未支持的旧版本协商为首选旧版本，仍签发独立会话。 */
    @Test
    fun `legacy initialize falls back to newest legacy version`() {
        val first = send(rpc(1, "initialize", buildJsonObject { put("protocolVersion", "2024-11-05") }))
        val second = send(rpc(2, "initialize", buildJsonObject { put("protocolVersion", "2024-11-05") }))
        assertEquals(
            McpServerDispatcher.LEGACY_VERSIONS.first(),
            body(first).getValue("result").jsonObject.getValue("protocolVersion").jsonPrimitive.content,
        )
        assertTrue(first.headers["Mcp-Session-Id"] != second.headers["Mcp-Session-Id"])
    }

    /** 旧版会话内可完成工具发现、工具调用、心跳与通知请求，未知方法返回 200 错误。 */
    @Test
    fun `legacy session supports tools list call ping and notifications`() {
        val sessionId = send(
            rpc(1, "initialize", buildJsonObject {
                put("protocolVersion", "2025-03-26")
                put("clientInfo", buildJsonObject { put("name", "cli-tool") })
            }),
        ).headers.getValue("Mcp-Session-Id")
        val sessionHeaders = mapOf("mcp-session-id" to sessionId, "mcp-protocol-version" to "2025-03-26")

        val list = send(rpc(2, "tools/list"), sessionHeaders)
        assertEquals(200, list.status)
        val tools = body(list).getValue("result").jsonObject.getValue("tools").jsonArray
        assertEquals(listOf("device_status", "get_clipboard"), tools.map { it.jsonObject.getValue("name").jsonPrimitive.content })
        assertEquals(sessionId, list.headers["Mcp-Session-Id"])

        val allowed = send(
            rpc(3, "tools/call", buildJsonObject {
                put("name", "device_status")
                put("arguments", buildJsonObject { put("user_id", 7) })
            }),
            sessionHeaders,
        )
        assertEquals(200, allowed.status)
        val allowedResult = body(allowed).getValue("result").jsonObject
        assertEquals("false", allowedResult.getValue("isError").jsonPrimitive.content)
        val text = allowedResult.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content
        assertTrue(text.contains("test-device"))
        assertEquals("device_status", backend.calls.last().first)
        assertEquals(7, backend.calls.last().second.getValue("user_id").jsonPrimitive.int)
        assertEquals("cli-tool", backend.calls.last().third)

        val denied = send(
            rpc(4, "tools/call", buildJsonObject { put("name", "get_clipboard") }),
            sessionHeaders,
        )
        val deniedResult = body(denied).getValue("result").jsonObject
        assertEquals("true", deniedResult.getValue("isError").jsonPrimitive.content)
        val deniedPayload = Json.parseToJsonElement(
            deniedResult.getValue("content").jsonArray[0].jsonObject.getValue("text").jsonPrimitive.content,
        ).jsonObject
        assertEquals("USER_DENIED", deniedPayload.getValue("code").jsonPrimitive.content)
        assertEquals("false", deniedPayload.getValue("ok").jsonPrimitive.content)

        val ping = send(rpc(5, "ping"), sessionHeaders)
        assertEquals(200, ping.status)
        assertEquals("2.0", body(ping).getValue("jsonrpc").jsonPrimitive.content)
        assertEquals(JsonObject(emptyMap()), body(ping).getValue("result").jsonObject)

        val notified = send(rpc(null, "tools/list"), sessionHeaders)
        assertEquals(202, notified.status)
        assertEquals("", notified.body)

        val unknown = send(rpc(6, "prompts/list"), sessionHeaders)
        assertEquals(200, unknown.status)
        assertEquals(-32601, errorOf(unknown).getValue("code").jsonPrimitive.int)
        assertEquals(sessionId, unknown.headers["Mcp-Session-Id"])
    }

    /** 未知会话标识返回 404，不支持的版本头返回 400 并列出受支持版本。 */
    @Test
    fun `legacy session and version header errors`() {
        val unknownSession = send(rpc(1, "tools/list"), mapOf("mcp-session-id" to "missing-session"))
        assertEquals(404, unknownSession.status)
        assertEquals(-32600, errorOf(unknownSession).getValue("code").jsonPrimitive.int)

        val versionNotSupported = send(rpc(1, "tools/list"), mapOf("mcp-protocol-version" to "2024-11-05"))
        assertEquals(400, versionNotSupported.status)
        val data = errorOf(versionNotSupported).getValue("data").jsonObject
        assertEquals("2024-11-05", data.getValue("requested").jsonPrimitive.content)
        assertEquals(
            McpServerDispatcher.SUPPORTED_VERSIONS,
            data.getValue("supported").jsonArray.map { it.jsonPrimitive.content },
        )
    }

    /** 现代协议发现与工具清单返回支持版本、能力声明与完成标记。 */
    @Test
    fun `modern discover and tools list return decorated results`() {
        val discover = modern("server/discover", id = 11)
        assertEquals(200, discover.status)
        val result = body(discover).getValue("result").jsonObject
        assertEquals(
            McpServerDispatcher.SUPPORTED_VERSIONS,
            result.getValue("supportedVersions").jsonArray.map { it.jsonPrimitive.content },
        )
        assertEquals("complete", result.getValue("resultType").jsonPrimitive.content)
        assertEquals("private", result.getValue("cacheScope").jsonPrimitive.content)
        assertEquals(300_000, result.getValue("ttlMs").jsonPrimitive.content.toInt())
        val serverInfo = result.getValue(McpServerDispatcher.EXTENSION_KEY).jsonObject
            .getValue("io.modelcontextprotocol/serverInfo").jsonObject
        assertEquals("DeftHand", serverInfo.getValue("name").jsonPrimitive.content)
        assertEquals("1.2.3", serverInfo.getValue("version").jsonPrimitive.content)

        val list = modern("tools/list", id = "abc")
        val listResult = body(list).getValue("result").jsonObject
        assertEquals("abc", body(list).getValue("id").jsonPrimitive.content)
        val tools = listResult.getValue("tools").jsonArray
        assertEquals(2, tools.size)
        assertEquals("device_status", tools[0].jsonObject.getValue("name").jsonPrimitive.content)
        assertEquals("object", tools[0].jsonObject.getValue("inputSchema").jsonObject.getValue("type").jsonPrimitive.content)
        assertEquals(30_000, listResult.getValue("ttlMs").jsonPrimitive.content.toInt())
        assertEquals("complete", listResult.getValue("resultType").jsonPrimitive.content)
    }

    /** 现代协议缺少或不匹配的镜像头返回 400 与 -32020，且不触发工具执行。 */
    @Test
    fun `modern mirrored headers are validated`() {
        val missingVersion = send(rpc(1, "tools/list", modernParams()), mapOf("mcp-method" to "tools/list"))
        assertEquals(400, missingVersion.status)
        assertEquals(-32020, errorOf(missingVersion).getValue("code").jsonPrimitive.int)

        val versionMismatch = modern(
            "tools/list",
            headers = mapOf("mcp-protocol-version" to "2025-11-25", "mcp-method" to "tools/list"),
        )
        assertEquals(400, versionMismatch.status)
        assertEquals(-32020, errorOf(versionMismatch).getValue("code").jsonPrimitive.int)

        val unsupported = modern(
            "tools/list",
            params = buildJsonObject {
                put(McpServerDispatcher.EXTENSION_KEY, buildJsonObject { put("io.modelcontextprotocol/protocolVersion", "2026-01-01") })
            },
            headers = mapOf("mcp-protocol-version" to "2026-01-01", "mcp-method" to "tools/list"),
        )
        assertEquals(400, unsupported.status)
        assertEquals(-32022, errorOf(unsupported).getValue("code").jsonPrimitive.int)
        assertEquals(
            "2026-01-01",
            errorOf(unsupported).getValue("data").jsonObject.getValue("requested").jsonPrimitive.content,
        )

        val missingMethod = send(
            rpc(1, "tools/list", modernParams()),
            mapOf("mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION),
        )
        assertEquals(400, missingMethod.status)
        assertEquals(-32020, errorOf(missingMethod).getValue("code").jsonPrimitive.int)

        val methodMismatch = modern(
            "tools/list",
            headers = mapOf("mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION, "mcp-method" to "server/discover"),
        )
        assertEquals(400, methodMismatch.status)
        assertEquals(-32020, errorOf(methodMismatch).getValue("code").jsonPrimitive.int)

        val toolsCallParams = buildJsonObject {
            put(McpServerDispatcher.EXTENSION_KEY, modernParams().getValue(McpServerDispatcher.EXTENSION_KEY))
            put("name", "device_status")
        }
        val missingName = modern(
            "tools/call",
            params = toolsCallParams,
            headers = mapOf("mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION, "mcp-method" to "tools/call"),
        )
        assertEquals(400, missingName.status)
        assertEquals(-32020, errorOf(missingName).getValue("code").jsonPrimitive.int)

        val nameMismatch = modern(
            "tools/call",
            params = toolsCallParams,
            headers = mapOf(
                "mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION,
                "mcp-method" to "tools/call",
                "mcp-name" to "get_clipboard",
            ),
        )
        assertEquals(400, nameMismatch.status)
        assertEquals(-32020, errorOf(nameMismatch).getValue("code").jsonPrimitive.int)
        assertTrue(backend.calls.isEmpty())
    }

    /** 现代协议工具调用支持明文与 base64 编码的工具名镜像头，并传递客户端名称。 */
    @Test
    fun `modern tools call accepts plain and base64 name headers`() {
        val plainHeaders = mapOf(
            "mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION,
            "mcp-method" to "tools/call",
            "mcp-name" to "device_status",
        )
        val params = buildJsonObject {
            put(McpServerDispatcher.EXTENSION_KEY, modernParams("desktop-client").getValue(McpServerDispatcher.EXTENSION_KEY))
            put("name", "device_status")
            put("arguments", buildJsonObject { put("flag", true) })
        }
        val plain = modern("tools/call", params = params, headers = plainHeaders, id = 9)
        assertEquals(200, plain.status)
        val result = body(plain).getValue("result").jsonObject
        assertEquals("complete", result.getValue("resultType").jsonPrimitive.content)
        assertEquals("false", result.getValue("isError").jsonPrimitive.content)
        assertEquals("desktop-client", backend.calls.last().third)
        assertEquals("true", backend.calls.last().second.getValue("flag").jsonPrimitive.content)
        assertNotNull(result.getValue(McpServerDispatcher.EXTENSION_KEY).jsonObject["io.modelcontextprotocol/serverInfo"])

        val encoded = "=?base64?" + java.util.Base64.getEncoder().encodeToString("get_clipboard".toByteArray()) + "?="
        val encodedParams = buildJsonObject {
            put(McpServerDispatcher.EXTENSION_KEY, modernParams().getValue(McpServerDispatcher.EXTENSION_KEY))
            put("name", "get_clipboard")
        }
        val denied = modern(
            "tools/call",
            params = encodedParams,
            headers = plainHeaders + ("mcp-name" to encoded),
            id = 10,
        )
        assertEquals(200, denied.status, denied.body)
        val deniedResult = body(denied).getValue("result").jsonObject
        assertEquals("true", deniedResult.getValue("isError").jsonPrimitive.content)
        assertEquals("get_clipboard", backend.calls.last().first)
        assertEquals("device_status,get_clipboard", backend.calls.joinToString(",") { it.first })
    }

    /** 编码头解码失败返回 null；非编码格式原样返回。 */
    @Test
    fun `header value decoding handles plain base64 and malformed input`() {
        assertEquals("get_clipboard", McpServerDispatcher.decodeHeaderValue("get_clipboard"))
        assertEquals("中文工具", McpServerDispatcher.decodeHeaderValue("=?base64?5Lit5paH5bel5YW3?="))
        assertNull(McpServerDispatcher.decodeHeaderValue("=?base64?***?="))
    }

    /** 现代协议通知返回 202，未知方法返回 404 与 -32601。 */
    @Test
    fun `modern notifications and unknown method responses`() {
        val notified = modern("tools/list", id = null)
        assertEquals(202, notified.status)
        val unknown = modern("prompts/list")
        assertEquals(404, unknown.status)
        assertEquals(-32601, errorOf(unknown).getValue("code").jsonPrimitive.int)
    }

    /** 非法 JSON、批量请求与非法请求结构返回对应 JSON-RPC 错误码。 */
    @Test
    fun `malformed bodies return json rpc errors`() {
        val parseError = send("{")
        assertEquals(400, parseError.status)
        assertEquals(-32700, errorOf(parseError).getValue("code").jsonPrimitive.int)
        assertEquals("null", body(parseError).getValue("id").toString())

        val batch = send("[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}]")
        assertEquals(400, batch.status)
        assertEquals(-32600, errorOf(batch).getValue("code").jsonPrimitive.int)

        val missingVersion = send("{\"jsonrpc\":\"1.0\",\"id\":1,\"method\":\"ping\"}")
        assertEquals(400, missingVersion.status)
        assertEquals(-32600, errorOf(missingVersion).getValue("code").jsonPrimitive.int)

        val blankMethod = send("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"\"}")
        assertEquals(400, blankMethod.status)
        assertEquals(-32600, errorOf(blankMethod).getValue("code").jsonPrimitive.int)
    }

    /** 工具调用的名称与参数形状错误返回 -32602，未知工具同样返回 -32602。 */
    @Test
    fun `tools call validates name and arguments`() {
        val headers = mapOf("mcp-protocol-version" to McpServerDispatcher.MODERN_VERSION, "mcp-method" to "tools/call")
        val missingName = modern(
            "tools/call",
            buildJsonObject { put(McpServerDispatcher.EXTENSION_KEY, modernParams().getValue(McpServerDispatcher.EXTENSION_KEY)) },
            headers = headers + ("mcp-name" to ""),
        )
        assertEquals(200, missingName.status)
        assertEquals(-32602, errorOf(missingName).getValue("code").jsonPrimitive.int)

        val badArguments = modern(
            "tools/call",
            buildJsonObject { put(McpServerDispatcher.EXTENSION_KEY, modernParams().getValue(McpServerDispatcher.EXTENSION_KEY)); put("name", "device_status"); put("arguments", buildJsonArray { add(JsonPrimitive(1)) }) },
            headers = headers + ("mcp-name" to "device_status"),
        )
        assertEquals(200, badArguments.status)
        assertEquals(-32602, errorOf(badArguments).getValue("code").jsonPrimitive.int)

        val unknownTool = send(
            rpc(2, "tools/call", buildJsonObject { put("name", "erase_everything") }),
        )
        assertEquals(200, unknownTool.status)
        assertEquals(-32602, errorOf(unknownTool).getValue("code").jsonPrimitive.int)
        assertTrue(backend.calls.isEmpty())
    }

    /** 端点路径与请求方法校验：错误路径 404，非 POST 或 DELETE 返回 405 与 Allow。 */
    @Test
    fun `endpoint path and method routing`() {
        val wrongPath = send(rpc(1, "ping"), path = "/other")
        assertEquals(404, wrongPath.status)
        assertEquals("", wrongPath.body)
        val get = send("", method = "GET")
        assertEquals(405, get.status)
        assertEquals("POST", get.headers["Allow"])
        val put = send("", method = "PUT")
        assertEquals(405, put.status)
        assertEquals("POST", put.headers["Allow"])

        val sessionId = send(rpc(1, "initialize", buildJsonObject { put("protocolVersion", "2025-06-18") }))
            .headers.getValue("Mcp-Session-Id")
        val delete = send("", headers = mapOf("mcp-session-id" to sessionId), method = "DELETE")
        assertEquals(200, delete.status)
        val secondDelete = send("", headers = mapOf("mcp-session-id" to sessionId), method = "DELETE")
        assertEquals(405, secondDelete.status)
        val afterDelete = send(rpc(2, "tools/list"), mapOf("mcp-session-id" to sessionId))
        assertEquals(404, afterDelete.status)
    }

    /** 访问控制在解析正文之前执行：未鉴权或非法来源请求返回鉴权错误而不是解析错误。 */
    @Test
    fun `access control runs before body parsing`() {
        val unauthorized = send("not json", headers = mapOf("authorization" to "Bearer dh_wrong"))
        assertEquals(401, unauthorized.status)
        assertEquals(McpServerDispatcher.SERVER_ERROR, errorOf(unauthorized).getValue("code").jsonPrimitive.int)
        assertEquals("Bearer", unauthorized.headers["WWW-Authenticate"])

        val origin = send(rpc(1, "initialize", buildJsonObject {}), headers = mapOf("origin" to "https://evil.example"))
        assertEquals(403, origin.status)
        val host = send(rpc(1, "initialize", buildJsonObject {}), headers = mapOf("host" to "evil.example:8790"))
        assertEquals(403, host.status)
    }
}
