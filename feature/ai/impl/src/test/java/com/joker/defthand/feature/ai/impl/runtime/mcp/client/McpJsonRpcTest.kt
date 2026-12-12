package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * JSON-RPC 报文构造与解析测试。
 *
 * 覆盖请求与通知的字段形态、单个与批量响应的定位、error 对象转换以及结构不符的分类：
 * 报文形态错误会被服务端拒绝，解析过松会把错误响应当作成功结果交给模型。
 *
 * @author Joker.X
 */
class McpJsonRpcTest {

    /** 请求固定携带 jsonrpc、id、method 与 params。 */
    @Test
    fun `请求包含协议版本标识与参数`() {
        val text = McpJsonRpc.request(
            id = 7,
            method = "tools/list",
            params = McpJsonRpc.cursorParams("cursor-1"),
        )
        val json = McpJsonRpc.json.parseToJsonElement(text).jsonObject

        assertEquals("2.0", json["jsonrpc"]?.jsonPrimitive?.content)
        assertEquals("7", json["id"]?.jsonPrimitive?.content)
        assertEquals("tools/list", json["method"]?.jsonPrimitive?.content)
        assertEquals("cursor-1", json["params"]?.jsonObject?.get("cursor")?.jsonPrimitive?.content)
    }

    /** 通知不带 id。 */
    @Test
    fun `通知不带请求标识`() {
        val text = McpJsonRpc.notification("notifications/initialized", McpJsonRpc.emptyParams())
        val json = McpJsonRpc.json.parseToJsonElement(text).jsonObject

        assertEquals("2.0", json["jsonrpc"]?.jsonPrimitive?.content)
        assertEquals(null, json["id"])
        assertEquals("notifications/initialized", json["method"]?.jsonPrimitive?.content)
    }

    /** 初始化参数包含协议版本、能力与客户端信息。 */
    @Test
    fun `初始化参数包含能力与客户端信息`() {
        val params = McpJsonRpc.initializeParams(
            protocolVersion = "2025-06-18",
            clientName = "DeftHand",
            clientVersion = "1",
        )

        assertEquals("2025-06-18", params["protocolVersion"]?.jsonPrimitive?.content)
        assertEquals(true, params["capabilities"]?.jsonObject?.isEmpty())
        assertEquals("DeftHand", params["clientInfo"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
    }

    /** 解析返回 result 对象。 */
    @Test
    fun `解析返回结果对象`() {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 3)
            put("result", buildJsonObject { put("ok", true) })
        }.toString()

        val result = McpJsonRpc.parseResult(body, 3)

        assertEquals("true", result["ok"]?.jsonPrimitive?.content)
    }

    /** 批量响应按 id 定位本次结果。 */
    @Test
    fun `批量响应按标识定位`() {
        val body = "[" + buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("result", buildJsonObject { put("tag", "first") })
        } + "," + buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 2)
            put("result", buildJsonObject { put("tag", "second") })
        } + "]"

        val result = McpJsonRpc.parseResult(body, 2)

        assertEquals("second", result["tag"]?.jsonPrimitive?.content)
    }

    /** error 对象转换为协议失败并保留错误码。 */
    @Test
    fun `错误响应对应协议失败`() {
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 5)
            put(
                "error",
                buildJsonObject {
                    put("code", -32601)
                    put("message", "Method not found")
                },
            )
        }.toString()

        val failure = assertFailsWith<McpFailure.Protocol> { McpJsonRpc.parseResult(body, 5) }

        assertEquals(-32601, failure.rpcCode)
        assertEquals(McpFailureCode.PROTOCOL, failure.code)
    }

    /** 结构不符统一归类为响应结构不符。 */
    @Test
    fun `结构不符归类为响应结构错误`() {
        val missingResult = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 9)
        }.toString()
        assertEquals(
            McpFailureCode.INVALID_RESPONSE,
            assertFailsWith<McpFailure.InvalidResponse> { McpJsonRpc.parseResult(missingResult, 9) }.code,
        )

        assertEquals(
            McpFailureCode.INVALID_RESPONSE,
            assertFailsWith<McpFailure.InvalidResponse> { McpJsonRpc.parseResult("不是 JSON", 9) }.code,
        )

        val mismatchedId = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 10)
            put("result", buildJsonObject { })
        }.toString()
        assertFailsWith<McpFailure.InvalidResponse> { McpJsonRpc.parseResult(mismatchedId, 11) }

        val wrongVersion = buildJsonObject {
            put("jsonrpc", "1.0")
            put("id", 12)
            put("result", buildJsonObject { })
        }.toString()
        assertFailsWith<McpFailure.InvalidResponse> { McpJsonRpc.parseResult(wrongVersion, 12) }
    }
}
