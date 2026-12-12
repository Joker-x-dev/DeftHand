package com.joker.defthand.feature.ai.impl.runtime.voice

import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import okhttp3.Request
import okio.Buffer
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.completed

/**
 * 识别请求构造测试。
 *
 * 覆盖千问短音频、MiMo 与 DeepSeek 整段识别的端点、模型、语言与音频编码；三家协议互不相同，
 * 服务商切换必须命中各自实现。
 *
 * @author Joker.X
 */
class AiSpeechAsrRequestTest {

    /** 千问短音频使用兼容接口与 WAV data URL。 */
    @Test
    fun `千问短音频识别请求`() {
        val wav = byteArrayOf(1, 2, 3)
        val request = qwenFlashAsrRequest(
            "https://dashscope.aliyuncs.com",
            "key",
            "zh-CN",
            wav,
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
            request.url.toString(),
        )
        assertEquals("Bearer key", request.header("Authorization"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("qwen3-asr-flash", json.str("model"))
        assertEquals("zh-CN", json.obj("asr_options")?.str("language"))
        val data = json.arr("messages")?.objAt(0)?.arr("content")?.objAt(0)
            ?.obj("input_audio")?.str("data")
        assertEquals("data:audio/wav;base64," + Base64.getEncoder().encodeToString(wav), data)
    }

    /** MiMo 使用对话补全形态并携带识别语言。 */
    @Test
    fun `MiMo 识别请求`() {
        val request = mimoAsrRequest("https://api.xiaomimimo.com/v1", "key", "zh", byteArrayOf(1))
        assertEquals("https://api.xiaomimimo.com/v1/chat/completions", request.url.toString())
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("mimo-v2.5-asr", json.str("model"))
        assertEquals("zh", json.obj("asr_options")?.str("language"))
        assertTrue(json.bool("stream") == false)
    }

    /** DeepSeek 使用 multipart 上传 WAV。 */
    @Test
    fun `DeepSeek 识别请求`() {
        val request = deepSeekAsrRequest("https://api.deepseek.com", "key", byteArrayOf(1, 2))
        assertEquals("https://api.deepseek.com/v1/tools/asr", request.url.toString())
        assertEquals("Bearer key", request.header("Authorization"))
        assertTrue(request.body?.contentType().toString().orEmpty().startsWith("multipart/form-data"))
        val text = request.bodyText()
        assertTrue(text.contains("name=\"file\""))
        assertTrue(text.contains("speech.wav"))
    }

    /** 千问识别文本按条目合并，已完成句不被迟到的预览覆盖。 */
    @Test
    fun `千问识别文本合并`() {
        val transcript = QwenTranscript()
        transcript.accept(
            AiSpeechJson.parse(
                "{\"type\":\"conversation.item.input_audio_transcription.text\"," +
                    "\"item_id\":\"a\",\"text\":\"你好\",\"stash\":\"世界\"}",
            ),
        )
        assertEquals(
            "你好世界。",
            transcript.accept(
                AiSpeechJson.parse(
                    "{\"type\":\"conversation.item.input_audio_transcription.completed\"," +
                        "\"item_id\":\"a\",\"transcript\":\"你好世界。\"}",
                ),
            ),
        )
        transcript.accept(
            AiSpeechJson.parse(
                "{\"type\":\"conversation.item.input_audio_transcription.text\"," +
                    "\"item_id\":\"a\",\"text\":\"迟到\",\"stash\":\"\"}",
            ),
        )
        assertEquals("你好世界。", transcript.result())
    }
}

/**
 * 读取请求体文本。
 *
 * @return 请求体 UTF-8 文本
 * @author Joker.X
 */
private fun Request.bodyText(): String {
    val body = requireNotNull(body) { "request body is required" }
    val sink = Buffer()
    body.writeTo(sink)
    return sink.readUtf8()
}
