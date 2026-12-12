package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.mcp.McpServerConfig
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 基于 HTTP 的 MCP JSON-RPC 客户端。
 *
 * 一个客户端对应一个已配置服务器，负责 `initialize` / `tools/list` / `tools/call` 三个方法、
 * 协议版本与会话标识协商、请求头组装与错误分类。传输细节交给 [McpHttpTransport]，
 * 因此单元测试可以用假传输层验证报文构造与响应解析而不发起真实请求。
 *
 * 状态管理：初始化在 [Mutex] 内完成一次，服务端返回的协议版本与 `Mcp-Session-Id` 用于后续请求；
 * 请求发送由另一把 [Mutex] 串行化，保证同一会话内的请求顺序与标识单调递增。
 *
 * 安全边界：Bearer Token 只写入 `Authorization` 请求头，不进入日志与异常信息；服务端错误正文
 * 截断后作为失败说明返回。
 *
 * 工具发现遵循 MCP 游标分页规范，将 `nextCursor` 视为不透明字符串（空串仍继续分页），
 * 单次最多拉取 [McpProtocol.MAX_LIST_PAGES] 页，工具总数不超过 [McpProtocol.MAX_DISCOVERED_TOOLS]，
 * 目录字符预算不超过 [McpProtocol.MAX_CATALOG_CHARS]，重复游标会触发死循环检测并提前终止。
 *
 * @param config 服务器配置，地址必须为合法 HTTP 端点
 * @param transport 传输层实现
 * @author Joker.X
 */
internal class McpHttpClient(
    private val config: McpServerConfig,
    private val transport: McpHttpTransport,
) {

    /** 请求标识序列。 */
    private val requestIds = AtomicLong(1)

    /** 初始化互斥锁，保证握手只执行一次。 */
    private val handshakeMutex = Mutex()

    /** 请求互斥锁，串行化同一会话内的请求。 */
    private val requestMutex = Mutex()

    /** 协商后的初始化结果，null 表示尚未握手。 */
    private var handshake: McpInitializeResult? = null

    /** 服务端分配的会话标识。 */
    private var sessionId: String? = null

    /** 客户端是否已关闭。 */
    private var closed: Boolean = false

    /** 端点地址，构造时校验一次。 */
    private val endpoint: String = config.url.trim().takeIf { McpServerConfig.isValidHttpEndpoint(it) }
        ?: throw McpFailure.InvalidEndpoint()

    /**
     * 执行握手并返回协商结果。
     *
     * 已经握手时直接返回缓存结果；协商失败时抛出分类后的 [McpFailure]。
     *
     * @return 初始化协商结果
     * @author Joker.X
     */
    suspend fun initialize(): McpInitializeResult {
        handshake?.let { return it }
        return handshakeMutex.withLock {
            handshake?.let { return@withLock it }
            val result = performInitialize()
            handshake = result
            result
        }
    }

    /**
     * 拉取全部远端工具声明。
     *
     * 服务端声明不支持工具能力时返回空清单；分页由 `nextCursor` 驱动，触及页/条/字符上限或
     * 发现重复游标时按结构化原因提前终止，调用方据此向用户明确提示截断。
     *
     * @return 工具清单，含截断原因（若有）
     * @author Joker.X
     */
    suspend fun listTools(): McpToolList {
        val negotiated = initialize()
        if (!negotiated.toolsSupported) return McpToolList(emptyList())
        val tools = mutableListOf<McpRemoteTool>()
        val seenCursors = hashSetOf<String>()
        var cursor: String? = null
        var catalogChars = 0
        repeat(McpProtocol.MAX_LIST_PAGES) {
            val result = call(
                method = McpProtocol.METHOD_TOOL_LIST,
                params = McpJsonRpc.cursorParams(cursor),
            )
            val page = parseTools(result)
            for (tool in page) {
                if (tools.size >= McpProtocol.MAX_DISCOVERED_TOOLS) {
                    return McpToolList(tools, truncation = McpDiscoveryTruncation.TOOL_LIMIT)
                }
                val estimatedChars = tool.name.length + tool.title.length + tool.description.length + 128
                if (tools.isNotEmpty() && catalogChars + estimatedChars > McpProtocol.MAX_CATALOG_CHARS) {
                    return McpToolList(tools, truncation = McpDiscoveryTruncation.SIZE_LIMIT)
                }
                tools.add(tool)
                catalogChars += estimatedChars
            }
            // MCP 规范要求将游标视为不透明字符串：空字符串也是合法游标，仅缺失或 null 表示结束。
            val nextCursor = McpJsonRpc.stringOf(result, "nextCursor").takeIf { it.isNotBlank() } ?: return McpToolList(tools)
            if (!seenCursors.add(nextCursor)) {
                return McpToolList(tools, truncation = McpDiscoveryTruncation.CURSOR_LOOP)
            }
            cursor = nextCursor
        }
        return McpToolList(tools, truncation = McpDiscoveryTruncation.PAGE_LIMIT)
    }

    /**
     * 执行一次远端工具调用。
     *
     * @param name 远端工具名
     * @param arguments 参数对象
     * @return 工具调用结果
     * @throws McpFailure.ToolError 服务端把本次调用判定为失败时
     * @author Joker.X
     */
    suspend fun callTool(name: String, arguments: JsonObject): McpToolCallResult {
        initialize()
        val result = call(
            method = McpProtocol.METHOD_TOOL_CALL,
            params = McpJsonRpc.toolCallParams(name, arguments),
        )
        val formatted = McpToolResultFormatter.format(result)
        // 服务端明确返回失败时向上抛出，执行层据此回填失败原因码。
        if (formatted.isError) throw McpFailure.ToolError(formatted.text)
        return formatted
    }

    /**
     * 执行握手并通知服务端初始化完成。
     *
     * @return 初始化协商结果
     * @author Joker.X
     */
    private suspend fun performInitialize(): McpInitializeResult {
        val result = call(
            method = McpProtocol.METHOD_INITIALIZE,
            params = McpJsonRpc.initializeParams(
                protocolVersion = McpProtocol.PREFERRED_VERSION,
                clientName = McpProtocol.CLIENT_NAME,
                clientVersion = McpProtocol.CLIENT_VERSION,
            ),
            negotiatedVersion = McpProtocol.PREFERRED_VERSION,
        )
        val version = McpJsonRpc.stringOf(result, "protocolVersion")
        if (!McpProtocol.isSupported(version)) throw McpFailure.UnsupportedProtocol(version)
        negotiatedVersion = version
        val serverInfo = McpJsonRpc.asObjectOrNull(result["serverInfo"])
        val capabilities = McpJsonRpc.asObjectOrNull(result["capabilities"])
        // 能力缺省时按支持工具处理，显式声明缺少 tools 时才视为不支持。
        val toolsSupported = capabilities == null || capabilities.containsKey("tools")
        val negotiated = McpInitializeResult(
            protocolVersion = version,
            serverName = serverInfo?.let { info -> McpJsonRpc.stringOf(info, "name") }.orEmpty(),
            serverVersion = serverInfo?.let { info -> McpJsonRpc.stringOf(info, "version") }.orEmpty(),
            toolsSupported = toolsSupported,
        )
        notify(McpProtocol.METHOD_INITIALIZED)
        return negotiated
    }

    /** 当前协商版本，握手中使用首选版本。 */
    private var negotiatedVersion: String = McpProtocol.PREFERRED_VERSION

    /**
     * 发送一次 JSON-RPC 请求并返回 result 对象。
     *
     * @param method 方法名
     * @param params 参数对象
     * @param negotiatedVersion 本次请求使用的协议版本
     * @return result 对象
     * @author Joker.X
     */
    private suspend fun call(
        method: String,
        params: JsonObject,
        negotiatedVersion: String = this.negotiatedVersion,
    ): JsonObject = requestMutex.withLock {
        if (closed) throw McpFailure.Closed()
        val id = requestIds.getAndIncrement()
        val response = send(
            method = method,
            body = McpJsonRpc.request(id, method, params),
            protocolVersion = negotiatedVersion,
        )
        if (response.statusCode !in SUCCESS_RANGE) {
            throw McpFailure.HttpStatus(response.statusCode, errorSummary(response))
        }
        captureSession(response)
        McpJsonRpc.parseResult(McpSsePayload.extract(response, id), id)
    }

    /**
     * 发送初始化完成通知。
     *
     * 通知不需要响应结果，但服务端仍会返回 2xx；失败直接中断握手，避免在未完成初始化的会话上
     * 继续调用工具。
     *
     * @param method 通知方法名
     * @author Joker.X
     */
    private suspend fun notify(method: String) {
        val response = send(
            method = method,
            body = McpJsonRpc.notification(method, McpJsonRpc.emptyParams()),
            protocolVersion = this.negotiatedVersion,
        )
        if (response.statusCode !in SUCCESS_RANGE) {
            throw McpFailure.HttpStatus(response.statusCode, errorSummary(response))
        }
        captureSession(response)
    }

    /**
     * 组装并执行一次 HTTP 请求。
     *
     * @param method JSON-RPC 方法名，仅用于诊断
     * @param body 请求正文
     * @param protocolVersion 请求使用的协议版本
     * @return 传输层响应
     * @author Joker.X
     */
    private suspend fun send(
        method: String,
        body: String,
        protocolVersion: String,
    ): McpHttpResponse {
        val headers = buildMap {
            // 用户声明的请求头先并入，系统请求头随后覆盖，避免覆盖协议与认证字段。
            config.customHeaders.forEach { header ->
                val name = header.name.trim()
                if (name.isNotEmpty()) put(name, header.value)
            }
            put("Content-Type", "application/json")
            put("Accept", "application/json, text/event-stream")
            put(McpProtocol.HEADER_PROTOCOL_VERSION, protocolVersion)
            sessionId?.takeIf { it.isNotBlank() }?.let { put(McpProtocol.HEADER_SESSION_ID, it) }
            config.bearerToken.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer " + it) }
        }
        val request = McpHttpRequest(
            url = endpoint,
            headers = headers,
            body = body,
        )
        return try {
            transport.execute(request)
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (io: IOException) {
            throw McpFailure.Connection(io)
        }
    }

    /**
     * 记录服务端分配的会话标识。
     *
     * @param response 传输层响应
     * @author Joker.X
     */
    private fun captureSession(response: McpHttpResponse) {
        response.header(McpProtocol.HEADER_SESSION_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { sessionId = it }
    }

    /**
     * 生成可写入失败说明的错误摘要。
     *
     * 优先取 JSON-RPC error 的 message，其次取响应正文的前若干字符。
     *
     * @param response 传输层响应
     * @return 错误摘要
     * @author Joker.X
     */
    private fun errorSummary(response: McpHttpResponse): String {
        val body = response.body.trim()
        if (body.isEmpty()) return ""
        val element = runCatching { McpJsonRpc.json.parseToJsonElement(body) }.getOrNull()
        val errorObject = (element as? JsonObject)?.let { json -> McpJsonRpc.errorOf(json) }
        if (errorObject != null) return errorObject.message
        return body.take(MAX_ERROR_CHARS)
    }

    /**
     * 关闭客户端并尽力释放服务端会话。
     *
     * 会话释放失败不影响本地状态：客户端已经关闭，残留会话由服务端按自身超时回收。
     *
     * @author Joker.X
     */
    suspend fun close() {
        if (closed) return
        closed = true
        val session = sessionId ?: return
        val headers = buildMap {
            put(McpProtocol.HEADER_PROTOCOL_VERSION, negotiatedVersion)
            put(McpProtocol.HEADER_SESSION_ID, session)
            config.bearerToken.takeIf { it.isNotBlank() }?.let { put("Authorization", "Bearer " + it) }
        }
        runCatching {
            transport.execute(
                McpHttpRequest(url = endpoint, headers = headers, method = "DELETE"),
            )
        }
    }

    private companion object {

        /** 成功状态码区间。 */
        val SUCCESS_RANGE = 200..299

        /** 错误摘要最大字符数。 */
        const val MAX_ERROR_CHARS = 200
    }
}

/**
 * 解析工具清单响应中某一页的工具声明。
 *
 * @param result tools/list 的 result 对象
 * @return 本页面工具声明
 * @author Joker.X
 */
private fun parseTools(result: JsonObject): List<McpRemoteTool> {
    val array = result["tools"] as? JsonArray ?: return emptyList()
    return array.mapNotNull { element ->
        val tool = element as? JsonObject ?: return@mapNotNull null
        val name = McpJsonRpc.stringOf(tool, "name").trim()
        if (name.isEmpty()) return@mapNotNull null
        val schema = McpJsonRpc.asObjectOrNull(tool["inputSchema"]) ?: buildJsonObject { }
        McpRemoteTool(
            name = name,
            title = McpJsonRpc.stringOf(tool, "title").take(McpProtocol.MAX_TITLE_CHARS),
            description = McpJsonRpc.stringOf(tool, "description")
                .take(McpProtocol.MAX_DESCRIPTION_CHARS),
            inputSchema = schema,
        )
    }
}
