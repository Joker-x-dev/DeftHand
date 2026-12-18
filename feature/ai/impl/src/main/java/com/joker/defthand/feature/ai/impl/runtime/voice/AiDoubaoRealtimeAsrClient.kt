package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 豆包流式语音识别。
 *
 * 二进制帧协议承载配置与音频：首帧声明采样格式与断句窗口，后续帧持续上传 PCM，服务端按窗口
 * 返回临时文本与确定文本。确定句子出现时视为用户说完，与自动发送联动。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiDoubaoRealtimeAsrClient @Inject constructor(
    private val http: AiSpeechHttp,
) {

    /**
     * 执行一次流式识别。
     *
     * @param settings 语音设置
     * @param key 识别凭据
     * @param frames 录音分片通道
     * @param onPartial 实时文本回调
     * @param onEndpoint 服务端断句回调
     * @return 最终识别文本
     * @author Joker.X
     */
    suspend fun recognize(
        settings: AiSpeechSettings,
        key: String,
        frames: ReceiveChannel<ByteArray>,
        onPartial: (String) -> Unit,
        onEndpoint: () -> Unit,
    ): String = withTimeout(IDENTIFY_TIMEOUT_MS) {
        val config = settings.doubaoAsr
        val resolved = AiSpeechModelCatalog.resolveAsr(settings.copy(asrProvider = AiAsrProvider.DOUBAO))
        val apiKey = key.requireSpeechKey(asrProvider = PROVIDER)
        if (config.legacyAuth && config.appId.isBlank()) {
            throw AiSpeechFailure(AiSpeechErrorCode.CREDENTIALS, asrProvider = PROVIDER, detail = "missing_app_id")
        }
        val baseUrl = config.baseUrl.requireSpeechBaseUrl(asrProvider = PROVIDER)
        val request = Request.Builder()
            .url(baseUrl.toWebSocketUrl() + "/api/v3/sauc/bigmodel_async")
            .doubaoHeaders(config, apiKey, AiSpeechModelCatalog.DEFAULT_DOUBAO_ASR_RESOURCE_ID)
            .build()
        AiSpeechSocket(http, request, typed = true).use { socket ->
            socket.awaitReady()
            socket.binary(AiDoubaoAsrCodec.configuration(configuration(settings, resolved.modelId)))
            coroutineScope {
                val sender = launch {
                    var pending: ByteArray? = null
                    for (audio in frames) {
                        pending?.let { frame -> socket.binary(AiDoubaoAsrCodec.audio(frame, false)) }
                        pending = audio
                    }
                    socket.binary(AiDoubaoAsrCodec.audio(pending ?: byteArrayOf(), true))
                }
                var text = ""
                var endpointSent = false
                try {
                    for (frame in socket.frames) {
                        if (!frame.binary) continue
                        val message = AiDoubaoAsrCodec.decode(frame.bytes)
                        val result = message.body.obj("result")
                        result?.str("text")?.let { value ->
                            text = value
                            onPartial(value)
                        }
                        val definite = result?.arr("utterances")
                            ?.any { utterance -> (utterance as? kotlinx.serialization.json.JsonObject)?.bool("definite") == true }
                            ?: false
                        if (definite && !endpointSent && settings.autoSendOnPause) {
                            endpointSent = true
                            onEndpoint()
                        }
                        if (message.final) return@coroutineScope text.trim()
                    }
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "truncated")
                } finally {
                    sender.cancel()
                }
            }
        }
    }

    /**
     * 构造会话配置。
     *
     * @param settings 语音设置
     * @return 配置 JSON
     * @author Joker.X
     */
    private fun configuration(settings: AiSpeechSettings, modelName: String): String = buildJsonObject {
        putJsonObject("user") { put("uid", UUID.randomUUID().toString()) }
        putJsonObject("audio") {
            put("format", "pcm")
            put("codec", "raw")
            put("rate", SAMPLE_RATE)
            put("bits", 16)
            put("channel", 1)
        }
        putJsonObject("request") {
            put("model_name", modelName)
            put("result_type", "full")
            put("enable_nonstream", true)
            put("show_utterances", true)
            put("end_window_size", settings.autoSendSilenceMs)
            put("enable_itn", true)
            put("enable_punc", true)
        }
    }.toString()

    private companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.DOUBAO

        /** 上传采样率。 */
        const val SAMPLE_RATE = 16_000

        /** 单次识别超时毫秒数。 */
        const val IDENTIFY_TIMEOUT_MS = 120_000L
    }
}
