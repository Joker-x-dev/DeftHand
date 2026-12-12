package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiMiniMaxTtsModel
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okhttp3.Request
import okio.Buffer
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 播报请求构造测试。
 *
 * 覆盖六家服务商的端点、鉴权头、模型、音色与音频参数；服务商切换时必须打到各自的协议，
 * 不能复用同一套报文。
 *
 * @author Joker.X
 */
class AiSpeechTtsRequestTest {

    /** 千问使用多模态生成接口与 SSE 开关。 */
    @Test
    fun `千问播报请求`() {
        val request = qwenTtsRequest("https://dashscope.aliyuncs.com", "key", "Cherry", "你好")
        assertEquals(
            "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation",
            request.url.toString(),
        )
        assertEquals("Bearer key", request.header("Authorization"))
        assertEquals("enable", request.header("X-DashScope-SSE"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("qwen3-tts-flash", json.str("model"))
        assertEquals("你好", json.obj("input")?.str("text"))
        assertEquals("Cherry", json.obj("input")?.str("voice"))
    }

    /** 豆包新版本使用单一 API Key。 */
    @Test
    fun `豆包播报请求`() {
        val request = doubaoTtsRequest(
            "https://openspeech.bytedance.com",
            AiDoubaoSpeechConfig(),
            "key",
            "zh_female_vv",
            "你好",
        )
        assertEquals("https://openspeech.bytedance.com/api/v3/tts/unidirectional", request.url.toString())
        assertEquals("key", request.header("X-Api-Key"))
        assertEquals("seed-tts-2.0", request.header("X-Api-Resource-Id"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("你好", json.obj("req_params")?.str("text"))
        assertEquals("zh_female_vv", json.obj("req_params")?.str("speaker"))
    }

    /** 豆包旧版鉴权改用应用 ID 与访问密钥。 */
    @Test
    fun `豆包旧版鉴权请求`() {
        val config = AiDoubaoSpeechConfig(legacyAuth = true, appId = "app")
        val request = doubaoTtsRequest("https://openspeech.bytedance.com", config, "key", "voice", "hi")
        assertEquals("app", request.header("X-Api-App-Key"))
        assertEquals("key", request.header("X-Api-Access-Key"))
        assertNull(request.header("X-Api-Key"))
    }

    /** Gemini 使用交互接口与 L16 音频参数。 */
    @Test
    fun `Gemini 播报请求`() {
        val request = geminiTtsRequest(
            "https://generativelanguage.googleapis.com",
            "key",
            "gemini-3.8-flash-tts",
            "Kore",
            "温柔",
            "你好",
        )
        assertEquals("https://generativelanguage.googleapis.com/v1beta/interactions", request.url.toString())
        assertEquals("key", request.header("x-goog-api-key"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("gemini-3.8-flash-tts", json.str("model"))
        val content = json.arr("input")?.objAt(0)?.arr("content")?.objAt(0)
        assertEquals("你好", content?.str("text"))
        assertEquals("温柔", content?.arr("annotations")?.objAt(0)?.str("style"))
        assertEquals(24_000, json.obj("response_format")?.int("sample_rate"))
    }

    /** 没有风格时不写注释数组。 */
    @Test
    fun `Gemini 无风格请求不写注释`() {
        val request = geminiTtsRequest("https://example.com", "key", "model", "Kore", "", "hi")
        val content = AiSpeechJson.parse(request.bodyText())
            .arr("input")?.objAt(0)?.arr("content")?.objAt(0)
        assertNull(content?.arr("annotations"))
    }

    /** MiniMax 请求携带音色、语速与 PCM 设置。 */
    @Test
    fun `MiniMax 播报请求`() {
        val request = minimaxTtsRequest(
            "https://api.minimax.cn",
            "key",
            AiMiniMaxTtsModel.TURBO.apiId,
            "female-chengshu",
            1.25f,
            "你好",
        )
        assertEquals("https://api.minimax.cn/v1/t2a_v2", request.url.toString())
        assertEquals("Bearer key", request.header("Authorization"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("speech-2.8-turbo", json.str("model"))
        assertEquals("female-chengshu", json.obj("voice_setting")?.str("voice_id"))
        assertEquals("pcm", json.obj("audio_setting")?.str("format"))
        assertTrue(json.bool("stream") == true)
    }

    /** 十六进制音频解码与非法输入。 */
    @Test
    fun `MiniMax 十六进制音频解码`() {
        val bytes = decodeHexAudio("0102ff")
        assertEquals(3, bytes.size)
        assertEquals(1.toByte(), bytes[0])
        assertEquals(255.toByte(), bytes[2])
        val failure = kotlin.test.assertFailsWith<AiSpeechFailure> { decodeHexAudio("123") }
        assertEquals(AiSpeechErrorCode.PROTOCOL, failure.code)
    }

    /** MiMo 把风格放在用户消息、正文放在助手消息。 */
    @Test
    fun `MiMo 播报请求`() {
        val request = mimoTtsRequest("https://api.xiaomimimo.com/v1", "key", "mimo_default", "温柔", "你好")
        assertEquals("https://api.xiaomimimo.com/v1/chat/completions", request.url.toString())
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("mimo-v2.5-tts", json.str("model"))
        val messages = json.arr("messages")
        assertEquals("user", messages?.objAt(0)?.str("role"))
        assertEquals("温柔", messages?.objAt(0)?.str("content"))
        assertEquals("assistant", messages?.objAt(1)?.str("role"))
        assertEquals("你好", messages?.objAt(1)?.str("content"))
    }

    /** 没有风格时只发助手消息。 */
    @Test
    fun `MiMo 无风格请求`() {
        val request = mimoTtsRequest("https://api.xiaomimimo.com/v1", "key", "voice", "", "你好")
        val messages = AiSpeechJson.parse(request.bodyText()).arr("messages")
        assertEquals(1, messages?.size)
        assertEquals("assistant", messages?.objAt(0)?.str("role"))
    }

    /** DeepSeek 直接请求 PCM 文本合成。 */
    @Test
    fun `DeepSeek 播报请求`() {
        val request = deepSeekTtsRequest("https://api.deepseek.com", "key", "stella", true, "你好")
        assertEquals("https://api.deepseek.com/v1/tools/tts", request.url.toString())
        assertEquals("Bearer key", request.header("Authorization"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals("stella", json.str("voice_id"))
        assertEquals("pcm", json.str("format"))
        assertTrue(json.bool("filter_markdown") == true)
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
