package com.joker.defthand.feature.ai.impl.runtime.voice

import java.io.Closeable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * WebSocket 消息帧。
 *
 * @param binary 是否为二进制帧
 * @param bytes 帧内容
 * @author Joker.X
 */
internal class AiSpeechSocketFrame(val binary: Boolean, val bytes: ByteArray)

/**
 * 语音 WebSocket 连接。
 *
 * 屏蔽 OkHttp 回调线程与协程之间的差异：握手结果用 [awaitReady] 等待，消息进入有界通道，
 * 背压或超长帧会立即终止连接，避免内存无界增长。
 *
 * @param http 语音 HTTP 客户端
 * @param request 握手请求
 * @param typed 是否区分二进制帧与文本帧
 * @author Joker.X
 */
internal class AiSpeechSocket(
    http: AiSpeechHttp,
    request: Request,
    private val typed: Boolean = false,
) : Closeable {

    /** 就绪信号。 */
    private val ready = CompletableDeferred<Unit>()

    /** 文本消息通道，内容为帧字节。 */
    val messages = Channel<ByteArray>(CAPACITY)

    /** 带类型标记的帧通道。 */
    val frames = Channel<AiSpeechSocketFrame>(CAPACITY)

    /** 底层连接。 */
    private val socket: WebSocket = http.webSocket(
        request,
        object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                ready.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                receive(webSocket, binary = false, bytes = text.toByteArray(Charsets.UTF_8))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                receive(webSocket, binary = true, bytes = bytes.toByteArray())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val failure = runCatching {
                    response?.let { failed ->
                        if (failed.code in 200..299) null else httpFailure(failed.code)
                    }
                }.getOrNull() ?: t.toSpeechFailure()
                ready.completeExceptionally(failure)
                messages.close(failure)
                frames.close(failure)
                response?.close()
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
                messages.close()
                frames.close()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                messages.close()
                frames.close()
            }
        },
    )

    /**
     * 分发消息到对应通道。
     *
     * @param webSocket 连接
     * @param binary 是否二进制帧
     * @param bytes 帧内容
     * @author Joker.X
     */
    private fun receive(webSocket: WebSocket, binary: Boolean, bytes: ByteArray) {
        val accepted = if (typed) {
            frames.trySend(AiSpeechSocketFrame(binary, bytes)).isSuccess
        } else {
            messages.trySend(bytes).isSuccess
        }
        if (bytes.size > MAX_FRAME_BYTES || !accepted) {
            val failure = AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "socket_backpressure")
            messages.close(failure)
            frames.close(failure)
            webSocket.cancel()
        }
    }

    /**
     * 等待握手完成。
     *
     * @author Joker.X
     */
    suspend fun awaitReady() {
        withTimeout(READY_TIMEOUT_MS) { ready.await() }
    }

    /**
     * 发送文本帧。
     *
     * @param value 文本
     * @author Joker.X
     */
    fun text(value: String) = sent(socket.send(value))

    /**
     * 发送二进制帧。
     *
     * @param value 字节
     * @author Joker.X
     */
    fun binary(value: ByteArray) = sent(socket.send(value.toByteString()))

    /**
     * 校验发送结果。
     *
     * @param accepted 是否被接受
     * @author Joker.X
     */
    private fun sent(accepted: Boolean) {
        if (!accepted || socket.queueSize() > MAX_QUEUE_BYTES) {
            throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "socket_send_failed")
        }
    }

    /**
     * 关闭连接。
     *
     * @author Joker.X
     */
    override fun close() {
        socket.cancel()
        ready.cancel()
        messages.cancel()
        frames.cancel()
    }

    private companion object {

        /** 通道容量。 */
        const val CAPACITY = 32

        /** 单帧上限。 */
        const val MAX_FRAME_BYTES = 4 * 1024 * 1024

        /** 发送队列上限。 */
        const val MAX_QUEUE_BYTES = 256L * 1024

        /** 握手超时毫秒数。 */
        const val READY_TIMEOUT_MS = 15_000L
    }
}

/**
 * WebSocket 握手失败状态码转语音异常。
 *
 * @param status HTTP 状态码
 * @return 语音异常
 * @author Joker.X
 */
internal fun httpFailure(status: Int): AiSpeechFailure = when (status) {
    401, 403 -> AiSpeechFailure(AiSpeechErrorCode.AUTHENTICATION, detail = "socket_http_$status")
    429 -> AiSpeechFailure(AiSpeechErrorCode.RATE_LIMITED, detail = "socket_http_$status")
    else -> AiSpeechFailure(AiSpeechErrorCode.SERVER, detail = "socket_http_$status")
}
