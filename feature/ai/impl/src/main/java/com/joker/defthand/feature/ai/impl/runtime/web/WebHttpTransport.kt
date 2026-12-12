package com.joker.defthand.feature.ai.impl.runtime.web

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.util.Locale
import java.util.concurrent.TimeUnit
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 一次网页响应。
 *
 * bytes 在非 2xx 响应时为空，避免服务端回显内容进入错误说明与模型上下文；
 * truncated 表示响应体超过抓取上限而提前结束。
 *
 * @param requestedUrl 调用方请求的地址
 * @param finalUrl 跟随重定向后的最终地址
 * @param status HTTP 状态码
 * @param contentType 响应 Content-Type
 * @param bytes 响应体字节
 * @param truncated 响应体是否被截断
 * @author Joker.X
 */
internal data class WebHttpResponse(
    val requestedUrl: String,
    val finalUrl: String,
    val status: Int,
    val contentType: String?,
    val bytes: ByteArray,
    val truncated: Boolean,
)

/**
 * 网页抓取的 HTTP 传输层。
 *
 * 使用独立匿名客户端发起只读 GET 请求：不携带 Cookie、缓存与登录凭据，也不挂日志拦截器，
 * 网页内容不会进入日志与抓包。重定向不自动跟随，每一条 Location 都重新经过 [WebUrlValidator]
 * 校验。连接超时与整体超时都受调用方给出的秒数约束；响应体按字节上限有界读取。
 *
 * @author Joker.X
 */
internal class WebHttpTransport {

    /** 抓取用匿名客户端，不带任何拦截器与凭据。 */
    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * 抓取一个网页。
     *
     * @param rawUrl 请求地址，方法内重新校验
     * @param timeoutSeconds 整体超时秒数
     * @param maxBytes 响应体字节上限
     * @param ensureActive 取消检查，返回前与读取过程中调用
     * @return 网页响应
     * @throws WebToolException 地址非法、超时、网络失败、重定向异常或响应过大时
     * @author Joker.X
     */
    fun get(
        rawUrl: String,
        timeoutSeconds: Int,
        maxBytes: Int = MAX_RESPONSE_BYTES,
        ensureActive: () -> Unit = {},
    ): WebHttpResponse {
        require(maxBytes in 1..MAX_RESPONSE_BYTES)
        val initial = WebUrlValidator.validate(rawUrl)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds.toLong())
        val visited = hashSetOf<String>()
        var target: HttpUrl = initial
        repeat(MAX_REDIRECTS + 1) { hop ->
            ensureActive()
            if (!visited.add(target.toString())) {
                throw WebToolException("WEB_REDIRECT_INVALID", "网页重定向形成循环")
            }
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0L) throw WebToolException("WEB_TIMEOUT", "网页请求超时")
            val request = Request.Builder()
                .url(target)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val call = client.newCall(request)
            call.timeout().timeout(remaining, TimeUnit.NANOSECONDS)
            try {
                call.execute().use { response ->
                    ensureActive()
                    if (response.code in REDIRECT_STATUS) {
                        if (hop == MAX_REDIRECTS) {
                            throw WebToolException("WEB_REDIRECT_LIMIT", "网页重定向次数超过限制")
                        }
                        val location = response.header("Location")
                            ?: throw WebToolException("WEB_REDIRECT_INVALID", "网页重定向缺少目标地址")
                        val resolved = target.resolve(location)
                            ?: throw WebToolException("WEB_REDIRECT_INVALID", "网页重定向地址无效")
                        target = WebUrlValidator.validate(resolved.toString())
                        return@repeat
                    }
                    if (response.code !in 200..299) {
                        return WebHttpResponse(
                            requestedUrl = initial.toString(),
                            finalUrl = target.toString(),
                            status = response.code,
                            contentType = response.header("Content-Type"),
                            bytes = ByteArray(0),
                            truncated = false,
                        )
                    }
                    val read = readBounded(response.body.byteStream(), maxBytes, ensureActive)
                    return WebHttpResponse(
                        requestedUrl = initial.toString(),
                        finalUrl = target.toString(),
                        status = response.code,
                        contentType = response.header("Content-Type"),
                        bytes = read.first,
                        truncated = read.second,
                    )
                }
            } catch (failure: WebToolException) {
                throw failure
            } catch (_: InterruptedIOException) {
                ensureActive()
                throw WebToolException("WEB_TIMEOUT", "网页连接或读取超时")
            } catch (_: ProtocolException) {
                throw WebToolException("WEB_NETWORK_ERROR", "服务器返回了无法处理的 HTTP 响应")
            } catch (_: IOException) {
                ensureActive()
                throw WebToolException("WEB_NETWORK_ERROR", "无法完成网页请求，请检查网络与证书")
            }
        }
        throw WebToolException("WEB_REDIRECT_LIMIT", "网页重定向次数超过限制")
    }

    /**
     * 有界读取响应体。
     *
     * @param input 响应输入流
     * @param maxBytes 字节上限
     * @param ensureActive 取消检查
     * @return 读取到的字节与截断标记
     * @author Joker.X
     */
    private fun readBounded(
        input: InputStream,
        maxBytes: Int,
        ensureActive: () -> Unit,
    ): Pair<ByteArray, Boolean> {
        val output = ByteArrayOutputStream(minOf(maxBytes, 16_384))
        val buffer = ByteArray(READ_BUFFER_BYTES)
        input.use { stream ->
            while (true) {
                ensureActive()
                val capacity = maxBytes - output.size()
                val read = stream.read(buffer, 0, minOf(buffer.size, capacity + 1))
                if (read < 0) break
                if (read > capacity) {
                    output.write(buffer, 0, capacity)
                    return output.toByteArray() to true
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray() to false
    }

    /** 传输层常量。 */
    companion object {

        /** 单次响应字节上限。 */
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024

        /** 最多跟随的重定向次数。 */
        private const val MAX_REDIRECTS = 5

        /** 读取缓冲区大小。 */
        private const val READ_BUFFER_BYTES = 8_192

        /** 请求 User-Agent。 */
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) DeftHand/1.0 Mobile Safari/537.36"

        /** 视为重定向的状态码。 */
        private val REDIRECT_STATUS = setOf(301, 302, 303, 307, 308)

        /**
         * 规范化地址，供调用方在构造请求前复用校验逻辑。
         *
         * @param raw 原始地址
         * @return 规范化地址
         * @author Joker.X
         */
        fun normalize(raw: String): String = WebUrlValidator.validate(raw).toString()

        /**
         * 小写化内容类型，去掉参数部分。
         *
         * @param contentType 响应 Content-Type
         * @return 纯 MIME 小写字符串，缺失时为空字符串
         * @author Joker.X
         */
        fun mimeType(contentType: String?): String =
            contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
    }
}
