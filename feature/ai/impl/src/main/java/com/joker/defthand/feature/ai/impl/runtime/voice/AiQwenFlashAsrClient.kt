package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 千问短音频识别。
 *
 * 录音结束后整段上传到兼容接口，由服务端一次返回文本，适用于没有实时断句需求的场景。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiQwenFlashAsrClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 识别一段录音。
     *
     * @param settings 语音设置
     * @param key 识别凭据
     * @param wav WAV 录音
     * @return 识别文本
     * @author Joker.X
     */
    suspend fun recognize(settings: AiSpeechSettings, key: String, wav: ByteArray): String {
        val apiKey = key.requireSpeechKey(asrProvider = PROVIDER)
        val endpoint = settings.qwenAsr.endpoint().requireSpeechBaseUrl(asrProvider = PROVIDER)
        if (wav.size > MAX_WAV_BYTES) {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = PROVIDER, detail = "audio_too_large")
        }
        val model = AiSpeechModelCatalog.resolveAsr(
            settings.copy(asrProvider = AiAsrProvider.QWEN_FLASH),
        ).modelId.ifBlank { AiSpeechModelCatalog.DEFAULT_QWEN_ASR_FLASH_MODEL }
        val language = settings.qwenLanguage().ifBlank {
            settings.recognitionLanguage.toRecognitionLocale()
        }
        val response = http.json(
            qwenFlashAsrRequest(endpoint, apiKey, language, wav, model = model),
        )
        val content = response.arr("choices")?.objAt(0)?.obj("message")?.str("content")
            ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_content")
        return content.trim()
    }

    private companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.QWEN_FLASH

        /** 录音大小上限。 */
        const val MAX_WAV_BYTES = 10 * 1024 * 1024
    }
}

/**
 * 构造千问短音频识别请求。
 *
 * @param endpoint 服务地址
 * @param key 识别凭据
 * @param language 语言标签，空字符串表示自动
 * @param wav WAV 录音
 * @param model 识别模型标识
 * @return 请求
 * @author Joker.X
 */
internal fun qwenFlashAsrRequest(
    endpoint: String,
    key: String,
    language: String,
    wav: ByteArray,
    model: String = AiSpeechModelCatalog.DEFAULT_QWEN_ASR_FLASH_MODEL,
): Request {
    val audio = buildJsonObject {
        put("type", "input_audio")
        putJsonObject("input_audio") {
            put("data", "data:audio/wav;base64," + Base64.getEncoder().encodeToString(wav))
        }
    }
    val body = buildJsonObject {
        put("model", model.ifBlank { AiSpeechModelCatalog.DEFAULT_QWEN_ASR_FLASH_MODEL })
        put("stream", false)
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("content", buildJsonArray { add(audio) })
            })
        })
        putJsonObject("asr_options") {
            put("enable_itn", true)
            if (language.isNotBlank()) put("language", language)
        }
    }
    return Request.Builder()
        .url(endpoint + "/compatible-mode/v1/chat/completions")
        .header("Authorization", "Bearer " + key)
        .post(body.toString().toSpeechBody())
        .build()
}
