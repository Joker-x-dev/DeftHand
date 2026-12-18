package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiMimoTtsConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechDefaults
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MiMo 语音合成。
 *
 * 走对话补全形态的流式音频接口：助手内容为朗读正文，用户内容只控制风格；
 * 音频分片位于 `choices[0].delta.audio.data`，以 `finish_reason` 判定结束。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsMimoClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config MiMo 语音配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiMimoTtsConfig,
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
            AiSpeechSettings(ttsProvider = AiTtsProvider.MIMO, mimoTts = config),
        )
        http.read(mimoTtsRequest(baseUrl, apiKey, voice, style, text, model = resolved.modelId)) { response ->
            http.readEvents(response) { _, data ->
                if (data.isBlank() || data == "[DONE]") return@readEvents true
                val message = AiSpeechJson.parse(data)
                if (message["error"] != null) {
                    throw AiSpeechFailure(AiSpeechErrorCode.SERVER, PROVIDER, detail = "mimo_error")
                }
                val choice = message.arr("choices")?.objAt(0)
                    ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "missing_choices")
                val finishReason = choice.str("finish_reason")
                when (finishReason) {
                    null, "stop" -> Unit
                    "length" -> throw AiSpeechFailure(AiSpeechErrorCode.SERVER, PROVIDER, detail = "length")
                    "content_filter" -> throw AiSpeechFailure(AiSpeechErrorCode.SERVER, PROVIDER, detail = "filtered")
                    else -> throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = finishReason)
                }
                val encoded = choice.obj("delta")?.obj("audio")?.str("data")
                if (!encoded.isNullOrEmpty()) decoder.write(decodeBase64(encoded, PROVIDER))
                completed = finishReason == "stop"
                !completed
            }
        }
        if (!completed) throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "truncated")
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.MIMO
    }
}

/**
 * 构造 MiMo 语音合成请求。
 *
 * @param baseUrl 服务地址
 * @param key 播报凭据
 * @param voice 音色
 * @param style 朗读风格，空字符串表示不设置
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun mimoTtsRequest(
    baseUrl: String,
    key: String,
    voice: String,
    style: String,
    text: String,
    model: String = AiSpeechDefaults.MIMO_TTS_MODEL,
): Request {
    val messages = buildJsonArray {
        if (style.isNotEmpty()) {
            add(buildJsonObject {
                put("role", "user")
                put("content", style)
            })
        }
        add(buildJsonObject {
            put("role", "assistant")
            put("content", text)
        })
    }
    val body = buildJsonObject {
        put("model", model)
        put("messages", messages)
        put("stream", true)
        putJsonObject("audio") {
            put("format", "pcm16")
            put("voice", voice)
        }
    }
    return Request.Builder()
        .url(baseUrl + "/chat/completions")
        .header("Authorization", "Bearer " + key)
        .header("Accept", "text/event-stream")
        .post(body.toString().toSpeechBody())
        .build()
}
