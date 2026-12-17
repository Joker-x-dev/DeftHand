package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 基于 HTTP 的 MCP 客户端。
 *
 * 支持现代无状态协议与旧版会话协议：现代协议通过 params._meta 与 MCP-Protocol-Version、Mcp-Method、
 * Mcp-Name 请求头通信，旧协议通过 initialize / notifications/initialized 握手并使用 Mcp-Session-Id。
 * 自动模式下现代协议不被兼容时回落到旧协议；旧协议会话 404 时重新初始化一次并重试。
 *
 * 工具发现遵循游标分页、单服务器工具数、页数与目录字符预算上限，并返回现代协议的最小 TTL 与截断原因。
 * 现代协议调用时会依据工具 inputSchema 的 x-mcp-header 注解，把可安全映射的参数提取到 Mcp-Param-* 请求头。
 * OAuth 认证收到 401 时通过 [onUnauthorizedRefresh] 单次刷新令牌并重试一次。
 *
 * @param server 服务器配置
 * @param transport 传输层实现
 * @param bearerToken 初始访问令牌或 Bearer 令牌
 * @param onUnauthorizedRefresh 收到 401 时的令牌刷新回调
 * @author Joker.X
 */
internal class McpHttpClient(
    private val server: McpServerConfig,
    private val transport: McpHttpTransport,
    bearerToken: String? = null,
    private val onUnauthorizedRefresh: (suspend (rejectedToken: String) -> String?)? = null,
) {

    /** 请求标识序列。 */
    private val requestIds = AtomicLong(1)

    /** 串行化同一客户端内的请求。 */
    private val requestMutex = Mutex()

    /** 当前访问令牌。 */
    @Volatile
    private var currentToken: String? = bearerToken

    /** 协商后的协议版本。 */
    @Volatile
    private var negotiatedVersion: String? = null

    /** 旧协议会话标识。 */
    @Volatile
    private var legacySessionId: String? = null

    /** 旧协议初始化响应的服务端名称。 */
    @Volatile
    private var lastServerName: String = ""

    /** 客户端是否已关闭。 */
    @Volatile
    private var closed: Boolean = false

    /** 工具参数请求头绑定缓存。 */
    private val toolHeadersByName = mutableMapOf<String, McpToolHeaders>()

    /** 端点地址，构造时校验一次。 */
    private val endpoint: String = server.url.trim().takeIf { McpServerConfig.isValidHttpEndpoint(it) }
        ?: throw McpFailure.InvalidEndpoint()

    /**
     * 发现远端工具并返回协商结果。
     *
     * @return 发现结果，包含协议版本、工具、缓存 TTL 与截断原因
     * @author Joker.X
     */
    suspend fun discoverTools(): McpDiscovery {
        return when (server.protocolMode) {
            McpProtocolMode.LEGACY -> discoverLegacy()
            McpProtocolMode.LATEST -> discoverLatest()
            else -> try {
                discoverLatest()
            } catch (failure: McpProtocolCompatibilityException) {
                discoverLegacy()
            }
        }
    }

    /**
     * 拉取全部远端工具声明。
     *
     * @return 工具清单，含截断原因
     * @author Joker.X
     */
    suspend fun listTools(): McpToolList {
        val discovery = discoverTools()
        return McpToolList(discovery.tools, discovery.truncation, discovery.cacheTtlMs)
    }

    /**
     * 执行一次旧协议初始化握手。
     *
     * 已握手且会话存在时直接返回协商结果；服务端返回不支持的版本时抛出 [McpFailure.UnsupportedProtocol]。
     *
     * @return 初始化协商结果
     * @author Joker.X
     */
    suspend fun initialize(): McpInitializeResult {
        negotiatedVersion?.takeIf { it in McpProtocol.SUPPORTED_LEGACY_VERSIONS && legacySessionId != null }?.let { version ->
            return McpInitializeResult(protocolVersion = version)
        }
        return performInitialize()
    }

    /**
     * 执行一次远端工具调用。
     *
     * @param tool 远端工具定义，用于名称与参数请求头映射
     * @param arguments 工具参数对象
     * @return 工具调用结果，包含结果文本与图片附件
     * @author Joker.X
     */
    suspend fun callTool(tool: McpToolDefinition, arguments: JsonObject): McpToolCallResult {
        val version = negotiatedVersion ?: when (val hint = server.lastProtocolVersion ?: server.protocolMode) {
            in McpProtocol.SUPPORTED_LEGACY_VERSIONS -> initialize().protocolVersion
            else -> McpProtocol.LATEST.also { negotiatedVersion = it }
        }
        val parameterHeaders = if (version == McpProtocol.LATEST) {
            toolHeadersByName.getOrPut(tool.name) {
                McpToolHeaders.fromSchema(
                    runCatching { McpJsonRpc.json.parseToJsonElement(tool.inputSchemaJson) as? JsonObject }.getOrNull()
                        ?: JsonObject(emptyMap()),
                )
            }.extract(arguments)
        } else {
            emptyMap()
        }
        suspend fun invoke(sessionId: String?): JsonObject {
            val response = request(
                method = McpProtocol.METHOD_TOOL_CALL,
                params = buildJsonObject {
                    put("name", tool.name)
                    put("arguments", arguments)
                },
                protocolVersion = version,
                sessionId = sessionId,
                name = tool.name,
                additionalHeaders = parameterHeaders,
            )
            val json = response.json ?: throw McpFailure.InvalidResponse("MCP 工具返回为空")
            return unwrapResult(json)
        }
        val result = if (version in McpProtocol.SUPPORTED_LEGACY_VERSIONS) {
            withLegacySessionRetry { sessionId -> invoke(sessionId) }
        } else {
            invoke(null)
        }
        return McpToolResultFormatter.format(result, modernProtocol = version == McpProtocol.LATEST)
    }

    /**
     * 按远端工具名调用工具。
     *
     * @param name 远端工具名
     * @param arguments 工具参数对象
     * @return 工具调用结果
     * @author Joker.X
     */
    suspend fun callTool(name: String, arguments: JsonObject): McpToolCallResult =
        callTool(McpToolDefinition(name = name), arguments)

    /**
     * 关闭客户端并尽力释放旧协议会话。
     *
     * 会话释放失败不影响本地状态，残留会话由服务端按自身超时回收。
     *
     * @author Joker.X
     */
    suspend fun close() {
        if (closed) return
        closed = true
        val sessionId = legacySessionId ?: return
        val protocolVersion = negotiatedVersion ?: return
        if (protocolVersion !in McpProtocol.SUPPORTED_LEGACY_VERSIONS) return
        legacySessionId = null
        val headers = linkedMapOf<String, String>()
        applyCustomHeaders(headers)
        headers[McpProtocol.HEADER_PROTOCOL_VERSION] = protocolVersion
        headers[McpProtocol.HEADER_SESSION_ID] = sessionId
        currentToken?.trim()?.takeIf(String::isNotBlank)?.let { headers["Authorization"] = "Bearer $it" }
        runCatching {
            transport.execute(McpHttpRequest(url = endpoint, headers = headers, method = "DELETE"))
        }
    }

    /**
     * 现代协议发现：直接以无状态 tools/list 拉取工具目录。
     *
     * @return 发现结果
     * @author Joker.X
     */
    private suspend fun discoverLatest(): McpDiscovery {
        negotiatedVersion = McpProtocol.LATEST
        return try {
            val listed = listToolsInternal(McpProtocol.LATEST, sessionId = null)
            McpDiscovery(McpProtocol.LATEST, listed.tools, listed.cacheTtlMs, listed.truncation, serverName = "")
        } catch (failure: McpFailure.HttpStatus) {
            if (
                failure.statusCode in MODERN_COMPATIBILITY_STATUS &&
                failure.jsonRpcCode !in McpProtocol.MODERN_JSON_RPC_ERRORS
            ) {
                throw McpProtocolCompatibilityException(failure)
            }
            throw failure
        } catch (failure: McpFailure.Protocol) {
            if (failure.rpcCode == -32600) throw McpProtocolCompatibilityException(failure)
            throw failure
        }
    }

    /**
     * 旧协议发现：先握手，再分页拉取工具目录。
     *
     * @return 发现结果
     * @author Joker.X
     */
    private suspend fun discoverLegacy(): McpDiscovery {
        val listed = withLegacySessionRetry { sessionId ->
            listToolsInternal(requireNotNull(negotiatedVersion), sessionId)
        }
        return McpDiscovery(
            protocolVersion = requireNotNull(negotiatedVersion),
            tools = listed.tools,
            cacheTtlMs = null,
            truncation = listed.truncation,
            serverName = lastServerName,
        )
    }

    /**
     * 旧协议会话操作：404 时重新初始化一次并重试。
     *
     * @param block 使用会话标识执行的操作
     * @return 操作结果
     * @author Joker.X
     */
    private suspend fun <T> withLegacySessionRetry(block: suspend (String?) -> T): T {
        initialize()
        val sessionId = legacySessionId
        return try {
            block(sessionId)
        } catch (failure: McpFailure.HttpStatus) {
            if (sessionId == null || failure.statusCode != 404) throw failure
            legacySessionId = null
            negotiatedVersion = null
            initialize()
            block(legacySessionId)
        }
    }

    /**
     * 执行旧协议初始化并发送初始化完成通知。
     *
     * @return 初始化协商结果
     * @author Joker.X
     */
    private suspend fun performInitialize(): McpInitializeResult {
        val initialized = request(
            method = McpProtocol.METHOD_INITIALIZE,
            params = buildJsonObject {
                put("protocolVersion", McpProtocol.LEGACY)
                put("capabilities", buildJsonObject { })
                put(
                    "clientInfo",
                    buildJsonObject {
                        put("name", McpProtocol.CLIENT_NAME)
                        put("version", McpProtocol.CLIENT_VERSION)
                    },
                )
            },
            protocolVersion = McpProtocol.LEGACY,
            sessionId = null,
        )
        val initializeResult = unwrapResult(initialized.json ?: throw McpFailure.InvalidResponse("MCP initialize 返回为空"))
        val protocolVersion = initializeResult.stringOrEmpty("protocolVersion")
        if (protocolVersion !in McpProtocol.SUPPORTED_LEGACY_VERSIONS) {
            throw McpFailure.UnsupportedProtocol(protocolVersion)
        }
        val serverInfo = initializeResult["serverInfo"] as? JsonObject
        val capabilities = initializeResult["capabilities"] as? JsonObject
        // 能力缺省时按支持工具处理，显式声明缺少 tools 时才视为不支持。
        val toolsSupported = capabilities == null || capabilities.containsKey("tools")
        val accepted = synchronized(this) {
            if (closed) {
                false
            } else {
                legacySessionId = initialized.sessionId
                true
            }
        }
        if (!accepted) throw McpFailure.Closed()
        notification(
            method = McpProtocol.METHOD_INITIALIZED,
            protocolVersion = protocolVersion,
            sessionId = legacySessionId,
        )
        negotiatedVersion = protocolVersion
        lastServerName = serverInfo?.stringOrEmpty("name").orEmpty()
        return McpInitializeResult(
            protocolVersion = protocolVersion,
            serverName = lastServerName,
            serverVersion = serverInfo?.stringOrEmpty("version").orEmpty(),
            toolsSupported = toolsSupported,
        )
    }

    /**
     * 分页拉取工具目录。
     *
     * @param protocolVersion 请求使用的协议版本
     * @param sessionId 旧协议会话标识
     * @return 工具清单与最小 TTL、截断原因
     * @author Joker.X
     */
    private suspend fun listToolsInternal(protocolVersion: String, sessionId: String?): McpToolList {
        val tools = mutableListOf<McpToolDefinition>()
        val seenCursors = hashSetOf<String>()
        var cursor: String? = null
        var cacheTtlMs: Long? = null
        var catalogChars = 0
        repeat(McpProtocol.MAX_LIST_PAGES) {
            val params = buildJsonObject {
                if (cursor != null) put("cursor", cursor)
            }
            val response = request(
                method = McpProtocol.METHOD_TOOL_LIST,
                params = params,
                protocolVersion = protocolVersion,
                sessionId = sessionId,
            )
            val json = response.json ?: throw McpFailure.InvalidResponse("MCP tools/list 返回为空")
            val result = unwrapResult(json)
            if (protocolVersion == McpProtocol.LATEST) {
                // 旧服务可能忽略现代协议元数据并仍以 200 返回，此时需要改走 initialize 协商。
                val resultType = result["resultType"]
                if (resultType == null || resultType is JsonNull) {
                    throw McpProtocolCompatibilityException(IOException("MCP tools/list 返回了旧协议结果"))
                }
                if ((resultType as? JsonPrimitive)?.content != "complete") {
                    throw McpFailure.InvalidResponse("MCP tools/list 返回了不支持的结果类型")
                }
                val pageTtl = result.nullableLong("ttlMs")?.coerceAtLeast(0L) ?: 0L
                cacheTtlMs = cacheTtlMs?.let { minOf(it, pageTtl) } ?: pageTtl
            }
            val page = result["tools"] as? JsonArray ?: JsonArray(emptyList())
            for (element in page) {
                val rawTool = element as? JsonObject ?: continue
                if (tools.size >= McpProtocol.MAX_DISCOVERED_TOOLS) {
                    return McpToolList(tools, McpDiscoveryTruncation.TOOL_LIMIT, cacheTtlMs)
                }
                val parsed = parseTool(rawTool)
                val estimatedChars = estimatedToolChars(parsed)
                if (tools.isNotEmpty() && catalogChars + estimatedChars > McpProtocol.MAX_CATALOG_CHARS) {
                    return McpToolList(tools, McpDiscoveryTruncation.SIZE_LIMIT, cacheTtlMs)
                }
                tools += parsed
                catalogChars += estimatedChars
            }
            // MCP 规范要求将游标视为不透明字符串：空字符串也是合法游标，仅缺失或 null 表示结束。
            val nextCursor = if (result.containsKey("nextCursor") && result["nextCursor"] !is JsonNull) {
                (result["nextCursor"] as? JsonPrimitive)?.content
            } else {
                null
            } ?: return McpToolList(tools, cacheTtlMs = cacheTtlMs)
            if (!seenCursors.add(nextCursor)) {
                return McpToolList(tools, McpDiscoveryTruncation.CURSOR_LOOP, cacheTtlMs)
            }
            cursor = nextCursor
        }
        return McpToolList(tools, McpDiscoveryTruncation.PAGE_LIMIT, cacheTtlMs)
    }

    /**
     * 估算单个工具在目录预算中的字符占用。
     *
     * @param tool 工具定义
     * @return 估算字符数
     * @author Joker.X
     */
    private fun estimatedToolChars(tool: McpToolDefinition): Int =
        tool.name.length + tool.title.length + tool.description.length + tool.inputSchemaJson.length + 128

    /**
     * 解析单个远端工具声明。
     *
     * @param source 工具 JSON 对象
     * @return 工具定义
     * @author Joker.X
     */
    private fun parseTool(source: JsonObject): McpToolDefinition {
        val name = source.stringOrEmpty("name").trim()
        val schema = source["inputSchema"] as? JsonObject
        val annotations = source["annotations"] as? JsonObject
        return McpToolDefinition(
            name = name,
            title = source.stringOrEmpty("title").ifBlank { annotations?.stringOrEmpty("title").orEmpty() }
                .take(McpProtocol.MAX_TITLE_CHARS),
            description = source.stringOrEmpty("description").take(McpProtocol.MAX_DESCRIPTION_CHARS),
            inputSchemaJson = (schema ?: JsonObject(emptyMap())).toString(),
            readOnlyHint = annotations?.nullableBoolean("readOnlyHint"),
            destructiveHint = annotations?.nullableBoolean("destructiveHint"),
            idempotentHint = annotations?.nullableBoolean("idempotentHint"),
            openWorldHint = annotations?.nullableBoolean("openWorldHint"),
        )
    }

    /**
     * 发送一次 JSON-RPC 请求。
     *
     * @param method 方法名
     * @param params 方法参数（不含现代协议 _meta）
     * @param protocolVersion 请求协议版本
     * @param sessionId 旧协议会话标识
     * @param name 工具名，用于现代协议 Mcp-Name 请求头
     * @param additionalHeaders 附加请求头（如 x-mcp-header 参数请求头）
     * @return 响应对象与会话标识
     * @author Joker.X
     */
    private suspend fun request(
        method: String,
        params: JsonObject,
        protocolVersion: String,
        sessionId: String?,
        name: String? = null,
        additionalHeaders: Map<String, String> = emptyMap(),
    ): WireResponse = requestMutex.withLock {
        checkOpen()
        val id = requestIds.getAndIncrement()
        val decoratedParams = buildJsonObject {
            params.forEach { (key, value) -> if (key != "_meta" || protocolVersion != McpProtocol.LATEST) put(key, value) }
            if (protocolVersion == McpProtocol.LATEST) {
                val existingMeta = params["_meta"] as? JsonObject ?: JsonObject(emptyMap())
                val meta = buildJsonObject {
                    existingMeta.forEach { (key, value) -> put(key, value) }
                    put("io.modelcontextprotocol/protocolVersion", protocolVersion)
                    put(
                        "io.modelcontextprotocol/clientInfo",
                        buildJsonObject {
                            put("name", McpProtocol.CLIENT_NAME)
                            put("version", McpProtocol.CLIENT_VERSION)
                        },
                    )
                    put("io.modelcontextprotocol/clientCapabilities", buildJsonObject { })
                }
                put("_meta", meta)
            }
        }
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", decoratedParams)
        }.toString()
        val headers = linkedMapOf<String, String>()
        applyCustomHeaders(headers)
        headers["Content-Type"] = JSON_MEDIA_TYPE
        headers["Accept"] = "application/json, text/event-stream"
        headers[McpProtocol.HEADER_PROTOCOL_VERSION] = protocolVersion
        headers[McpProtocol.HEADER_METHOD] = method
        name?.let {
            headers[McpProtocol.HEADER_NAME] = if (protocolVersion == McpProtocol.LATEST) encodeMcpHeaderValue(it) else it
        }
        sessionId?.let { headers[McpProtocol.HEADER_SESSION_ID] = it }
        additionalHeaders.forEach { (headerName, headerValue) -> headers[headerName] = headerValue }
        currentToken?.trim()?.takeIf(String::isNotBlank)?.let { headers["Authorization"] = "Bearer $it" }
        val built = McpHttpRequest(url = endpoint, headers = headers, body = body)
        executeRequest(built, expectsBody = true, expectedId = id, allowAuthRetry = true)
    }

    /**
     * 发送旧协议通知。
     *
     * @param method 通知方法名
     * @param protocolVersion 协议版本
     * @param sessionId 旧协议会话标识
     * @author Joker.X
     */
    private suspend fun notification(method: String, protocolVersion: String, sessionId: String?) {
        checkOpen()
        val body = buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", method)
            put("params", buildJsonObject { })
        }.toString()
        val headers = linkedMapOf<String, String>()
        applyCustomHeaders(headers)
        headers["Content-Type"] = JSON_MEDIA_TYPE
        headers["Accept"] = "application/json, text/event-stream"
        headers[McpProtocol.HEADER_PROTOCOL_VERSION] = protocolVersion
        headers[McpProtocol.HEADER_METHOD] = method
        sessionId?.let { headers[McpProtocol.HEADER_SESSION_ID] = it }
        currentToken?.trim()?.takeIf(String::isNotBlank)?.let { headers["Authorization"] = "Bearer $it" }
        executeRequest(
            McpHttpRequest(url = endpoint, headers = headers, body = body),
            expectsBody = false,
            expectedId = null,
            allowAuthRetry = true,
        )
    }

    /**
     * 执行请求并处理认证重试、状态码、响应标识与 JSON-RPC 错误。
     *
     * @param request 传输层请求
     * @param expectsBody 是否期望响应正文
     * @param expectedId 本次请求标识，通知为 null
     * @param allowAuthRetry 是否允许 401 刷新令牌后重试一次
     * @return 响应对象与会话标识
     * @author Joker.X
     */
    private suspend fun executeRequest(
        request: McpHttpRequest,
        expectsBody: Boolean,
        expectedId: Long?,
        allowAuthRetry: Boolean,
    ): WireResponse {
        checkOpen()
        val sentToken = currentToken
        val response = try {
            transport.execute(request)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (io: IOException) {
            throw McpFailure.Connection(io)
        }
        val sessionId = response.header(McpProtocol.HEADER_SESSION_ID)
        if (!response.statusCode.toString().startsWith("2")) {
            val json = runCatching { readWireJson(response, expectedId) }.getOrNull()
            if (response.statusCode == 401 && allowAuthRetry && onUnauthorizedRefresh != null) {
                val refreshed = onUnauthorizedRefresh.invoke(sentToken.orEmpty())?.trim()?.takeIf(String::isNotEmpty)
                if (refreshed != null) {
                    currentToken = refreshed
                    val retryHeaders = request.headers.toMutableMap()
                    retryHeaders["Authorization"] = "Bearer $refreshed"
                    return executeRequest(
                        request.copy(headers = retryHeaders),
                        expectsBody = expectsBody,
                        expectedId = expectedId,
                        allowAuthRetry = false,
                    )
                }
            }
            val errorObject = json?.get("error") as? JsonObject
            val rpcError = if (errorObject != null) McpJsonRpc.errorOf(JsonObject(mapOf("error" to errorObject))) else null
            val wwwAuth = response.headerValues("WWW-Authenticate").takeIf { it.isNotEmpty() }?.joinToString("\n")
            throw McpFailure.HttpStatus(
                statusCode = response.statusCode,
                detail = response.statusMessage.ifBlank { "HTTP " + response.statusCode },
                jsonRpcCode = rpcError?.rpcCode,
                wwwAuthenticate = wwwAuth,
            )
        }
        if (!expectsBody) return WireResponse(null, sessionId)
        val json = readWireJson(response, expectedId)
        if (expectedId != null && (json["id"] as? JsonPrimitive)?.content != expectedId.toString()) {
            throw McpFailure.InvalidResponse("MCP 响应 id 不匹配")
        }
        if (json["error"] is JsonObject) {
            val rpc = McpJsonRpc.errorOf(json)
                ?: throw McpFailure.InvalidResponse("MCP 响应错误对象无效")
            throw McpFailure.Protocol(rpc.rpcCode, rpc.message.take(MAX_ERROR_CHARS))
        }
        return WireResponse(json, sessionId)
    }

    /**
     * 读取响应正文中的 JSON-RPC 对象，兼容事件流。
     *
     * @param response 传输层响应
     * @param expectedId 请求标识，通知解析为 null
     * @return 响应对象
     * @author Joker.X
     */
    private fun readWireJson(response: McpHttpResponse, expectedId: Long?): JsonObject {
        if (response.contentType.contains("text/event-stream", ignoreCase = true)) {
            if (expectedId == null) return JsonObject(emptyMap())
            val text = McpSsePayload.extract(response, expectedId)
            return runCatching { McpJsonRpc.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                ?: throw McpFailure.InvalidResponse("事件流响应不是 JSON 对象")
        }
        val text = response.body.trim()
        if (text.isEmpty()) throw McpFailure.InvalidResponse("响应正文为空")
        return runCatching { McpJsonRpc.json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: throw McpFailure.InvalidResponse("响应不是 JSON 对象")
    }

    /**
     * 合并用户自定义请求头（系统请求头后写覆盖同名项）。
     *
     * @param destination 目标请求头映射
     * @author Joker.X
     */
    private fun applyCustomHeaders(destination: MutableMap<String, String>) {
        server.customHeaders.forEach { header ->
            val name = header.name.trim()
            if (name.isNotEmpty()) destination[name] = header.value
        }
    }

    /**
     * 校验客户端未关闭。
     *
     * @throws McpFailure.Closed 已关闭时
     * @author Joker.X
     */
    private fun checkOpen() {
        if (closed) throw McpFailure.Closed()
    }

    /**
     * 读取 JSON-RPC 响应的 result 对象。
     *
     * @param response 响应对象
     * @return result 对象
     * @author Joker.X
     */
    private fun unwrapResult(response: JsonObject): JsonObject =
        response["result"] as? JsonObject ?: throw McpFailure.InvalidResponse("MCP 响应缺少 result")

    /** JSON 对象中指定键的字符串取值，缺失或非字符串时为空字符串。 */
    private fun JsonObject.stringOrEmpty(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    /** JSON 对象中指定键的可空布尔取值。 */
    private fun JsonObject.nullableBoolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull

    /** JSON 对象中指定键的可空长整型取值。 */
    private fun JsonObject.nullableLong(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString || it !is JsonNull }?.content?.toLongOrNull()

    /** 传输层响应与会话标识。 */
    private data class WireResponse(
        val json: JsonObject?,
        val sessionId: String?,
    )

    private companion object {

        /** 现代 JSON 媒体类型。 */
        const val JSON_MEDIA_TYPE = "application/json; charset=utf-8"

        /** 错误说明最大字符数。 */
        const val MAX_ERROR_CHARS = 200

        /** 现代协议不兼容判定使用的 HTTP 状态码。 */
        val MODERN_COMPATIBILITY_STATUS = setOf(400, 404, 405)
    }
}

/**
 * 现代协议兼容性失败，触发自动模式回落旧协议。
 *
 * @param cause 原始失败
 * @author Joker.X
 */
private class McpProtocolCompatibilityException(cause: Throwable) : IOException(cause.message, cause)
