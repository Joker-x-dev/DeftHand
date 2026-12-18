package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiOpenAiAsrConfig
import com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OpenAI 兼容语音客户端。
 *
 * 语音合成走 `/audio/speech` 接口，音频由响应体直接返回；音频转写走 `/audio/transcriptions`
 * multipart 接口，上传整段 WAV 并读取 `text` 字段。请求地址、模型、音色、语速、风格与语言
 * 全部取自当前保存的配置，实例按服务根地址拼接接口路径。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiOpenAiSpeechClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config OpenAI 兼容合成配置
     * @param key API Key
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiOpenAiTtsConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE)
        val decoder = AiSpeechPcmDecoder(onAudio)
        http.read(openAiCompatibleTtsRequest(config, apiKey, text)) { response ->
            validateOpenAiAudioContentType(response.header("Content-Type"))
            val source = response.body.source()
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                if (read > 0) decoder.write(buffer.copyOf(read))
            }
        }
        decoder.end()
    }

    /**
     * 识别一段录音。
     *
     * @param config OpenAI 兼容识别配置
     * @param key API Key
     * @param wav WAV 录音
     * @return 识别文本
     * @author Joker.X
     */
    suspend fun recognize(config: AiOpenAiAsrConfig, key: String, wav: ByteArray): String {
        val apiKey = key.requireSpeechKey(asrProvider = AiAsrProvider.OPENAI_COMPATIBLE)
        return openAiCompatibleAsrTranscript(http.json(openAiCompatibleAsrRequest(config, apiKey, wav)))
    }

    private companion object {

        /** 单次读取字节数。 */
        const val COPY_BUFFER_BYTES = 8_192
    }
}

/**
 * 构造 OpenAI 兼容语音合成请求。
 *
 * 模型标识使用开放字符串，语速仅在非默认值时发送，朗读风格仅在当前模型支持时发送。
 *
 * @param config 合成配置
 * @param key API Key
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun openAiCompatibleTtsRequest(
    config: AiOpenAiTtsConfig,
    key: String,
    text: String,
): Request {
    val resolved = AiSpeechModelCatalog.resolveTts(
        AiSpeechSettings(ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE, openaiTts = config),
    )
    val body = buildJsonObject {
        put("model", resolved.modelId)
        put("input", text)
        put("voice", config.voice.trim())
        put("response_format", "pcm")
        if (config.speed != 1f) put("speed", config.speed.toDouble())
        if (resolved.capabilities.supportsStyle && config.instructions.isNotBlank()) {
            put("instructions", config.instructions.trim())
        }
    }
    return Request.Builder()
        .url(speechBaseUrl(config.baseUrl) + "/audio/speech")
        .header("Authorization", "Bearer " + key.trim())
        .post(body.toString().toSpeechBody())
        .build()
}

/**
 * 校验 OpenAI 兼容语音合成响应类型，避免把错误报文当音频播放。
 *
 * @param contentType 响应类型
 * @throws AiSpeechFailure JSON 或文本错误响应时
 * @author Joker.X
 */
internal fun validateOpenAiAudioContentType(contentType: String?) {
    val normalized = contentType?.trim().orEmpty()
    if (normalized.startsWith("application/json", ignoreCase = true) ||
        normalized.startsWith("text/", ignoreCase = true)
    ) {
        throw AiSpeechFailure(
            AiSpeechErrorCode.SERVER,
            AiTtsProvider.OPENAI_COMPATIBLE,
            detail = "openai_tts_error_payload",
        )
    }
}

/**
 * 构造 OpenAI 兼容音频转写请求。
 *
 * @param config 转写配置
 * @param key API Key
 * @param wav WAV 录音
 * @return 请求
 * @throws AiSpeechFailure 录音超过接口体积上限时
 * @author Joker.X
 */
internal fun openAiCompatibleAsrRequest(
    config: AiOpenAiAsrConfig,
    key: String,
    wav: ByteArray,
): Request {
    if (wav.size > MAX_OPENAI_ASR_BYTES) {
        throw AiSpeechFailure(
            AiSpeechErrorCode.AUDIO,
            asrProvider = AiAsrProvider.OPENAI_COMPATIBLE,
            detail = "audio_too_large",
        )
    }
    val body = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("file", "speech.wav", wav.toRequestBody("audio/wav".toMediaType()))
        .addFormDataPart("model", config.model.trim())
        .addFormDataPart("response_format", "json")
        .apply {
            config.language.trim().takeIf { it.isNotEmpty() }?.let { language ->
                addFormDataPart("language", language)
            }
        }
        .build()
    return Request.Builder()
        .url(speechBaseUrl(config.baseUrl) + "/audio/transcriptions")
        .header("Authorization", "Bearer " + key.trim())
        .post(body)
        .build()
}

/**
 * 读取 OpenAI 兼容音频转写响应文本。
 *
 * @param response 响应 JSON
 * @return 去除首尾空白的识别文本
 * @throws AiSpeechFailure 响应带错误或缺少文本字段时
 * @author Joker.X
 */
internal fun openAiCompatibleAsrTranscript(response: JsonObject): String {
    val error = response["error"]
    if (error != null && error !is JsonNull) {
        throw AiSpeechFailure(
            AiSpeechErrorCode.SERVER,
            asrProvider = AiAsrProvider.OPENAI_COMPATIBLE,
            detail = "openai_asr_error",
        )
    }
    val text = (response["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?: throw AiSpeechFailure(
            AiSpeechErrorCode.PROTOCOL,
            asrProvider = AiAsrProvider.OPENAI_COMPATIBLE,
            detail = "missing_text",
        )
    return text.trim()
}

/** 音频转写录音体积上限。 */
private const val MAX_OPENAI_ASR_BYTES = 25 * 1024 * 1024
