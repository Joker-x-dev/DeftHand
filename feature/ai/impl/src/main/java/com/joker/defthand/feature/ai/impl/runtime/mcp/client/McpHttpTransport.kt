package com.joker.defthand.feature.ai.impl.runtime.mcp.client

/**
 * MCP 传输层请求。
 *
 * 传输层只负责把报文送到用户配置的端点并把响应原样带回，协议语义、认证头与错误分类都在
 * [McpHttpClient] 内完成，单元测试可替换为假实现而不发起真实请求。
 *
 * @param method HTTP 方法，JSON-RPC 请求使用 POST，会话释放使用 DELETE
 * @param url 端点地址
 * @param headers 请求头
 * @param body 请求正文，GET 与 DELETE 为 null
 * @author Joker.X
 */
internal data class McpHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val body: String? = null,
    val method: String = "POST",
)

/**
 * MCP 传输层响应。
 *
 * @param statusCode HTTP 状态码
 * @param headers 响应头，名称大小写不敏感；多值头按换行拼接
 * @param body 响应正文
 * @param statusMessage HTTP 状态说明
 * @author Joker.X
 */
internal data class McpHttpResponse(
    val statusCode: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val statusMessage: String = "",
) {

    /**
     * 按名称读取响应头。
     *
     * @param name 请求头名称，大小写不敏感
     * @return 请求头取值，缺失时为 null
     * @author Joker.X
     */
    fun header(name: String): String? =
        headers.entries.firstOrNull { entry -> entry.key.equals(name, ignoreCase = true) }?.value

    /**
     * 按名称读取多值响应头。
     *
     * @param name 请求头名称，大小写不敏感
     * @return 取值列表，缺失时为空列表
     * @author Joker.X
     */
    fun headerValues(name: String): List<String> =
        headers.entries.filter { entry -> entry.key.equals(name, ignoreCase = true) }
            .flatMap { entry -> entry.value.split('\n') }
            .filter { it.isNotBlank() }

    /** 响应内容类型。 */
    val contentType: String
        get() = header("Content-Type").orEmpty()
}

/**
 * MCP HTTP 传输契约。
 *
 * 实现方在连接失败时抛出 [java.io.IOException]，由 [McpHttpClient] 统一转换为
 * [McpFailure.Connection]；协议层面的失败不使用该通道。
 *
 * @author Joker.X
 */
internal fun interface McpHttpTransport {

    /**
     * 执行一次 HTTP 请求。
     *
     * @param request 传输层请求
     * @return 传输层响应
     * @throws java.io.IOException 建立连接或读写响应失败时
     * @author Joker.X
     */
    suspend fun execute(request: McpHttpRequest): McpHttpResponse
}
