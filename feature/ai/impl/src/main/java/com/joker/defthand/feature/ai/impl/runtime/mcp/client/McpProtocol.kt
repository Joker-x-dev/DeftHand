package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import com.joker.defthand.feature.ai.api.model.mcp.McpDiscoveryTruncation
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.model.mcp.McpToolDefinition
import com.joker.defthand.feature.ai.api.model.agent.ModelImage

/**
 * MCP 协议常量、支持版本与发现结果。
 *
 * 现代协议（[LATEST]）为无状态请求：每个请求通过 params._meta 声明协议版本、客户端信息与能力，
 * 并携带 MCP-Protocol-Version、Mcp-Method、Mcp-Name 请求头；旧协议（[LEGACY] 及更早受支持版本）
 * 通过 initialize / notifications/initialized 握手并携带 Mcp-Session-Id。会话失效（404）时自动重新初始化一次。
 *
 * 工具发现遵循游标分页规范：nextCursor 为不透明字符串（空字符串仍继续分页），仅字段缺失或 null 表示结束；
 * 单服务器最多拉取 [MAX_LIST_PAGES] 页、[MAX_DISCOVERED_TOOLS] 个工具与 [MAX_CATALOG_CHARS] 字符预算，
 * 重复游标会触发 [McpDiscoveryTruncation.CURSOR_LOOP] 截断原因。
 *
 * @author Joker.X
 */
internal object McpProtocol {

    /** 客户端名称，写入 clientInfo 与动态客户端注册名称。 */
    const val CLIENT_NAME = "DeftHand"

    /** 客户端版本，写入 clientInfo。 */
    const val CLIENT_VERSION = "1"

    /** 首选协议版本（现代无状态协议）。 */
    const val PREFERRED_VERSION = McpProtocolMode.LATEST

    /** 现代协议版本。 */
    const val LATEST = McpProtocolMode.LATEST

    /** 旧协议首选版本。 */
    const val LEGACY = McpProtocolMode.LEGACY

    /** 旧协议受支持版本集合。 */
    val SUPPORTED_LEGACY_VERSIONS: Set<String> = setOf(
        "2024-11-05",
        "2025-03-26",
        "2025-06-18",
        LEGACY,
    )

    /** 全部支持的协议版本，按新到旧排列。 */
    val SUPPORTED_VERSIONS: List<String> = listOf(LATEST) + SUPPORTED_LEGACY_VERSIONS.sortedDescending()

    /** 协议版本请求头。 */
    const val HEADER_PROTOCOL_VERSION = "MCP-Protocol-Version"

    /** 现代协议的 JSON-RPC 方法请求头。 */
    const val HEADER_METHOD = "Mcp-Method"

    /** 现代协议的工具名请求头。 */
    const val HEADER_NAME = "Mcp-Name"

    /** 旧协议的会话标识请求头。 */
    const val HEADER_SESSION_ID = "Mcp-Session-Id"

    /** 初始化方法名。 */
    const val METHOD_INITIALIZE = "initialize"

    /** 初始化完成通知。 */
    const val METHOD_INITIALIZED = "notifications/initialized"

    /** 工具清单方法名。 */
    const val METHOD_TOOL_LIST = "tools/list"

    /** 工具调用方法名。 */
    const val METHOD_TOOL_CALL = "tools/call"

    /** 单次工具清单拉取的最大页数。 */
    const val MAX_LIST_PAGES = 64

    /** 单次工具清单拉取的最大工具数。 */
    const val MAX_DISCOVERED_TOOLS = 2_048

    /** 工具目录字符预算上限（估算值）。 */
    const val MAX_CATALOG_CHARS = 2_000_000

    /** 远端工具说明的最大字符数。 */
    const val MAX_DESCRIPTION_CHARS = 2_000

    /** 远端工具标题的最大字符数。 */
    const val MAX_TITLE_CHARS = 160

    /** 响应正文的最大字节数。 */
    const val MAX_RESPONSE_BYTES = 1_048_576L

    /** 现代协议可识别的 JSON-RPC 错误码，出现这些错误时不回落到旧协议。 */
    val MODERN_JSON_RPC_ERRORS: Set<Int> = setOf(-32601, -32020, -32021, -32022)

    /**
     * 判断协议版本是否受支持。
     *
     * @param version 协议版本
     * @return 受支持时为 true
     * @author Joker.X
     */
    fun isSupported(version: String): Boolean = version in SUPPORTED_VERSIONS
}

/**
 * 工具发现结果。
 *
 * @param protocolVersion 实际协商成功的协议版本
 * @param tools 远端工具声明
 * @param cacheTtlMs 现代协议 tools/list 返回的最小 TTL，旧协议为 null
 * @param truncation 截断原因，null 表示未发现截断
 * @author Joker.X
 */
internal data class McpDiscovery(
    val protocolVersion: String,
    val tools: List<McpToolDefinition>,
    val cacheTtlMs: Long?,
    val truncation: McpDiscoveryTruncation? = null,
    val serverName: String = "",
)

/**
 * 工具清单拉取结果。
 *
 * @param tools 远端工具声明
 * @param truncation 截断原因，null 表示未发现截断
 * @param cacheTtlMs 现代协议的最小缓存 TTL，旧协议为 null
 * @author Joker.X
 */
internal data class McpToolList(
    val tools: List<McpToolDefinition>,
    val truncation: McpDiscoveryTruncation? = null,
    val cacheTtlMs: Long? = null,
)

/**
 * 旧协议初始化协商结果。
 *
 * @param protocolVersion 服务端接受的协议版本
 * @param serverName 服务端名称
 * @param serverVersion 服务端版本
 * @param toolsSupported 服务端是否声明工具能力
 * @author Joker.X
 */
internal data class McpInitializeResult(
    val protocolVersion: String,
    val serverName: String = "",
    val serverVersion: String = "",
    val toolsSupported: Boolean = true,
)

/**
 * 工具调用结果。
 *
 * @param text 面向模型的执行结果文本
 * @param isError 服务端是否把本次调用判定为失败
 * @param images 随结果真实回传给模型的图片附件
 * @author Joker.X
 */
internal data class McpToolCallResult(
    val text: String,
    val isError: Boolean,
    val images: List<ModelImage> = emptyList(),
)

/**
 * 截断字符串到不超过给定 UTF-8 字节数的最长前缀。
 *
 * @param maxBytes 允许的最大字节数
 * @return 截断后的字符串
 * @author Joker.X
 */
internal fun String.takeUtf8Bytes(maxBytes: Int): String {
    if (maxBytes <= 0) return ""
    if (toByteArray(Charsets.UTF_8).size <= maxBytes) return this
    var low = 0
    var high = length
    while (low < high) {
        val middle = (low + high + 1) / 2
        if (substring(0, middle).toByteArray(Charsets.UTF_8).size <= maxBytes) low = middle else high = middle - 1
    }
    // 避免截断在代理对中间产生孤立代理项。
    val cut = if (low in 1 until length && this[low - 1].isHighSurrogate() && this[low].isLowSurrogate()) low - 1 else low
    return substring(0, cut)
}
