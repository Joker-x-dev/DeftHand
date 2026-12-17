package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.execute

/**
 * MCP 传输层测试替身。
 *
 * 记录每次请求并按测试提供的处理函数返回响应，使协议层测试不发起真实网络请求。
 *
 * @param handler 请求处理函数
 * @author Joker.X
 */
internal class McpFakeTransport(
    private val handler: (McpHttpRequest) -> McpHttpResponse,
) : McpHttpTransport {

    /** 已收到的请求，按发送顺序排列。 */
    val requests = mutableListOf<McpHttpRequest>()

    override suspend fun execute(request: McpHttpRequest): McpHttpResponse {
        requests.add(request)
        return handler(request)
    }
}

/**
 * 构造 JSON-RPC 成功响应。
 *
 * @param id 请求标识
 * @param result result 对象
 * @param headers 附加响应头
 * @return 传输层响应
 * @author Joker.X
 */
internal fun rpcResult(
    id: Long,
    result: JsonObject,
    headers: Map<String, String> = emptyMap(),
): McpHttpResponse = McpHttpResponse(
    statusCode = 200,
    headers = headers,
    body = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }.toString(),
)

/**
 * 构造 JSON-RPC 错误响应。
 *
 * @param id 请求标识
 * @param code 错误码
 * @param message 错误说明
 * @return 传输层响应
 * @author Joker.X
 */
internal fun rpcError(id: Long, code: Int, message: String): McpHttpResponse = McpHttpResponse(
    statusCode = 200,
    body = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put(
            "error",
            buildJsonObject {
                put("code", code)
                put("message", message)
            },
        )
    }.toString(),
)

/**
 * 构造初始化结果。
 *
 * @param protocolVersion 协议版本
 * @param toolsSupported 是否声明工具能力
 * @return result 对象
 * @author Joker.X
 */
internal fun initializeResult(
    protocolVersion: String = "2025-03-26",
    toolsSupported: Boolean = true,
    serverName: String = "test-server",
): JsonObject = buildJsonObject {
    put("protocolVersion", protocolVersion)
    put(
        "serverInfo",
        buildJsonObject {
            put("name", serverName)
            put("version", "1.2.3")
        },
    )
    put(
        "capabilities",
        buildJsonObject {
            if (toolsSupported) {
                put("tools", buildJsonObject { put("listChanged", true) })
            }
        },
    )
}

/**
 * 构造工具清单结果。
 *
 * @param tools 工具声明
 * @param nextCursor 下一页游标
 * @return result 对象
 * @author Joker.X
 */
internal fun toolListResult(
    tools: List<JsonObject> = emptyList(),
    nextCursor: String? = null,
    resultType: String? = null,
    ttlMs: Long? = null,
): JsonObject = buildJsonObject {
    put("tools", kotlinx.serialization.json.buildJsonArray { tools.forEach { add(it) } })
    if (nextCursor != null) put("nextCursor", nextCursor)
    if (resultType != null) put("resultType", resultType)
    if (ttlMs != null) put("ttlMs", ttlMs)
}
/**
 * 读取请求正文 JSON。
 *
 * @param request 传输层请求
 * @return 请求正文对象
 * @author Joker.X
 */
internal fun requestBody(request: McpHttpRequest): JsonObject =
    McpJsonRpc.json.parseToJsonElement(request.body.orEmpty()).jsonObject

/**
 * 读取请求的 JSON-RPC 方法名。
 *
 * @param request 传输层请求
 * @return 方法名，通知与请求都适用
 * @author Joker.X
 */
internal fun requestMethod(request: McpHttpRequest): String =
    requestBody(request)["method"]?.jsonPrimitive?.content.orEmpty()

/**
 * 读取请求标识。
 *
 * @param request 传输层请求
 * @return 请求标识，通知返回 0
 * @author Joker.X
 */
internal fun requestId(request: McpHttpRequest): Long =
    (requestBody(request)["id"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
/**
 * 构造测试用服务器配置。
 *
 * @param url 端点地址
 * @return 携带 Bearer 认证与自定义请求头的配置
 * @author Joker.X
 */
internal fun testServerConfig(
    url: String = "https://mcp.example.com/mcp",
    protocolMode: String = com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode.AUTO,
    authorizationType: String = com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType.BEARER,
): McpServerConfig =
    McpServerConfig(
        id = "server-1",
        name = "Weather",
        url = url,
        protocolMode = protocolMode,
        authorizationType = authorizationType,
        customHeaders = listOf(ProviderCustomHeader("X-Tenant", "acme")),
    )

/**
 * 构造按 JSON-RPC 方法分派的假传输。
 *
 * @param handler 方法名与原始请求的处理函数
 * @return 记录请求的假传输
 * @author Joker.X
 */
internal fun methodTransport(
    handler: (method: String, request: McpHttpRequest) -> McpHttpResponse,
): McpFakeTransport = McpFakeTransport { request -> handler(requestMethod(request), request) }

/**
 * 构造远端工具声明。
 *
 * @param name 工具名
 * @return 工具声明 JSON
 * @author Joker.X
 */
internal fun testRemoteTool(name: String): JsonObject = buildJsonObject {
    put("name", name)
    put("description", "工具说明")
    put(
        "inputSchema",
        buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject { })
        },
    )
}
/**
 * 构造文本内容成功结果。
 *
 * @param text 文本内容
 * @return result 对象
 * @author Joker.X
 */
internal fun toolContentResult(text: String): JsonObject = buildJsonObject {
    put(
        "content",
        kotlinx.serialization.json.buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "text")
                    put("text", text)
                },
            )
        },
    )
}

/**
 * 构造失败内容结果。
 *
 * @param text 错误文本
 * @return result 对象
 * @author Joker.X
 */
internal fun toolErrorResult(text: String): JsonObject = buildJsonObject {
    put("isError", true)
    put(
        "content",
        kotlinx.serialization.json.buildJsonArray {
            add(
                buildJsonObject {
                    put("type", "text")
                    put("text", text)
                },
            )
        },
    )
}
