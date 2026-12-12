package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * JSON-RPC 2.0 报文构造与响应解析。
 *
 * 只处理 MCP 用到的字段形态：请求固定携带 `jsonrpc`、`id`、`method`、`params`；通知不带 `id`；
 * 响应在 `result` 与 `error` 之间二选一。解析阶段完成三件事：定位本次请求对应的响应（支持批量数组）、
 * 把 `error` 对象转换为 [McpFailure.Protocol]、把结构不符的响应当场判为
 * [McpFailure.InvalidResponse]，使上层只需处理成功结果。
 *
 * @author Joker.X
 */
internal object McpJsonRpc {

    /** JSON-RPC 版本号。 */
    const val VERSION = "2.0"

    /** 报文编解码器，容忍服务端新增字段与宽松格式。 */
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    /**
     * 构造请求报文。
     *
     * @param id 请求标识
     * @param method 方法名
     * @param params 参数对象，null 表示不带参数
     * @return JSON 文本
     * @author Joker.X
     */
    fun request(id: Long, method: String, params: JsonObject?): String =
        buildJsonObject {
            put("jsonrpc", VERSION)
            put("id", id)
            put("method", method)
            if (params != null) put("params", params)
        }.toString()

    /**
     * 构造通知报文。
     *
     * @param method 方法名
     * @param params 参数对象，null 表示不带参数
     * @return JSON 文本
     * @author Joker.X
     */
    fun notification(method: String, params: JsonObject?): String =
        buildJsonObject {
            put("jsonrpc", VERSION)
            put("method", method)
            if (params != null) put("params", params)
        }.toString()

    /**
     * 解析响应正文并返回 result 对象。
     *
     * @param body 响应正文，可能是单个对象或批量数组
     * @param expectedId 本次请求标识
     * @return 对应响应中的 result 对象
     * @throws McpFailure.InvalidResponse 正文不是合法 JSON-RPC 响应时
     * @throws McpFailure.Protocol 响应携带 error 对象时
     * @author Joker.X
     */
    fun parseResult(body: String, expectedId: Long): JsonObject {
        val response = locateResponse(body, expectedId)
        errorOf(response)?.let { error ->
            throw McpFailure.Protocol(
                rpcCode = error.rpcCode,
                rpcMessage = error.message,
            )
        }
        val result = response["result"]
            ?: throw McpFailure.InvalidResponse("响应缺少 result")
        return result as? JsonObject
            ?: throw McpFailure.InvalidResponse("result 不是 JSON 对象")
    }

    /**
     * 定位本次请求对应的响应对象。
     *
     * @param body 响应正文
     * @param expectedId 本次请求标识
     * @return 响应对象
     * @throws McpFailure.InvalidResponse 无法定位匹配响应时
     * @author Joker.X
     */
    private fun locateResponse(body: String, expectedId: Long): JsonObject {
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: throw McpFailure.InvalidResponse("响应不是合法 JSON")
        val candidates = when (element) {
            is JsonObject -> listOf(element)
            is JsonArray -> element.filterIsInstance<JsonObject>()
            else -> emptyList()
        }
        if (candidates.isEmpty()) throw McpFailure.InvalidResponse("响应不是 JSON 对象")
        // 批量响应按 id 过滤；单个响应允许省略 id 之外的校验宽松处理。
        val matched = candidates.firstOrNull { candidate -> idOf(candidate) == expectedId }
            ?: throw McpFailure.InvalidResponse("响应 id 与请求不匹配")
        val version = (matched["jsonrpc"] as? JsonPrimitive)?.content
        if (version != null && version != VERSION) {
            throw McpFailure.InvalidResponse("jsonrpc 版本不是 " + VERSION)
        }
        return matched
    }

    /**
     * 读取响应中的请求标识。
     *
     * @param response 响应对象
     * @return 请求标识，缺失或非数字时为 null
     * @author Joker.X
     */
    private fun idOf(response: JsonObject): Long? =
        (response["id"] as? JsonPrimitive)?.content?.toLongOrNull()

    /**
     * 读取响应中的错误对象。
     *
     * @param response 响应对象
     * @return 错误码与说明，没有错误时为 null
     * @author Joker.X
     */
    fun errorOf(response: JsonObject): RpcError? {
        val error = response["error"] as? JsonObject ?: return null
        val code = (error["code"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        val message = (error["message"] as? JsonPrimitive)?.content.orEmpty()
        return RpcError(code, message)
    }

    /**
     * JSON-RPC 错误对象。
     *
     * @param rpcCode 错误码
     * @param message 错误说明
     * @author Joker.X
     */
    data class RpcError(
        val rpcCode: Int,
        val message: String,
    )

    /**
     * 构造带游标的分页参数。
     *
     * @param cursor 分页游标，null 表示首页
     * @return 参数对象
     * @author Joker.X
     */
    fun cursorParams(cursor: String?): JsonObject = buildJsonObject {
        if (!cursor.isNullOrBlank()) put("cursor", cursor)
    }

    /**
     * 构造工具调用参数。
     *
     * @param name 远端工具名
     * @param arguments 参数对象
     * @return 参数对象
     * @author Joker.X
     */
    fun toolCallParams(name: String, arguments: JsonObject): JsonObject = buildJsonObject {
        put("name", name)
        put("arguments", arguments)
    }

    /**
     * 构造初始化参数。
     *
     * @param protocolVersion 客户端首选协议版本
     * @param clientName 客户端名称
     * @param clientVersion 客户端版本
     * @return 参数对象
     * @author Joker.X
     */
    fun initializeParams(
        protocolVersion: String,
        clientName: String,
        clientVersion: String,
    ): JsonObject = buildJsonObject {
        put("protocolVersion", protocolVersion)
        // 客户端不声明根目录、采样等能力，只需工具调用。
        put("capabilities", buildJsonObject { })
        put(
            "clientInfo",
            buildJsonObject {
                put("name", clientName)
                put("version", clientVersion)
            },
        )
    }

    /**
     * 读取字符串字段。
     *
     * @param source 源对象
     * @param key 字段名
     * @return 字段文本，缺失或非字符串时为空字符串
     * @author Joker.X
     */
    fun stringOf(source: JsonObject, key: String): String =
        (source[key] as? JsonPrimitive)?.content.orEmpty()

    /**
     * 判断参数是否为对象形态的 JSON Schema。
     *
     * @param element 待判断元素
     * @return 是对象时为 true
     * @author Joker.X
     */
    fun asObjectOrNull(element: JsonElement?): JsonObject? = element as? JsonObject

    /**
     * 构造空参数对象。
     *
     * @return 空 JSON 对象
     * @author Joker.X
     */
    fun emptyParams(): JsonObject = buildJsonObject { }
}
