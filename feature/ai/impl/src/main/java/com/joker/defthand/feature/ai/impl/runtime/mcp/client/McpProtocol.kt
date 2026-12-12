package com.joker.defthand.feature.ai.impl.runtime.mcp.client

import kotlinx.serialization.json.JsonObject
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP 工具发现截断原因。
 *
 * 工具发现触及保护上界或检测到异常分页行为时记录原因，供界面与日志展示。
 *
 * @author Joker.X
 */
internal enum class McpDiscoveryTruncation(val wireValue: String) {
    TOOL_LIMIT("tool_limit"),
    PAGE_LIMIT("page_limit"),
    SIZE_LIMIT("size_limit"),
    CURSOR_LOOP("cursor_loop"),
    ;

    companion object {
        fun fromWireValue(value: String?): McpDiscoveryTruncation? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * MCP 协议常量与协商结果。
 *
 * 客户端支持多个协议版本，初始化的 `protocolVersion` 取 [PREFERRED_VERSION]，服务端可以回落到
 * 双方都支持的版本；后续请求统一携带协商后的版本。能力协商只关心 `capabilities.tools`：
 * 服务端显式声明不支持工具时不再发起 `tools/list`，避免把方法缺失当作服务器故障。
 *
 * 工具发现遵循 MCP 游标分页规范（将 `nextCursor` 视为不透明字符串，仅在字段缺失或为 `null` 时结束），
 * 单服务器支持最多 2048 个工具、64 页与 200 万字符目录预算，并通过重复游标检测防止死循环。
 *
 * @author Joker.X
 */
internal object McpProtocol {

    /** 客户端名称，写入 `clientInfo`。 */
    const val CLIENT_NAME = "DeftHand"

    /** 客户端版本，写入 `clientInfo`。 */
    const val CLIENT_VERSION = "1"

    /** 首选协议版本。 */
    const val PREFERRED_VERSION = "2025-06-18"

    /** 客户端支持的协议版本，按新到旧排列。 */
    val SUPPORTED_VERSIONS: List<String> = listOf(
        "2025-06-18",
        "2025-03-26",
        "2024-11-05",
    )

    /** 协议版本请求头。 */
    const val HEADER_PROTOCOL_VERSION = "MCP-Protocol-Version"

    /** 会话标识请求头。 */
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
 * 远端工具声明。
 *
 * 名称、说明与参数 Schema 完全来自服务端，客户端只在长度上截断；[inputSchema] 缺省时按空对象
 * Schema 处理，使没有参数的远端工具也能发布。
 *
 * @param name 远端工具名
 * @param title 远端工具标题，可能为空
 * @param description 面向模型的用途说明
 * @param inputSchema 参数 JSON Schema
 * @author Joker.X
 */
internal data class McpRemoteTool(
    val name: String,
    val title: String = "",
    val description: String = "",
    val inputSchema: JsonObject = JsonObject(emptyMap()),
) {

    /** 界面展示名称：优先标题，缺省回落远端工具名。 */
    val displayName: String
        get() = title.ifBlank { name }
}

/**
 * 工具清单拉取结果。
 *
 * @param tools 远端工具声明
 * @param truncation 截断原因，null 表示未发现截断
 * @author Joker.X
 */
internal data class McpToolList(
    val tools: List<McpRemoteTool>,
    val truncation: McpDiscoveryTruncation? = null,
)

/**
 * 初始化协商结果。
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
 * @param text 面向模型的执行结果文本，已按上限截断
 * @param isError 服务端是否把本次调用判定为失败
 * @author Joker.X
 */
internal data class McpToolCallResult(
    val text: String,
    val isError: Boolean,
)

/**
 * 一次完整的服务器握手下文。
 *
 * @param initialize 初始化协商结果
 * @param toolList 工具清单
 * @author Joker.X
 */
internal data class McpHandshake(
    val initialize: McpInitializeResult,
    val toolList: McpToolList,
)
