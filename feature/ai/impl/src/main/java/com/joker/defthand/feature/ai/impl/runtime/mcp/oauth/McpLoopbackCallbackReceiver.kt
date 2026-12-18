package com.joker.defthand.feature.ai.impl.runtime.mcp.oauth

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * OAuth 浏览器授权的本地回环回调接收器。
 *
 * 只监听 127.0.0.1 的系统分配端口，接收预注册路径 /auth/callback 的 GET 请求；校验 Host 与请求行，
 * 校验 state 精确一致、RFC 9207 iss 参数要求以及授权码长度，向浏览器返回简单结果页。
 * 取消时立即关闭监听与当前连接，等待超时为 10 分钟。
 *
 * @param port 监听端口，0 表示系统分配
 * @param expectedIssuer 期望的签发者
 * @param requireIssuer 是否要求回调必须携带 iss 参数
 * @author Joker.X
 */
internal class McpLoopbackCallbackReceiver(
    port: Int = 0,
    private val expectedIssuer: String? = null,
    private val requireIssuer: Boolean = false,
) : AutoCloseable {

    /** 回环监听套接字。 */
    private val server = ServerSocket(port, 4, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 1_000 }

    /** 注册给授权服务的回调地址。 */
    val redirectUri: String = "http://127.0.0.1:${server.localPort}/auth/callback"

    /**
     * 等待浏览器回调并读取授权码。
     *
     * @param state 预期 state
     * @param cancellation 取消信号
     * @return 授权码
     * @throws McpOAuthException 超时、被取消、监听失败或回调非法时
     * @author Joker.X
     */
    fun awaitCode(state: String, cancellation: McpOAuthCancellation): String {
        val deadline = System.nanoTime() + WAIT_TIMEOUT_NANOS
        val binding = cancellation.onCancel { runCatching { server.close() } }
        try {
            while (System.nanoTime() < deadline) {
                cancellation.throwIfCancelled()
                val socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                }
                socket.use {
                    val socketBinding = cancellation.onCancel { runCatching { socket.close() } }
                    try {
                        val target = readRequest(socket)
                        val result = validateCallback(target, state)
                        runCatching { respond(socket, "200 OK", SUCCESS_HTML) }.onFailure {
                            cancellation.throwIfCancelled()
                        }
                        return result
                    } catch (error: McpOAuthException) {
                        runCatching { respond(socket, "400 Bad Request", FAILURE_HTML) }
                        if (error.code != CALLBACK_INVALID) throw error
                    } catch (_: IOException) {
                        cancellation.throwIfCancelled()
                    } finally {
                        socketBinding.close()
                    }
                }
            }
            throw McpOAuthException("oauth_login_expired", "登录已超时，请重试")
        } catch (_: IOException) {
            cancellation.throwIfCancelled()
            throw McpOAuthException("oauth_callback_unavailable", "无法接收登录回调，请重试")
        } finally {
            binding.close()
            close()
        }
    }

    /**
     * 校验回调请求目标并提取授权码。
     *
     * @param target 请求目标（路径与查询串）
     * @param state 预期 state
     * @return 授权码
     * @author Joker.X
     */
    internal fun validateCallback(target: String, state: String): String {
        fun invalid(): Nothing = throw McpOAuthException(CALLBACK_INVALID, "登录回调无效")
        if (!target.startsWith(CALLBACK_PATH + "?")) invalid()
        val url = (redirectUri.substringBefore(CALLBACK_PATH) + target).toHttpUrlOrNull() ?: invalid()
        if (url.encodedPath != CALLBACK_PATH || url.fragment != null) invalid()
        fun value(name: String): String? {
            val values = url.queryParameterValues(name)
            if (values.size > 1) invalid()
            return values.singleOrNull()
        }
        val receivedState = value("state") ?: invalid()
        if (!MessageDigest.isEqual(state.toByteArray(Charsets.UTF_8), receivedState.toByteArray(Charsets.UTF_8))) invalid()
        val receivedIssuer = value("iss")
        if (requireIssuer && expectedIssuer != null && receivedIssuer == null) invalid()
        if (receivedIssuer != null && expectedIssuer != null && receivedIssuer != expectedIssuer) invalid()
        value("error")?.let {
            throw McpOAuthException("oauth_access_denied", "登录未获授权")
        }
        val code = value("code")?.takeIf { it.isNotBlank() && it.length <= MAX_CODE_CHARS } ?: invalid()
        return code
    }

    /**
     * 读取并校验 HTTP 请求行与 Host。
     *
     * @param socket 浏览器连接
     * @return 请求目标
     * @author Joker.X
     */
    private fun readRequest(socket: Socket): String {
        socket.soTimeout = 1_000
        val deadline = System.nanoTime() + REQUEST_TIMEOUT_NANOS
        val bytes = ByteArrayOutputStream()
        val input = socket.getInputStream()
        var ending = 0
        while (bytes.size() < MAX_REQUEST_BYTES && System.nanoTime() < deadline) {
            val next = input.read()
            if (next < 0) break
            bytes.write(next)
            ending = (ending shl 8) or next
            if (ending == 0x0d0a0d0a) {
                val lines = bytes.toString(Charsets.US_ASCII.name()).split("\r\n")
                val request = lines.first().split(' ')
                val hosts = lines.drop(1).filter { it.startsWith("Host:", ignoreCase = true) }
                if (request.size == 3 && request[0] == "GET" &&
                    request[2] in setOf("HTTP/1.1", "HTTP/1.0") &&
                    hosts.size == 1 &&
                    hosts.single().substringAfter(':').trim() == "127.0.0.1:${server.localPort}"
                ) {
                    return request[1]
                }
                break
            }
        }
        throw McpOAuthException(CALLBACK_INVALID, "登录回调无效")
    }

    /**
     * 向浏览器写回结果页。
     *
     * @param socket 浏览器连接
     * @param status 状态行
     * @param message 页面提示
     * @author Joker.X
     */
    private fun respond(socket: Socket, status: String, message: String) {
        val body = "<!doctype html><meta charset=utf-8><title>DeftHand</title><p>$message</p>".toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nContent-Security-Policy: default-src 'none'\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(headers.toByteArray(Charsets.US_ASCII))
            write(body)
            flush()
        }
    }

    /** 释放监听端口。 */
    override fun close() {
        runCatching { server.close() }
    }

    private companion object {

        /** 回调路径。 */
        const val CALLBACK_PATH = "/auth/callback"

        /** 回调非法原因码。 */
        const val CALLBACK_INVALID = "oauth_callback_invalid"

        /** 授权码最大长度。 */
        const val MAX_CODE_CHARS = 8_192

        /** 等待回调超时：10 分钟。 */
        const val WAIT_TIMEOUT_NANOS = 600_000_000_000L

        /** 读取单个请求超时：3 秒。 */
        const val REQUEST_TIMEOUT_NANOS = 3_000_000_000L

        /** 请求头最大字节数。 */
        const val MAX_REQUEST_BYTES = 16_384

        /** 成功页提示。 */
        const val SUCCESS_HTML = "授权已返回，请回到 DeftHand 完成登录。"

        /** 失败页提示。 */
        const val FAILURE_HTML = "授权未完成，请回到 DeftHand 重试。"
    }
}
