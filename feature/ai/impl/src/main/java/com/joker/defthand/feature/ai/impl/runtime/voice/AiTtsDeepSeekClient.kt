package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiDeepSeekSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * DeepSeek 语音合成。
 *
 * 接口直接以响应体返回 PCM 字节流，没有分帧协议；Markdown 过滤由服务端按开关处理。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiTtsDeepSeekClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 合成一段文本。
     *
     * @param config DeepSeek 语音配置
     * @param key 播报凭据
     * @param text 待合成文本
     * @param onAudio PCM 数据回调
     * @author Joker.X
     */
    suspend fun synthesize(
        config: AiDeepSeekSpeechConfig,
        key: String,
        text: String,
        onAudio: (ByteArray) -> Unit,
    ) {
        val apiKey = key.requireSpeechKey(ttsProvider = PROVIDER)
        val baseUrl = config.baseUrl.requireSpeechBaseUrl(ttsProvider = PROVIDER)
        val voice = config.voice.requireSpeechVoice(PROVIDER)
        val decoder = AiSpeechPcmDecoder(onAudio)
        http.read(deepSeekTtsRequest(baseUrl, apiKey, voice, config.filterMarkdown, text)) { response ->
            val source = response.body.source()
            val buffer = ByteArray(READ_CHUNK_BYTES)
            while (true) {
                val read = source.read(buffer)
                if (read < 0) break
                if (read > 0) decoder.write(buffer.copyOf(read))
            }
        }
        decoder.end()
    }

    private companion object {

        /** 播报服务商。 */
        val PROVIDER = AiTtsProvider.DEEPSEEK

        /** 单次读取字节数。 */
        const val READ_CHUNK_BYTES = 8_192
    }
}

/**
 * 构造 DeepSeek 语音合成请求。
 *
 * @param baseUrl 服务地址
 * @param key 播报凭据
 * @param voice 音色
 * @param filterMarkdown 是否由服务端剔除 Markdown 标记
 * @param text 待合成文本
 * @return 请求
 * @author Joker.X
 */
internal fun deepSeekTtsRequest(
    baseUrl: String,
    key: String,
    voice: String,
    filterMarkdown: Boolean,
    text: String,
): Request {
    val body = buildJsonObject {
        put("text", text)
        put("voice_id", voice)
        put("format", "pcm")
        put("filter_markdown", filterMarkdown)
    }
    return Request.Builder()
        .url(baseUrl + "/v1/tools/tts")
        .header("Authorization", "Bearer " + key)
        .post(body.toString().toSpeechBody())
        .build()
}
