package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechDefaults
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
 * MiMo 语音识别。
 *
 * 以对话补全形态上传整段 WAV，识别语言取自 MiMo 配置，结果位于第一条候选消息的正文。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiMimoAsrClient @Inject constructor(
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
        val baseUrl = settings.mimoAsr.baseUrl.requireSpeechBaseUrl(asrProvider = PROVIDER)
        if (wav.size > MAX_WAV_BYTES) {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = PROVIDER, detail = "audio_too_large")
        }
        val model = AiSpeechModelCatalog.resolveAsr(
            settings.copy(asrProvider = AiAsrProvider.MIMO),
        ).modelId.ifBlank { AiSpeechDefaults.MIMO_ASR_MODEL }
        val response = http.json(
            mimoAsrRequest(baseUrl, apiKey, settings.mimoAsr.language.apiId, wav, model = model),
        )
        if (response["error"] != null) {
            throw AiSpeechFailure(AiSpeechErrorCode.SERVER, asrProvider = PROVIDER, detail = "mimo_error")
        }
        val choice = response.arr("choices")?.objAt(0)
            ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_choices")
        when (choice.str("finish_reason")) {
            "stop" -> Unit
            "length" -> throw AiSpeechFailure(AiSpeechErrorCode.SERVER, asrProvider = PROVIDER, detail = "length")
            "content_filter" -> throw AiSpeechFailure(
                AiSpeechErrorCode.SERVER,
                asrProvider = PROVIDER,
                detail = "filtered",
            )
            else -> throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "invalid_finish")
        }
        val content = choice.obj("message")?.str("content")
            ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_content")
        return content.trim()
    }

    private companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.MIMO

        /** 录音大小上限。 */
        const val MAX_WAV_BYTES = 10 * 1024 * 1024
    }
}

/**
 * 构造 MiMo 语音识别请求。
 *
 * @param baseUrl 服务地址
 * @param key 识别凭据
 * @param language 识别语言标识
 * @param wav WAV 录音
 * @param model 识别模型标识
 * @return 请求
 * @author Joker.X
 */
internal fun mimoAsrRequest(
    baseUrl: String,
    key: String,
    language: String,
    wav: ByteArray,
    model: String = AiSpeechDefaults.MIMO_ASR_MODEL,
): Request {
    val audio = buildJsonObject {
        put("type", "input_audio")
        putJsonObject("input_audio") {
            put("data", "data:audio/wav;base64," + Base64.getEncoder().encodeToString(wav))
        }
    }
    val body = buildJsonObject {
        put("model", model.ifBlank { AiSpeechDefaults.MIMO_ASR_MODEL })
        put("stream", false)
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("content", buildJsonArray { add(audio) })
            })
        })
        putJsonObject("asr_options") { put("language", language) }
    }
    return Request.Builder()
        .url(baseUrl + "/chat/completions")
        .header("Authorization", "Bearer " + key)
        .post(body.toString().toSpeechBody())
        .build()
}
