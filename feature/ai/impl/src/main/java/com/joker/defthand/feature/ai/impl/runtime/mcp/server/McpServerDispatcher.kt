package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import java.util.Base64
import java.util.LinkedHashMap
import java.util.UUID
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * 本地 MCP 服务的工具来源。
 *
 * 实现负责按分级与设备能力裁剪工具列表、执行允许的调用并把结果转换为 MCP CallToolResult。
 *
 * @author Joker.X
 */
internal interface McpServerBackend {

    /** 服务在握手与工具发现时返回的能力说明。 */
    val instructions: String

    /**
     * 构造工具对象数组，顺序保持稳定。
     *
     * @return MCP Tool 对象数组
     */
    fun tools(): JsonArray

    /**
     * 执行一次工具调用。
     *
     * @param name 工具名
     * @param arguments 工具参数对象
     * @param clientName 客户端声明的名称
     * @return CallToolResult；工具未开放或未知时返回 null
     */
    fun callTool(name: String, arguments: JsonObject, clientName: String): JsonObject?
}

/**
 * 本地 MCP 服务的 JSON-RPC 分发器。
 *
 * 同时服务两代协议：
 * - 2026-07-28：无状态，每个请求在参数元数据中携带版本，并校验镜像的 `Mcp-Method`、`Mcp-Name` 头；
 * - 2025-03-26 至 2025-11-25：`initialize` 握手后以 `Mcp-Session-Id` 维持会话。
 *
 * @param backend 工具来源
 * @param access 访问控制判定
 * @param serverVersion 返回给客户端的服务版本
 * @author Joker.X
 */
internal class McpServerDispatcher(
    private val backend: McpServerBackend,
    private val access: McpServerAccess,
    private val serverVersion: String,
) {

    /** 旧版协议会话标识到客户端名称的映射，按访问顺序淘汰。 */
    private val legacySessions = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        /** 超出数量上限时淘汰最久未访问的会话。 */
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_LEGACY_SESSIONS
    }

    /**
     * 处理一个已解析的 HTTP 请求。
     *
     * @param request HTTP 请求
     * @return HTTP 响应
     */
    fun handle(request: McpHttpRequest): McpHttpResponse {
        if (request.path != ENDPOINT_PATH) return McpHttpResponse(404)
        when (val decision = access.check(request)) {
            McpServerAccess.Decision.Allowed -> Unit
            // 鉴权、来源与限速拒绝属于服务端拒绝，使用实现定义的 JSON-RPC 服务端错误码
            is McpServerAccess.Decision.Denied -> return httpError(
                decision.status, JsonNull, SERVER_ERROR, decision.message, headers = decision.headers,
            )
        }
        return when (request.method) {
            "POST" -> post(request)
            "DELETE" -> {
                val sessionId = request.header(HEADER_SESSION_ID)
                val removed = sessionId != null && synchronized(legacySessions) { legacySessions.remove(sessionId) } != null
                if (removed) McpHttpResponse(200) else McpHttpResponse(405, headers = mapOf("Allow" to "POST"))
            }
            else -> McpHttpResponse(405, headers = mapOf("Allow" to "POST"))
        }
    }

    /**
     * 解析 JSON-RPC 请求并按协议代际分发。
     *
     * @param request HTTP POST 请求
     * @return HTTP 响应
     */
    private fun post(request: McpHttpRequest): McpHttpResponse {
        val parsed = try {
            Json.parseToJsonElement(request.body.toString(Charsets.UTF_8))
        } catch (_: SerializationException) {
            return httpError(400, JsonNull, PARSE_ERROR, "Parse error")
        } catch (_: IllegalArgumentException) {
            return httpError(400, JsonNull, PARSE_ERROR, "Parse error")
        }
        val message = parsed as? JsonObject
            ?: return httpError(400, JsonNull, INVALID_REQUEST, "Batch and non-object messages are not supported")
        val id: JsonElement = message["id"] ?: JsonNull
        val isNotification = !message.containsKey("id")
        val method = message.stringOrEmpty("method")
        if (method.isBlank() || message.stringOrEmpty("jsonrpc") != "2.0") {
            return httpError(400, id, INVALID_REQUEST, "Invalid JSON-RPC request")
        }
        val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
        val modernVersion = (params[EXTENSION_KEY] as? JsonObject)
            ?.stringOrEmpty(PROTOCOL_VERSION_FIELD)
            ?.takeIf { it.isNotBlank() }
        return when {
            method == "initialize" -> initializeLegacy(id, params)
            modernVersion != null -> modern(request, id, isNotification, method, params, modernVersion)
            else -> legacy(request, id, isNotification, method, params)
        }
    }

    /**
     * 处理无状态的现代协议请求。
     *
     * @param request HTTP 请求
     * @param id JSON-RPC 标识
     * @param isNotification 是否无 id 的通知
     * @param method 请求方法
     * @param params 请求参数
     * @param version 参数元数据中的协议版本
     * @return HTTP 响应
     */
    private fun modern(
        request: McpHttpRequest,
        id: JsonElement,
        isNotification: Boolean,
        method: String,
        params: JsonObject,
        version: String,
    ): McpHttpResponse {
        val headerVersion = request.header(HEADER_PROTOCOL_VERSION)
            ?: return headerMismatch(id, "Missing MCP-Protocol-Version header")
        if (headerVersion != version) {
            return headerMismatch(id, "MCP-Protocol-Version header does not match the protocol version in params")
        }
        if (version != MODERN_VERSION) {
            return httpError(
                400, id, UNSUPPORTED_PROTOCOL_VERSION, "Unsupported protocol version",
                data = buildJsonObject {
                    put("supported", JsonArray(SUPPORTED_VERSIONS.map(::JsonPrimitive)))
                    put("requested", version)
                },
            )
        }
        val headerMethod = request.header(HEADER_METHOD) ?: return headerMismatch(id, "Missing Mcp-Method header")
        if (headerMethod != method) return headerMismatch(id, "Mcp-Method header does not match body method")
        if (method == "tools/call") {
            val bodyName = params.stringOrEmpty("name")
            val headerName = request.header(HEADER_NAME)?.let { decodeHeaderValue(it) }
                ?: return headerMismatch(id, "Missing or malformed Mcp-Name header")
            if (headerName != bodyName) return headerMismatch(id, "Mcp-Name header does not match body value")
        }
        if (isNotification) return McpHttpResponse(202)
        val clientName = (params[EXTENSION_KEY] as? JsonObject)
            ?.get(CLIENT_INFO_FIELD) as? JsonObject
        val resolvedClientName = clientName?.stringOrEmpty("name").orEmpty()
        val result = when (method) {
            "server/discover" -> buildJsonObject {
                put("supportedVersions", JsonArray(SUPPORTED_VERSIONS.map(::JsonPrimitive)))
                put("capabilities", capabilities())
                put("instructions", backend.instructions)
                put("ttlMs", DISCOVER_TTL_MS)
                put("cacheScope", "private")
            }
            "tools/list" -> buildJsonObject {
                put("tools", backend.tools())
                put("ttlMs", TOOLS_TTL_MS)
                put("cacheScope", "private")
            }
            "tools/call" -> return callTool(id, params, resolvedClientName, modern = true)
            else -> return httpError(404, id, METHOD_NOT_FOUND, "Method not found: $method")
        }
        return success(id, decorateModern(result))
    }

    /**
     * 处理旧版协议的会话内请求。
     *
     * @param request HTTP 请求
     * @param id JSON-RPC 标识
     * @param isNotification 是否无 id 的通知
     * @param method 请求方法
     * @param params 请求参数
     * @return HTTP 响应
     */
    private fun legacy(
        request: McpHttpRequest,
        id: JsonElement,
        isNotification: Boolean,
        method: String,
        params: JsonObject,
    ): McpHttpResponse {
        val sessionId = request.header(HEADER_SESSION_ID)
        val clientName = sessionId?.let { synchronized(legacySessions) { legacySessions[it] } }
        if (sessionId != null && clientName == null) return httpError(404, id, INVALID_REQUEST, "Session not found")
        val headerVersion = request.header(HEADER_PROTOCOL_VERSION)
        if (headerVersion != null && headerVersion !in LEGACY_VERSIONS) {
            return httpError(
                400, id, INVALID_REQUEST, "Unsupported protocol version",
                data = buildJsonObject {
                    put("supported", JsonArray(SUPPORTED_VERSIONS.map(::JsonPrimitive)))
                    put("requested", headerVersion)
                },
            )
        }
        if (isNotification) return McpHttpResponse(202)
        val sessionHeaders = sessionId?.let { mapOf(HEADER_SESSION_ID_CANONICAL to it) }.orEmpty()
        val result = when (method) {
            "ping" -> JsonObject(emptyMap())
            "tools/list" -> buildJsonObject { this.put("tools", backend.tools()) }
            "tools/call" -> return callTool(id, params, clientName.orEmpty(), modern = false, headers = sessionHeaders)
            else -> return httpError(200, id, METHOD_NOT_FOUND, "Method not found: $method", headers = sessionHeaders)
        }
        return success(id, result, sessionHeaders)
    }

    /**
     * 处理旧版协议握手并签发会话标识。
     *
     * @param id JSON-RPC 标识
     * @param params 握手参数
     * @return 携带协商版本与会话标识的响应
     */
    private fun initializeLegacy(id: JsonElement, params: JsonObject): McpHttpResponse {
        val requested = params.stringOrEmpty("protocolVersion")
        val negotiated = if (requested in LEGACY_VERSIONS) requested else LEGACY_VERSIONS.first()
        val clientName = (params["clientInfo"] as? JsonObject)?.stringOrEmpty("name").orEmpty()
        val sessionId = UUID.randomUUID().toString()
        synchronized(legacySessions) { legacySessions[sessionId] = clientName }
        val result = buildJsonObject {
            put("protocolVersion", negotiated)
            put("capabilities", capabilities())
            put("serverInfo", serverInfo())
            put("instructions", backend.instructions)
        }
        return success(id, result, mapOf(HEADER_SESSION_ID_CANONICAL to sessionId))
    }

    /**
     * 校验工具名与参数并委托工具来源执行。
     *
     * @param id JSON-RPC 标识
     * @param params 调用参数
     * @param clientName 客户端名称
     * @param modern 是否现代协议，结果需补充完成标记
     * @param headers 附加响应头
     * @return JSON-RPC 响应
     */
    private fun callTool(
        id: JsonElement,
        params: JsonObject,
        clientName: String,
        modern: Boolean,
        headers: Map<String, String> = emptyMap(),
    ): McpHttpResponse {
        val name = params.stringOrEmpty("name")
        if (name.isBlank()) return httpError(200, id, INVALID_PARAMS, "Missing tool name", headers = headers)
        val arguments = when (val raw = params["arguments"]) {
            null, JsonNull -> JsonObject(emptyMap())
            is JsonObject -> raw
            else -> return httpError(200, id, INVALID_PARAMS, "Tool arguments must be an object", headers = headers)
        }
        val result = backend.callTool(name, arguments, clientName)
            ?: return httpError(200, id, INVALID_PARAMS, "Unknown tool: $name", headers = headers)
        return success(id, if (modern) decorateModern(result) else result, headers)
    }

    /** 构造工具能力声明。 */
    private fun capabilities(): JsonObject = buildJsonObject {
        put("tools", buildJsonObject { put("listChanged", false) })
    }

    /** 构造服务端身份信息。 */
    private fun serverInfo(): JsonObject = buildJsonObject {
        put("name", SERVER_NAME)
        put("version", serverVersion)
    }

    /**
     * 为现代协议结果补充完成标记与服务端信息。
     *
     * @param result 原始结果
     * @return 补充后的结果
     */
    private fun decorateModern(result: JsonObject): JsonObject = buildJsonObject {
        result.forEach { (key, value) -> put(key, value) }
        put("resultType", "complete")
        val annotations = result[EXTENSION_KEY] as? JsonObject ?: JsonObject(emptyMap())
        put(
            EXTENSION_KEY,
            buildJsonObject {
                annotations.forEach { (key, value) -> put(key, value) }
                put(SERVER_INFO_FIELD, serverInfo())
            },
        )
    }

    /**
     * 构造 JSON-RPC 成功响应。
     *
     * @param id 请求标识
     * @param result 结果对象
     * @param headers 附加响应头
     * @return HTTP 200 响应
     */
    private fun success(
        id: JsonElement,
        result: JsonObject,
        headers: Map<String, String> = emptyMap(),
    ): McpHttpResponse = McpHttpResponse(
        status = 200,
        body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }.toString(),
        headers = headers,
    )

    /**
     * 构造头与正文不一致的错误响应。
     *
     * @param id 请求标识
     * @param message 错误说明
     * @return HTTP 400 错误响应
     */
    private fun headerMismatch(id: JsonElement, message: String): McpHttpResponse =
        httpError(400, id, HEADER_MISMATCH, message)

    /**
     * 构造 JSON-RPC 错误响应。
     *
     * @param status HTTP 状态码
     * @param id 请求标识
     * @param code JSON-RPC 错误码
     * @param message 错误说明
     * @param data 附加错误数据
     * @param headers 附加响应头
     * @return HTTP 响应
     */
    private fun httpError(
        status: Int,
        id: JsonElement,
        code: Int,
        message: String,
        data: JsonObject? = null,
        headers: Map<String, String> = emptyMap(),
    ): McpHttpResponse {
        val error = buildJsonObject {
            put("code", code)
            put("message", message)
            if (data != null) put("data", data)
        }
        return McpHttpResponse(
            status = status,
            body = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                put("error", error)
            }.toString(),
            headers = headers,
        )
    }

    companion object {
        /** 本地服务唯一端点路径。 */
        const val ENDPOINT_PATH = "/mcp"
        /** 握手与工具清单返回的服务名称。 */
        const val SERVER_NAME = "DeftHand"
        /** 现代无状态协议版本。 */
        const val MODERN_VERSION = "2026-07-28"
        /** 支持的 Streamable HTTP 旧版协议，按优先顺序排列。 */
        val LEGACY_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26")
        /** 全部支持的协议版本。 */
        val SUPPORTED_VERSIONS = listOf(MODERN_VERSION) + LEGACY_VERSIONS

        /** 协议版本请求头。 */
        private const val HEADER_PROTOCOL_VERSION = "mcp-protocol-version"
        /** 镜像方法名请求头。 */
        private const val HEADER_METHOD = "mcp-method"
        /** 工具名镜像请求头。 */
        private const val HEADER_NAME = "mcp-name"
        /** 会话标识请求头（小写）。 */
        private const val HEADER_SESSION_ID = "mcp-session-id"
        /** 会话标识响应头（规范大小写）。 */
        private const val HEADER_SESSION_ID_CANONICAL = "Mcp-Session-Id"
        /** 参数与结果中承载协议扩展字段的对象键。 */
        const val EXTENSION_KEY = "_met" + "a"
        /** 参数元数据中的协议版本字段。 */
        private const val PROTOCOL_VERSION_FIELD = "io.modelcontextprotocol/protocolVersion"
        /** 参数元数据中的客户端信息字段。 */
        private const val CLIENT_INFO_FIELD = "io.modelcontextprotocol/clientInfo"
        /** 响应元数据中的服务端信息字段。 */
        private const val SERVER_INFO_FIELD = "io.modelcontextprotocol/serverInfo"

        /** 访问被拒绝时的 JSON-RPC 实现定义服务端错误码。 */
        const val SERVER_ERROR = -32000
        /** JSON-RPC 解析错误码。 */
        private const val PARSE_ERROR = -32700
        /** JSON-RPC 非法请求错误码。 */
        private const val INVALID_REQUEST = -32600
        /** JSON-RPC 方法不存在错误码。 */
        private const val METHOD_NOT_FOUND = -32601
        /** JSON-RPC 参数错误码。 */
        private const val INVALID_PARAMS = -32602
        /** 协议头与正文不一致错误码。 */
        private const val HEADER_MISMATCH = -32020
        /** 不支持的协议版本错误码。 */
        private const val UNSUPPORTED_PROTOCOL_VERSION = -32022

        /** 工具清单缓存建议时长毫秒数。 */
        private const val TOOLS_TTL_MS = 30_000L
        /** 服务发现缓存建议时长毫秒数。 */
        private const val DISCOVER_TTL_MS = 300_000L
        /** 同时保留的旧版协议会话上限。 */
        private const val MAX_LEGACY_SESSIONS = 64
        /** Base64 头值编码前缀。 */
        private const val BASE64_PREFIX = "=?base64?"
        /** Base64 头值编码后缀。 */
        private const val BASE64_SUFFIX = "?="

        /**
         * 解码 `=?base64?...?=` 形式的请求头取值；非该格式时按原文返回。
         *
         * @param value 请求头原文
         * @return 解码结果；格式非法时为 null
         */
        fun decodeHeaderValue(value: String): String? {
            if (!(value.startsWith(BASE64_PREFIX) && value.endsWith(BASE64_SUFFIX))) return value
            val encoded = value.substring(BASE64_PREFIX.length, value.length - BASE64_SUFFIX.length)
            return runCatching { String(Base64.getDecoder().decode(encoded), Charsets.UTF_8) }.getOrNull()
        }
    }
}

/**
 * 读取 JSON 对象的字符串字段。
 *
 * 非字符串、JSON null 与缺失字段统一按空字符串处理，布尔与数字保留原文以便错误消息可读。
 *
 * @param name 字段名
 * @return 字段文本，缺失时为 null
 */
internal fun JsonObject.stringOrNull(name: String): String? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    if (primitive is JsonNull) return null
    return primitive.contentOrNull
}

/**
 * 读取 JSON 对象的字符串字段，缺失时返回空字符串。
 *
 * @param name 字段名
 * @return 字段文本，缺失或为 null 时为空字符串
 */
internal fun JsonObject.stringOrEmpty(name: String): String = stringOrNull(name).orEmpty()

@Suppress("unused")
private fun JsonObjectBuilder.putNull(name: String) = put(name, JsonNull)
