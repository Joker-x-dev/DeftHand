package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiQwenSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 千问语音合成。
 *
 * 通过多模态生成接口的 SSE 流式响应获取音频分片；音频与结束标记都在 `output` 中，
 * 错误以事件内的 `code` 或 `status_code` 返回。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsQwenClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config 千问连接配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiQwenSpeechConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = PROVIDER)
        val endpoint = config.endpoint().requireSpeechBaseUrl(ttsProvider = PROVIDER)
        val voice = config.voice.requireSpeechVoice(PROVIDER)
        val resolved = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN, qwen = config),
        )
        val decoder = AiSpeechPcmDecoder(onAudio)
        var finished = false
        http.read(qwenTtsRequest(endpoint, apiKey, voice, text, model = resolved.modelId)) { response ->
            http.readEvents(response) { _, data ->
                if (data.isBlank() || data == "[DONE]") return@readEvents true
                val message = AiSpeechJson.parse(data)
                val status = message.int("status_code")
                if (!message.str("code").isNullOrBlank() || (status != null && status != 200)) {
                    throw AiSpeechFailure(AiSpeechErrorCode.SERVER, PROVIDER, detail = "qwen_error")
                }
                val output = message.obj("output")
                val audio = output?.obj("audio")?.str("data")
                if (!audio.isNullOrEmpty()) {
                    decoder.write(decodeBase64(audio, PROVIDER))
                }
                finished = output?.str("finish_reason") == "stop"
                !finished
            }
        }
        if (!finished) throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "truncated")
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.QWEN
    }
}

/**
 * 构造千问语音合成请求。
 *
 * @param endpoint 服务地址
 * @param key 播报凭据
 * @param voice 音色
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun qwenTtsRequest(
    endpoint: String,
    key: String,
    voice: String,
    text: String,
    model: String = AiSpeechModelCatalog.DEFAULT_QWEN_TTS_MODEL,
): Request {
    val body = buildJsonObject {
        put("model", model)
        putJsonObject("input") {
            put("text", text)
            put("voice", voice)
            put("language_type", "Auto")
        }
    }
    return Request.Builder()
        .url(endpoint + "/api/v1/services/aigc/multimodal-generation/generation")
        .header("Authorization", "Bearer " + key)
        .header("X-DashScope-SSE", "enable")
        .post(body.toString().toSpeechBody())
        .build()
}

/**
 * Base64 解码音频分片。
 *
 * @param value Base64 文本
 * @param provider 播报服务商
 * @return 音频字节
 * @author Joker.X
 */
internal fun decodeBase64(value: String, provider: AiTtsProvider): ByteArray =
    runCatching { Base64.getDecoder().decode(value) }.getOrElse {
        throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, provider, detail = "invalid_base64")
    }
