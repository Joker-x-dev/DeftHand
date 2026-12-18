package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * DeepSeek 语音识别。
 *
 * 以 multipart 上传整段 WAV，结果位于响应的 `text` 字段。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiDeepSeekAsrClient @Inject constructor(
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
        val baseUrl = settings.deepseekAsr.baseUrl.requireSpeechBaseUrl(asrProvider = PROVIDER)
        if (wav.size > MAX_WAV_BYTES) {
            throw AiSpeechFailure(AiSpeechErrorCode.AUDIO, asrProvider = PROVIDER, detail = "audio_too_large")
        }
        val response = http.json(deepSeekAsrRequest(baseUrl, apiKey, wav))
        if (response["error"] != null) {
            throw AiSpeechFailure(AiSpeechErrorCode.SERVER, asrProvider = PROVIDER, detail = "deepseek_error")
        }
        val text = response.str("text")
            ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "missing_text")
        return text.trim()
    }

    private companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.DEEPSEEK

        /** 录音大小上限。 */
        const val MAX_WAV_BYTES = 8 * 1024 * 1024
    }
}

/**
 * 构造 DeepSeek 语音识别请求。
 *
 * @param baseUrl 服务地址
 * @param key 识别凭据
 * @param wav WAV 录音
 * @return 请求
 * @author Joker.X
 */
internal fun deepSeekAsrRequest(baseUrl: String, key: String, wav: ByteArray): Request {
    val body = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("file", "speech.wav", wav.toRequestBody("audio/wav".toMediaType()))
        .build()
    return Request.Builder()
        .url(baseUrl + "/v1/tools/asr")
        .header("Authorization", "Bearer " + key)
        .post(body)
        .build()
}
