package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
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
 * 豆包语音合成。
 *
 * 走单向流式合成接口，每行一个 JSON 对象：`code` 为 0 表示音频分片，20000000 表示结束，
 * 其余为业务错误。音频固定为 24 kHz 单声道 16 位 PCM。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsDoubaoClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config 豆包连接配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiDoubaoSpeechConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = PROVIDER)
        if (config.legacyAuth && config.appId.isBlank()) {
            throw AiSpeechFailure(AiSpeechErrorCode.CREDENTIALS, PROVIDER, detail = "missing_app_id")
        }
        val baseUrl = config.baseUrl.requireSpeechBaseUrl(ttsProvider = PROVIDER)
        val voice = config.voice.requireSpeechVoice(PROVIDER)
        val decoder = AiSpeechPcmDecoder(onAudio)
        var finished = false
        val resolved = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(ttsProvider = AiTtsProvider.DOUBAO, doubao = config),
        )
        http.read(doubaoTtsRequest(baseUrl, config, apiKey, voice, text, model = resolved.subModelId)) { response ->
            http.readLines(response) { line ->
                val message = AiSpeechJson.parse(line)
                when (val code = message.int("code")) {
                    0 -> message.str("data")?.takeIf { it.isNotEmpty() }?.let { data ->
                        decoder.write(decodeBase64(data, PROVIDER))
                    }
                    FINISH_CODE -> finished = true
                    null -> throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "missing_code")
                    else -> throw AiSpeechFailure(
                        AiSpeechErrorCode.SERVER,
                        PROVIDER,
                        detail = "doubao_error_$code",
                    )
                }
                !finished
            }
        }
        if (!finished) throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, PROVIDER, detail = "truncated")
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.DOUBAO

        /** 结束标记码。 */
        const val FINISH_CODE = 20_000_000
    }
}

/**
 * 构造豆包语音合成请求。
 *
 * @param baseUrl 服务地址
 * @param config 豆包连接配置
 * @param key 播报凭据
 * @param voice 音色
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun doubaoTtsRequest(
    baseUrl: String,
    config: AiDoubaoSpeechConfig,
    key: String,
    voice: String,
    text: String,
    model: String? = config.model.trim().ifEmpty { null },
): Request {
    val body = buildJsonObject {
        putJsonObject("req_params") {
            put("text", text)
            put("speaker", voice)
            if (!model.isNullOrBlank()) put("model", model)
            putJsonObject("audio_params") {
                put("format", "pcm")
                put("sample_rate", 24_000)
            }
        }
    }
    return Request.Builder()
        .url(baseUrl + "/api/v3/tts/unidirectional")
        .doubaoHeaders(config, key, "seed-tts-2.0")
        .post(body.toString().toSpeechBody())
        .build()
}
