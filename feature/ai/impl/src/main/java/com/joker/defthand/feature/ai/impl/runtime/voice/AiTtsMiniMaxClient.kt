package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiMiniMaxSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MiniMax 语音合成。
 *
 * 通过流式接口获取十六进制编码的 PCM 分片；末包携带整段聚合音频，只按状态码结束，
 * 不重复播放聚合音频。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsMiniMaxClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config MiniMax 合成配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiMiniMaxSpeechConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = PROVIDER)
        val baseUrl = config.baseUrl.requireSpeechBaseUrl(ttsProvider = PROVIDER)
        val voice = config.voice.requireSpeechVoice(PROVIDER)
        if (config.speed !in MIN_SPEED..MAX_SPEED) {
            throw AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, PROVIDER, detail = "invalid_speed")
        }
        val decoder = AiSpeechPcmDecoder(onAudio)
        var completed = false
        val resolved = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(ttsProvider = AiTtsProvider.MINIMAX, minimax = config),
        )
        http.read(minimaxTtsRequest(baseUrl, apiKey, resolved.modelId, voice, config.speed, text)) { response ->
            http.readEvents(response) { _, data ->
                if (data.isBlank() || data == "[DONE]") return@readEvents true
                val message = AiSpeechJson.parse(data)
                val statusCode = message.obj("base_resp")?.int("status_code")
                    ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "missing_status")
                if (statusCode != 0) throw minimaxFailure(statusCode)
                val payload = message.obj("data")
                    ?: throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "missing_data")
                when (payload.int("status")) {
                    1 -> payload.str("audio")?.takeIf { it.isNotEmpty() }?.let { audio ->
                        decoder.write(decodeHexAudio(audio))
                    }
                    2 -> completed = true
                    else -> throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "invalid_status")
                }
                !completed
            }
        }
        if (!completed) throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "truncated")
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.MINIMAX

        /** 语速下限。 */
        const val MIN_SPEED = 0.5f

        /** 语速上限。 */
        const val MAX_SPEED = 2f
    }
}

/**
 * 构造 MiniMax 语音合成请求。
 *
 * @param baseUrl 服务地址
 * @param key 播报凭据
 * @param model 模型标识
 * @param voice 音色
 * @param speed 语速
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun minimaxTtsRequest(
    baseUrl: String,
    key: String,
    model: String,
    voice: String,
    speed: Float,
    text: String,
): Request {
    val body = buildJsonObject {
        put("model", model)
        put("text", text)
        put("stream", true)
        putJsonObject("stream_options") { put("exclude_aggregated_audio", true) }
        putJsonObject("voice_setting") {
            put("voice_id", voice)
            put("speed", speed)
            put("vol", 1)
            put("pitch", 0)
        }
        putJsonObject("audio_setting") {
            put("format", "pcm")
            put("sample_rate", 24_000)
            put("channel", 1)
        }
        put("text_normalization_mode", "basic")
    }
    return Request.Builder()
        .url(baseUrl + "/v1/t2a_v2")
        .header("Authorization", "Bearer " + key)
        .header("Accept", "text/event-stream")
        .post(body.toString().toSpeechBody())
        .build()
}

/**
 * 十六进制音频解码。
 *
 * @param value 十六进制文本
 * @return 音频字节
 * @author Joker.X
 */
internal fun decodeHexAudio(value: String): ByteArray {
    if (value.length % 2 != 0) {
        throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, AiTtsProvider.MINIMAX, detail = "odd_hex")
    }
    return ByteArray(value.length / 2) { index ->
        val high = value[index * 2].digitToIntOrNull(16)
        val low = value[index * 2 + 1].digitToIntOrNull(16)
        if (high == null || low == null) {
            throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, AiTtsProvider.MINIMAX, detail = "invalid_hex")
        }
        ((high shl 4) or low).toByte()
    }
}

/**
 * MiniMax 业务错误码转语音异常。
 *
 * @param code 业务错误码
 * @return 语音异常
 * @author Joker.X
 */
internal fun minimaxFailure(code: Int): AiSpeechFailure = when (code) {
    1001 -> AiSpeechFailure(AiSpeechErrorCode.TIMEOUT, AiTtsProvider.MINIMAX, detail = "minimax_$code")
    1002, 1039 -> AiSpeechFailure(AiSpeechErrorCode.RATE_LIMITED, AiTtsProvider.MINIMAX, detail = "minimax_$code")
    1004 -> AiSpeechFailure(AiSpeechErrorCode.AUTHENTICATION, AiTtsProvider.MINIMAX, detail = "minimax_$code")
    1042, 2013 -> AiSpeechFailure(AiSpeechErrorCode.CONFIGURATION, AiTtsProvider.MINIMAX, detail = "minimax_$code")
    else -> AiSpeechFailure(AiSpeechErrorCode.SERVER, AiTtsProvider.MINIMAX, detail = "minimax_$code")
}
