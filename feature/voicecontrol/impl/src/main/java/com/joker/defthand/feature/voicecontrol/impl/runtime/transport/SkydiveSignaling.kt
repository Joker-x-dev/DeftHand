package com.joker.defthand.feature.voicecontrol.impl.runtime.transport

import android.os.SystemClock
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

/**
 * Skydive 信令应答。
 *
 * @param id 会话标识，仅交给本机协议宿主
 * @param sdp 远端会话描述
 * @author Joker.X
 */
internal data class SkydiveAnswer(
    val id: String,
    val sdp: String,
)

/**
 * Skydive 信令请求。
 *
 * 每次会话只提交新的 offer，不接受 URL、请求头、模型、凭据或可恢复的会话标识；
 * 平台固定使用上游当前可用的 macos 评估通道。
 *
 * @param credentialProvider 访问令牌提供器，参数为剩余毫秒预算
 * @param clock 单调时钟
 * @param budget 信令总预算毫秒
 * @param cleanup 关闭连接时使用的执行器
 * @author Joker.X
 */
internal class SkydiveSignaling(
    private val credentialProvider: (remainingMs: Int) -> String,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val budget: Int = DEFAULT_BUDGET_MS,
    private val cleanup: Executor = Executor { it.run() },
) : AutoCloseable {

    private companion object {
        /** 信令总预算，与上游握手预算一致。 */
        const val DEFAULT_BUDGET_MS = 15_000

        /** 平台参数：当前仅 macos 评估通道可用。 */
        const val PLATFORM = "macos"

        /** 单次应答最大字节数。 */
        const val MAX_ANSWER_BYTES = 131_072
    }

    /** 是否已关闭。 */
    private val closed = AtomicBoolean(false)

    /** 进行中的请求，关闭时用于同步撤销。 */
    @Volatile
    private var pending: HttpsURLConnection? = null

    /** 信令错误分类。 */
    internal class Status(val code: Int, val category: String) : IOException("Skydive HTTP $code") {
        /** 是否表示账号无 Skydive 访问资格。 */
        fun accessDenied(): Boolean = code == 403 || (code == 400 && category == "entitlement")
    }

    /**
     * 提交 offer 并获取 answer。
     *
     * @param sdp 本地会话描述
     * @param ink 是否启用标注能力
     * @return 远端会话描述与会话标识
     */
    fun answer(sdp: String, ink: Boolean): SkydiveAnswer {
        val deadline = clock() + budget
        val body = offer(sdp, ink).toString().toByteArray(Charsets.UTF_8)
        val credential = credentialProvider(remaining(deadline))
        if (credential.isBlank()) throw IOException("Sign-in required")
        val request = URL_FACTORY().openConnection() as HttpsURLConnection
        pending = request
        try {
            request.instanceFollowRedirects = false
            request.useCaches = false
            request.connectTimeout = remaining(deadline)
            request.readTimeout = remaining(deadline)
            request.requestMethod = "POST"
            request.doOutput = true
            request.setFixedLengthStreamingMode(body.size)
            request.setRequestProperty("User-Agent", "DeftHand-VoiceControl/1")
            request.setRequestProperty("Content-Type", "application/json")
            request.setRequestProperty("Authorization", "Bearer $credential")
            remaining(deadline)
            request.outputStream.use { output ->
                remaining(deadline)
                output.write(body)
            }
            request.readTimeout = remaining(deadline)
            val status = request.responseCode
            if (status / 100 != 2) {
                throw Status(status, if (status == 400) category(request.errorStream) else "")
            }
            request.inputStream.use { input ->
                val bytes = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(4096)
                while (true) {
                    request.readTimeout = remaining(deadline)
                    val count = input.read(chunk)
                    if (count < 0) break
                    if (bytes.size() + count > MAX_ANSWER_BYTES) {
                        throw IOException("Oversized Skydive answer")
                    }
                    bytes.write(chunk, 0, count)
                }
                return parseSkydiveAnswer(JSONObject(bytes.toString("UTF-8")))
            }
        } finally {
            pending = null
            request.disconnect()
        }
    }

    /** 关闭进行中的信令请求。 */
    override fun close() {
        closed.set(true)
        val request = pending ?: return
        // 撤销是同步语义，连接断开可能阻塞，交由来电执行器执行。
        try {
            cleanup.execute { request.disconnect() }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // 交换过程有界，finally 中仍会断开连接。
        }
    }

    /** 计算请求剩余预算。 */
    private fun remaining(deadline: Long): Int {
        val ms = deadline - clock()
        if (closed.get() || ms <= 0) throw IOException("Skydive ended")
        return ms.toInt()
    }

    /** 读取错误响应并归类为本地常量分类，不向日志或 RPC 透传服务端文本。 */
    private fun category(detail: java.io.InputStream?): String {
        if (detail == null) return "empty"
        return try {
            detail.use { input ->
                val message = String(input.readNBytes(8192), Charsets.UTF_8).lowercase()
                when {
                    message.isBlank() -> "empty"
                    message.contains("<html") -> "html"
                    message.contains("platform") || message.contains("macos") ||
                        message.contains("android") -> "platform"
                    else -> {
                        val words = message.replace('_', ' ').replace('-', ' ')
                        when {
                            words.contains("entitlement") || words.contains("access denied") ||
                                words.contains("no access") || words.contains("not have access") ||
                                words.contains("n’t have access") || words.contains("n't have access") ||
                                words.contains("skydive access required") || words.contains("forbidden") ||
                                words.contains("not entitled") || words.contains("permission denied") ||
                                words.contains("skydive not enabled") ||
                                words.contains("skydive is not enabled") -> "entitlement"

                            words.contains("permission") || words.contains("access") ||
                                words.contains("unauthorized") || words.contains("not allowed") ||
                                words.contains("unsupported client") || words.contains("forbidden") ||
                                words.contains("not enabled") || words.contains("authorization") -> "access"

                            message.contains("sdp") || message.contains("webrtc") -> "transport"

                            else -> listOf(
                                "keyboard", "command_extensions", "timing", "reasoning_effort",
                                "drawing", "previews", "model", "audio", "video", "transport",
                                "computer", "input", "session",
                            ).firstOrNull { message.contains(it) } ?: if (message.contains("missing") ||
                                message.contains("required")) "invalid" else "unknown"
                        }
                    }
                }
            }
        } catch (_: Exception) {
            "unknown"
        }
    }
}

/**
 * 构造 Skydive 请求体。
 *
 * @param sdp 本地会话描述
 * @param ink 是否声明标注能力
 * @return 请求 JSON
 */
internal fun offer(sdp: String, ink: Boolean): JSONObject {
    val drawing = JSONArray()
    if (ink) {
        drawing.put("ink")
        drawing.put("annotations.clear")
    }
    val computer = JSONObject()
        .put("platform", "macos")
        .put("reasoning_effort", "low")
        .put("command_extensions", JSONArray().put("hangup"))
        .put(
            "timing",
            JSONObject()
                .put("sleep_mode", "relative")
                .put("client_monotonic", true)
                .put("client_action_freshness", true),
        )
        .put(
            "keyboard",
            JSONObject().put("keys", JSONArray()).put("symbolic_hotkeys", JSONArray()),
        )
        .put("drawing", JSONObject().put("supported", drawing))
        .put("previews", JSONArray())
    return JSONObject()
        .put(
            "session",
            JSONObject()
                .put("type", "skydive")
                .put("computer", computer)
                .put("input", JSONArray()),
        )
        .put(
            "transport",
            JSONObject().put("type", "webrtc").put("dcid", 0).put("sdp", sdp),
        )
}

/**
 * 解析 Skydive 应答。
 *
 * @param body 应答 JSON
 * @return 会话标识与远端会话描述
 */
internal fun parseSkydiveAnswer(body: JSONObject): SkydiveAnswer {
    val session = body.getJSONObject("session")
    val transport = body.getJSONObject("transport")
    val id = session.opt("id") as? String ?: throw IOException("Invalid Skydive answer")
    val sdp = transport.opt("sdp") as? String ?: throw IOException("Invalid Skydive answer")
    val dcidOk = !transport.has("dcid") || transport.opt("dcid") == 0
    if (transport.opt("type") != "webrtc" || !dcidOk || id.isBlank() || id.length > 256 ||
        !sdp.startsWith("v=0")) {
        throw IOException("Invalid Skydive answer")
    }
    return SkydiveAnswer(id = id, sdp = sdp)
}

/** 信令地址提供器，单元测试可替换。 */
internal var SkyDiveUrlProvider: () -> String = { "https://chatgpt.com/realtime/sd" }

/** 打开信令连接，单元测试可替换底层实现。 */
@Suppress("UNUSED_PARAMETER")
internal fun URL_FACTORY(): java.net.URL = java.net.URL(SkyDiveUrlProvider())
