package com.joker.defthand.feature.ai.impl.runtime.agent.auth

import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthException
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * 本机回环 OAuth 回调接收器。
 *
 * 绑定 127.0.0.1 的固定端口接收浏览器重定向，校验 state 后回传授权码；关闭时释放端口并中断等待。
 *
 * @param port 回环端口
 */
internal class LoopbackCallbackReceiver(private val port: Int) : Closeable {

    /** 回调访问地址。 */
    val redirectUri: String = "http://localhost:$port/auth/callback"

    /** 服务端套接字。 */
    private val server: ServerSocket = try {
        ServerSocket(port, 1, InetAddress.getByName("127.0.0.1"))
    } catch (_: IOException) {
        throw ProviderAuthException("oauth_callback_unavailable", "无法启动 Codex 登录回调，请结束其他登录后重试")
    }

    /** 接收到的授权码或错误。 */
    private val result = AtomicReference<Result<String>?>(null)

    /** 接收线程是否已启动。 */
    private var started = false

    /** 是否已关闭。 */
    private var closed = false

    /**
     * 等待授权回调。
     *
     * @param expectedState 预期 state
     * @param controller 运行控制入口
     * @return 授权码
     */
    fun awaitCode(expectedState: String, controller: AgentRunControl): String {
        if (!started) {
            started = true
            thread(name = "oauth-loopback", isDaemon = true) {
                try {
                    server.soTimeout = 500
                    while (!closed) {
                        val socket = try {
                            server.accept()
                        } catch (_: SocketTimeoutException) {
                            if (controller.isCancelled) {
                                result.set(Result.failure(ProviderAuthException("oauth_cancelled", "登录已取消")))
                                break
                            }
                            continue
                        }
                        socket.use { client ->
                            val reader = client.getInputStream().bufferedReader(Charsets.UTF_8)
                            val requestLine = reader.readLine().orEmpty()
                            val target = requestLine.split(' ').getOrNull(1).orEmpty()
                            val query = target.substringAfter('?', "")
                            val params = query.split('&').mapNotNull { pair ->
                                val parts = pair.split('=', limit = 2)
                                if (parts.size != 2) null else URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts[1], "UTF-8")
                            }.toMap()
                            val body = if (params["error"] != null) {
                                "<h1>登录未完成</h1><p>请返回应用重新登录。</p>"
                            } else {
                                "<h1>登录已完成</h1><p>可以返回应用继续使用。</p>"
                            }
                            val bytes = ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " +
                                body.toByteArray(Charsets.UTF_8).size + "\r\nConnection: close\r\n\r\n" + body).toByteArray(Charsets.UTF_8)
                            client.getOutputStream().apply { write(bytes); flush() }
                            val code = params["code"]
                            if (params["error"] != null) {
                                result.set(Result.failure(ProviderAuthException("oauth_access_denied", "登录未获授权")))
                            } else if (params["state"] != expectedState) {
                                result.set(Result.failure(ProviderAuthException("oauth_invalid_response", "授权回调状态不匹配")))
                            } else if (code.isNullOrBlank()) {
                                result.set(Result.failure(ProviderAuthException("oauth_invalid_response", "授权服务返回的数据不完整")))
                            } else {
                                result.set(Result.success(code))
                            }
                            break
                        }
                    }
                } catch (_: Exception) {
                    result.compareAndSet(null, Result.failure(ProviderAuthException("oauth_request_failed", "授权回调接收失败，请重试")))
                }
            }
        }
        while (true) {
            controller.throwIfCancelled()
            result.get()?.let { return it.getOrThrow() }
            Thread.sleep(100)
        }
    }

    override fun close() {
        closed = true
        runCatching { server.close() }
    }
}
