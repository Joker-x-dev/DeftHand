package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiGeminiSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Gemini 语音合成。
 *
 * 通过交互接口的 SSE 流式响应获取 L16 音频分片；只有收到状态为 completed 的交互结束事件才算成功，
 * 传输层的结束标记不能替代业务状态。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsGeminiClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config Gemini 合成配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiGeminiSpeechConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = PROVIDER)
        val baseUrl = config.baseUrl.requireSpeechBaseUrl(ttsProvider = PROVIDER)
        val voice = config.voice.requireSpeechVoice(PROVIDER)
        val style = config.style.requireSpeechStyle(PROVIDER)
        val decoder = AiSpeechPcmDecoder(onAudio)
        var completed = false
        val resolved = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(ttsProvider = AiTtsProvider.GEMINI, gemini = config),
        )
        http.read(geminiTtsRequest(baseUrl, apiKey, resolved.modelId, voice, style, text)) { response ->
            http.readEvents(response) { name, data ->
                if (data.isBlank() || data == "[DONE]") return@readEvents true
                val message = AiSpeechJson.parse(data)
                message.obj("error")?.let { throw geminiFailure(it) }
                when (message.str("event_type")?.ifEmpty { name }) {
                    "step.delta" -> {
                        val delta = message.obj("delta")
                        if (delta?.str("type") == "audio") {
                            val mime = delta.str("mime_type").orEmpty().substringBefore(';')
                            val rate = delta.int("sample_rate") ?: 24_000
                            val channels = delta.int("channels") ?: 1
                            if (mime != "audio/l16" || rate != 24_000 || channels != 1) {
                                throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "unsupported_audio")
                            }
                            val encoded = delta.str("data")
                            if (!encoded.isNullOrEmpty()) decoder.write(decodeBase64(encoded, PROVIDER))
                        }
                    }
                    "interaction.completed" -> {
                        if (message.obj("interaction")?.str("status") != "completed") {
                            throw AiSpeechFailure(AiSpeechErrorCode.SERVER, PROVIDER, detail = "incomplete")
                        }
                        completed = true
                    }
                    "error" -> throw geminiFailure(message.obj("error") ?: message)
                }
                !completed
            }
        }
        if (!completed) throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "truncated")
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.GEMINI
    }
}

/**
 * 构造 Gemini 语音合成请求。
 *
 * @param baseUrl 服务地址
 * @param key 播报凭据
 * @param model 模型标识
 * @param voice 音色
 * @param style 朗读风格，空字符串表示不设置
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun geminiTtsRequest(
    baseUrl: String,
    key: String,
    model: String,
    voice: String,
    style: String,
    text: String,
): Request {
    val body = buildJsonObject {
        put("model", model)
        putJsonArray("input") {
            add(buildJsonObject {
                put("type", "user_input")
                putJsonArray("content") {
                    add(buildJsonObject {
                        put("type", "text")
                        put("text", text)
                        if (style.isNotEmpty()) {
                            putJsonArray("annotations") {
                                add(buildJsonObject {
                                    put("type", "speech_metadata")
                                    put("style", style)
                                })
                            }
                        }
                    })
                }
            })
        }
        putJsonObject("response_format") {
            put("type", "audio")
            put("mime_type", "audio/l16")
            put("sample_rate", 24_000)
        }
        putJsonObject("generation_config") {
            putJsonArray("speech_config") {
                add(buildJsonObject { put("voice", voice) })
            }
        }
        put("stream", true)
        put("store", false)
    }
    return Request.Builder()
        .url(baseUrl + "/v1beta/interactions")
        .header("x-goog-api-key", key)
        .header("Accept", "text/event-stream")
        .post(body.toString().toSpeechBody())
        .build()
}

/**
 * Gemini 错误对象转语音异常。
 *
 * @param error 错误对象
 * @return 语音异常
 * @author Joker.X
 */
internal fun geminiFailure(error: kotlinx.serialization.json.JsonObject): AiSpeechFailure {
    val status = error.str("status").orEmpty()
    return when (status) {
        "UNAUTHENTICATED", "PERMISSION_DENIED" ->
            AiSpeechFailure(AiSpeechErrorCode.AUTHENTICATION, AiTtsProvider.GEMINI, detail = status)
        "RESOURCE_EXHAUSTED" ->
            AiSpeechFailure(AiSpeechErrorCode.RATE_LIMITED, AiTtsProvider.GEMINI, detail = status)
        else -> AiSpeechFailure(AiSpeechErrorCode.SERVER, AiTtsProvider.GEMINI, detail = status)
    }
}
