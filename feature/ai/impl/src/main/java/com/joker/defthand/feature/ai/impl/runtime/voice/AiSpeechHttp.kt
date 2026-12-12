package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.core.network.annotation.ExternalApi
import java.io.EOFException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * 语音服务 HTTP 客户端。
 *
 * 复用外部端点共享客户端的连接池与调度器，按语音接口特点放宽读取超时并关闭重试，避免流式合成本被
 * 重复执行。统一的响应读取、状态码映射与 SSE 分帧集中在此，各服务商实现只关心报文结构。
 *
 * @param baseClient 外部端点共享客户端
 * @author Joker.X
 */
@Singleton
internal class AiSpeechHttp @Inject constructor(
    @ExternalApi baseClient: OkHttpClient,
) {

    /** 语音请求序列化配置。 */
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    /**
     * 语音请求客户端。
     *
     * 复用共享客户端的连接池与调度器，但清空拦截器链：共享客户端挂载了请求日志与抓包拦截器，
     * 语音请求会携带服务商密钥与录音正文，任何请求日志都不得落盘。读取超时按语音接口放宽。
     */
    private val client: OkHttpClient = baseClient.newBuilder()
        .apply {
            // 去掉日志与抓包拦截器，密钥与音频不进入日志。
            interceptors().clear()
            networkInterceptors().clear()
        }
        .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .build()

    /**
     * 执行请求并消费响应。
     *
     * @param request 请求
     * @param consume 响应消费逻辑
     * @return 消费结果
     * @author Joker.X
     */
    suspend fun <T> read(request: Request, consume: (Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val result = response.use {
                            if (!continuation.isActive) return
                            checkStatus(response.code)
                            consume(response)
                        }
                        if (continuation.isActive) continuation.resume(result)
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            })
        }

    /**
     * 执行请求并解析 JSON 响应。
     *
     * @param request 请求
     * @return JSON 对象
     * @author Joker.X
     */
    suspend fun json(request: Request): JsonObject = read(request) { response ->
        val source = response.body.source()
        if (source.request(MAX_JSON_BYTES + 1)) {
            throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "response_too_large")
        }
        runCatching { json.parseToJsonElement(source.readUtf8()) as JsonObject }
            .getOrElse { throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "invalid_json") }
    }

    /**
     * 按状态码抛出语义化异常。
     *
     * @param status HTTP 状态码
     * @author Joker.X
     */
    fun checkStatus(status: Int) {
        if (status in 200..299) return
        throw when (status) {
            401, 403 -> AiSpeechFailure(AiSpeechErrorCode.AUTHENTICATION, detail = "http_$status")
            408, 504 -> AiSpeechFailure(AiSpeechErrorCode.TIMEOUT, detail = "http_$status")
            429 -> AiSpeechFailure(AiSpeechErrorCode.RATE_LIMITED, detail = "http_$status")
            else -> AiSpeechFailure(AiSpeechErrorCode.SERVER, detail = "http_$status")
        }
    }

    /**
     * 建立 WebSocket 连接。
     *
     * @param request 握手请求
     * @param listener 连接回调
     * @return WebSocket 实例
     * @author Joker.X
     */
    fun webSocket(request: Request, listener: WebSocketListener): WebSocket =
        client.newWebSocket(request, listener)

    /**
     * 构造 JSON 请求体。
     *
     * @param body JSON 文本
     * @return 请求体
     * @author Joker.X
     */
    fun jsonBody(body: String): RequestBody =
        body.toRequestBody("application/json; charset=utf-8".toMediaType())

    /**
     * 逐行读取响应。
     *
     * 部分服务商以每行一个 JSON 对象的方式推送，不使用 SSE 的 data 前缀与空行分隔。
     *
     * @param response 响应
     * @param onLine 行回调，返回 false 表示停止读取
     * @author Joker.X
     */
    fun readLines(response: Response, onLine: (String) -> Boolean) {
        val source = response.body.source()
        while (!source.exhausted()) {
            val line = try {
                source.readUtf8LineStrict(MAX_LINE_BYTES)
            } catch (_: EOFException) {
                if (source.buffer.size > MAX_LINE_BYTES) {
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "line_too_large")
                }
                source.readUtf8()
            }
            if (line.isNotBlank() && !onLine(line)) return
        }
    }

    /**
     * 读取事件流。
     *
     * 部分网关以普通 JSON 返回业务错误，此时把整个响应体作为单个事件交给解析器，
     * 让协议层仍能读到错误码。
     *
     * @param response 响应
     * @param onEvent 事件回调，返回 false 表示停止读取
     * @author Joker.X
     */
    fun readEvents(response: Response, onEvent: (String, String) -> Boolean) {
        val source = response.body.source()
        if (response.body.contentType()?.subtype == "json") {
            if (source.request(MAX_JSON_BYTES + 1)) {
                throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "response_too_large")
            }
            onEvent("", source.readUtf8())
            return
        }
        val decoder = AiSpeechEventDecoder(onEvent)
        while (!source.exhausted()) {
            val line = try {
                source.readUtf8LineStrict(MAX_LINE_BYTES)
            } catch (_: EOFException) {
                if (source.buffer.size > MAX_LINE_BYTES) {
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "event_too_large")
                }
                source.readUtf8()
            }
            decoder.line(line)
            if (decoder.stopped) return
        }
        decoder.end()
    }

    private companion object {

        /** 读取超时毫秒数，覆盖长文本合成与文件转写。 */
        const val READ_TIMEOUT_MS = 90_000L

        /** 写入超时毫秒数。 */
        const val WRITE_TIMEOUT_MS = 90_000L

        /** 单次 JSON 响应上限。 */
        const val MAX_JSON_BYTES = 2L * 1024 * 1024

        /** 单行事件上限。 */
        const val MAX_LINE_BYTES = 2L * 1024 * 1024
    }
}

/**
 * SSE 事件分帧。
 *
 * 事件边界与 HTTP 分片边界无关，按空行结束一个事件；事件名与数据分别累积。
 *
 * @param onEvent 事件回调，返回 false 表示停止读取
 * @author Joker.X
 */
internal class AiSpeechEventDecoder(
    private val onEvent: (String, String) -> Boolean,
) {

    /** 当前事件名。 */
    private var event = ""

    /** 当前事件数据。 */
    private val data = StringBuilder()

    /** 是否已由回调要求停止。 */
    var stopped = false
        private set

    /**
     * 处理一行。
     *
     * @param line 文本行
     * @author Joker.X
     */
    fun line(line: String) {
        when {
            line.isEmpty() -> end()
            line.startsWith("event:") -> event = line.substring(6).trim()
            line.startsWith("data:") -> {
                val value = line.substring(5).removePrefix(" ")
                if (data.length + value.length + 1 > MAX_EVENT_BYTES) {
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, detail = "event_too_large")
                }
                if (data.isNotEmpty()) data.append('\n')
                data.append(value)
            }
        }
    }

    /**
     * 结束当前事件。
     *
     * @author Joker.X
     */
    fun end() {
        if (stopped) return
        val payload = data.toString()
        val name = event
        data.clear()
        event = ""
        if (payload.isNotBlank() || name.isNotBlank()) {
            if (!onEvent(name, payload)) stopped = true
        }
    }

    private companion object {

        /** 单个事件数据上限。 */
        const val MAX_EVENT_BYTES = 2 * 1024 * 1024
    }
}
