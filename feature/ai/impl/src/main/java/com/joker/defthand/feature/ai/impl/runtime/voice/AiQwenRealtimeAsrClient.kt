package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Request
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 千问实时语音识别。
 *
 * 通过实时会话接口上传 PCM 分片，服务端按静音断句并返回逐句文本；断句时长与「停顿后自动发送」
 * 设置共用同一个值，用户可感知的停顿阈值与自动发送时机一致。
 *
 * @param http 语音 HTTP 客户端
 * @author Joker.X
 */
@Singleton
internal class AiQwenRealtimeAsrClient @Inject constructor(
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
        val apiKey = key.requireSpeechKey(asrProvider = PROVIDER)
        val endpoint = settings.qwenAsr.endpoint().requireSpeechBaseUrl(asrProvider = PROVIDER)
        val model = AiSpeechModelCatalog.resolveAsr(
            settings.copy(asrProvider = AiAsrProvider.QWEN_REALTIME),
        ).modelId.ifBlank { AiSpeechModelCatalog.DEFAULT_QWEN_ASR_REALTIME_MODEL }
        val request = Request.Builder()
            .url(endpoint.toWebSocketUrl() + "/api-ws/v1/realtime?model=" + model)
            .header("Authorization", "Bearer " + apiKey)
            .build()
        AiSpeechSocket(http, request).use { socket ->
            socket.awaitReady()
            socket.text(sessionUpdate(settings))
            coroutineScope {
                val transcript = QwenTranscript()
                var sender: kotlinx.coroutines.Job? = null
                var endpointSent = false
                try {
                    for (bytes in socket.messages) {
                        val message = AiSpeechJson.parse(bytes.toString(Charsets.UTF_8))
                        when (message.str("type")) {
                            "session.updated" -> if (sender == null) {
                                sender = launch {
                                    for (audio in frames) socket.text(audioAppend(audio))
                                    socket.text(event("session.finish"))
                                }
                            }
                            "conversation.item.input_audio_transcription.text",
                            "conversation.item.input_audio_transcription.completed",
                            -> {
                                onPartial(transcript.accept(message))
                                val completed = message.str("type")?.endsWith(".completed") == true
                                if (completed && !endpointSent && settings.autoSendOnPause &&
                                    transcript.result().isNotBlank()
                                ) {
                                    endpointSent = true
                                    onEndpoint()
                                }
                            }
                            "session.finished" -> return@coroutineScope transcript.result()
                            "error",
                            "conversation.item.input_audio_transcription.failed",
                            -> throw AiSpeechFailure(
                                AiSpeechErrorCode.SERVER,
                                asrProvider = PROVIDER,
                                detail = message.str("type").orEmpty(),
                            )
                        }
                    }
                    throw AiSpeechFailure(AiSpeechErrorCode.PROTOCOL, asrProvider = PROVIDER, detail = "truncated")
                } finally {
                    sender?.cancel()
                }
            }
        }
    }

    /**
     * 构造会话配置事件。
     *
     * @param settings 语音设置
     * @return 事件 JSON
     * @author Joker.X
     */
    private fun sessionUpdate(settings: AiSpeechSettings): String {
        val transcription = buildJsonObject {
            settings.qwenLanguage().takeIf { it.isNotBlank() }?.let { put("language", it) }
        }
        val session = buildJsonObject {
            put("input_audio_format", "pcm")
            put("sample_rate", SAMPLE_RATE)
            put("input_audio_transcription", transcription)
            put("turn_detection", buildJsonObject {
                put("type", "server_vad")
                put("threshold", 0.2)
                put("silence_duration_ms", settings.autoSendSilenceMs)
            })
        }
        return buildJsonObject {
            put("type", "session.update")
            put("event_id", UUID.randomUUID().toString())
            put("session", session)
        }.toString()
    }

    /**
     * 构造音频追加事件。
     *
     * @param audio PCM 分片
     * @return 事件 JSON
     * @author Joker.X
     */
    private fun audioAppend(audio: ByteArray): String = buildJsonObject {
        put("type", "input_audio_buffer.append")
        put("event_id", UUID.randomUUID().toString())
        put("audio", Base64.getEncoder().encodeToString(audio))
    }.toString()

    /**
     * 构造无负载事件。
     *
     * @param type 事件类型
     * @return 事件 JSON
     * @author Joker.X
     */
    private fun event(type: String): String = buildJsonObject {
        put("type", type)
        put("event_id", UUID.randomUUID().toString())
    }.toString()

    private companion object {

        /** 识别服务商。 */
        val PROVIDER = AiAsrProvider.QWEN_REALTIME

        /** 上传采样率。 */
        const val SAMPLE_RATE = 16_000

        /** 单次识别超时毫秒数。 */
        const val IDENTIFY_TIMEOUT_MS = 120_000L
    }
}

/**
 * 千问识别文本累积。
 *
 * 预览事件携带同一句的替换快照，已完成句不能被迟到的预览覆盖，因此按条目标识合并。
 *
 * @author Joker.X
 */
internal class QwenTranscript {

    /** 条目文本。 */
    private val items = linkedMapOf<String, String>()

    /** 已完成条目。 */
    private val completed = mutableSetOf<String>()

    /**
     * 接受一个识别事件。
     *
     * @param message 事件 JSON
     * @return 合并后的文本
     * @author Joker.X
     */
    fun accept(message: kotlinx.serialization.json.JsonObject): String {
        val id = message.str("item_id").orEmpty()
        when (message.str("type")) {
            "conversation.item.input_audio_transcription.text" -> if (id !in completed) {
                items[id] = message.str("text").orEmpty() + message.str("stash").orEmpty()
            }
            "conversation.item.input_audio_transcription.completed" -> {
                items[id] = message.str("transcript").orEmpty()
                completed += id
            }
        }
        return items.values.joinToString("")
    }

    /**
     * 最终识别文本。
     *
     * @return 已完成条目拼接结果
     * @author Joker.X
     */
    fun result(): String = items.filterKeys { it in completed }.values.joinToString("").trim()
}
