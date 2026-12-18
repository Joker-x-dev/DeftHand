package com.joker.defthand.feature.ai.impl.runtime.mcp.client
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP 调用失败类别。
 *
 * 类别用于界面与模型侧稳定识别失败来源，不随文案变化：地址错误、连接失败、HTTP 状态码、
 * JSON-RPC 协议错误、响应结构不符、协议版本不受支持、服务端工具报错与客户端已关闭。
 *
 * @author Joker.X
 */
internal enum class McpFailureCode {

    /** 服务器地址不是合法的 HTTP 端点。 */
    INVALID_ENDPOINT,

    /** 建立连接或读写响应失败，包含超时与断网。 */
    CONNECTION,

    /** 服务端返回非 2xx 状态码。 */
    HTTP_STATUS,

    /** 服务端返回 JSON-RPC error。 */
    PROTOCOL,

    /** 响应结构不符合 JSON-RPC 或 MCP 声明。 */
    INVALID_RESPONSE,

    /** 服务端协商出的协议版本不在客户端支持范围。 */
    UNSUPPORTED_PROTOCOL,

    /** 服务端判定本次工具调用失败，即 tools/call 结果 isError=true。 */
    TOOL_ERROR,

    /** 客户端已关闭，不能再发起请求。 */
    CLOSED,

    /** OAuth 授权失效或未完成，需要用户重新授权。 */
    OAUTH_REAUTH_REQUIRED,

    /** 未归类的失败，仅在异常类型无法映射时使用。 */
    UNKNOWN,
}

/**
 * MCP 调用失败。
 *
 * 每种失败携带稳定的 [code] 与可读说明，说明文本只包含状态码、错误码与服务端返回的错误摘要，
 * 不包含请求头、Bearer Token 与完整请求体。服务端返回的错误摘要统一截断，避免异常信息膨胀到日志。
 *
 * @param code 失败类别
 * @param message 可读说明
 * @param cause 原始异常
 * @author Joker.X
 */
internal sealed class McpFailure(
    val code: McpFailureCode,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    /**
     * 服务器地址无效。
     *
     * @author Joker.X
     */
    class InvalidEndpoint : McpFailure(
        code = McpFailureCode.INVALID_ENDPOINT,
        message = "MCP 服务器地址不是合法的 HTTP 端点",
    )

    /**
     * 连接失败，包含超时、DNS 失败与断网。
     *
     * @param cause 原始异常
     * @author Joker.X
     */
    class Connection(cause: Throwable) : McpFailure(
        code = McpFailureCode.CONNECTION,
        message = "MCP 服务器连接失败：" + describe(cause),
        cause = cause,
    )

    /**
     * 服务端返回非 2xx 状态码。
     *
     * @param statusCode HTTP 状态码
     * @param detail 响应正文中的错误摘要
     * @author Joker.X
     */
    class HttpStatus(
        val statusCode: Int,
        detail: String,
        val jsonRpcCode: Int? = null,
        val wwwAuthenticate: String? = null,
    ) : McpFailure(
        code = McpFailureCode.HTTP_STATUS,
        message = "MCP 服务器返回 HTTP " + statusCode + summarize(detail),
    )

    /**
     * 服务端返回 JSON-RPC error 对象。
     *
     * @param rpcCode JSON-RPC 错误码
     * @param rpcMessage 服务端错误说明
     * @author Joker.X
     */
    class Protocol(
        val rpcCode: Int,
        val rpcMessage: String,
    ) : McpFailure(
        code = McpFailureCode.PROTOCOL,
        message = "MCP 协议错误（" + rpcCode + "）：" + rpcMessage.take(MAX_DETAIL_CHARS),
    )

    /**
     * 响应结构不符合声明。
     *
     * @param detail 不符合项说明
     * @author Joker.X
     */
    class InvalidResponse(detail: String) : McpFailure(
        code = McpFailureCode.INVALID_RESPONSE,
        message = "MCP 响应结构不符：" + detail.take(MAX_DETAIL_CHARS),
    )

    /**
     * 服务端协商出的协议版本不受支持。
     *
     * @param version 服务端返回的版本
     * @author Joker.X
     */
    class UnsupportedProtocol(val version: String) : McpFailure(
        code = McpFailureCode.UNSUPPORTED_PROTOCOL,
        message = "MCP 服务端协议版本不受支持：" + version.take(MAX_DETAIL_CHARS),
    )

    /**
     * 服务端判定工具调用失败。
     *
     * @param detail 服务端返回的错误正文
     * @author Joker.X
     */
    class ToolError(detail: String) : McpFailure(
        code = McpFailureCode.TOOL_ERROR,
        message = "MCP 工具执行失败：" + detail.take(MAX_DETAIL_CHARS),
    )

    /**
     * 客户端已关闭。
     *
     * @author Joker.X
     */
    class Closed : McpFailure(
        code = McpFailureCode.CLOSED,
        message = "MCP 客户端已关闭",
    )

    private companion object {

        /** 失败详情最大字符数。 */
        const val MAX_DETAIL_CHARS = 200

        /**
         * 追加错误摘要。
         *
         * @param detail 服务端返回的错误正文
         * @return 冒号前缀的错误摘要，正文为空时为空字符串
         * @author Joker.X
         */
        fun summarize(detail: String): String {
            val text = detail.take(MAX_DETAIL_CHARS).replace('\n', ' ').trim()
            return if (text.isEmpty()) "" else "：" + text
        }

        /**
         * 描述原始异常。
         *
         * 只使用异常消息或类型名，不展开堆栈，避免日志被单次失败撑大。
         *
         * @param cause 原始异常
         * @return 异常描述
         * @author Joker.X
         */
        fun describe(cause: Throwable): String =
            (cause.message?.takeIf { it.isNotBlank() } ?: cause.javaClass.simpleName)
                .take(MAX_DETAIL_CHARS)
    }
}