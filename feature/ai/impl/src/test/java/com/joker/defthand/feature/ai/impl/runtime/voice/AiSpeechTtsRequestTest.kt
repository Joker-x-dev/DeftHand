package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiDoubaoSpeechConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechDefaults
import com.joker.defthand.feature.ai.api.datastore.AiSpeechModelCatalog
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
            AiSpeechDefaults.MINIMAX_TTS_MODEL,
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
    /** 豆包播报子模型覆写写入请求体 model 字段。 */
    @Test
    fun `豆包播报子模型覆写`() {
        val request = doubaoTtsRequest(
            "https://openspeech.bytedance.com",
            AiDoubaoSpeechConfig(),
            "key",
            "zh_female_vv",
            "你好",
            model = "seed-tts-3.0-custom",
        )
        assertEquals("seed-tts-3.0-custom", AiSpeechJson.parse(request.bodyText()).obj("req_params")?.str("model"))
    }

    /** 千问播报使用解析后的模型标识，而非固定默认模型。 */
    @Test
    fun `千问播报模型可覆写`() {
        val request = qwenTtsRequest(
            "https://dashscope.aliyuncs.com",
            "key",
            "Cherry",
            "你好",
            model = AiSpeechModelCatalog.QWEN_TTS_INSTRUCT_MODEL,
        )
        assertEquals(AiSpeechModelCatalog.QWEN_TTS_INSTRUCT_MODEL, AiSpeechJson.parse(request.bodyText()).str("model"))
    }

    /** OpenAI 兼容播报请求包含模型、音色、PCM 格式、语速与朗读指令。 */
    @Test
    fun `OpenAI 兼容播报请求`() {
        val config = com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig(
            voice = "nova",
            speed = 1.5f,
            instructions = "语气温和",
        )
        val request = openAiCompatibleTtsRequest(config, "sk-test", "你好")
        assertEquals("https://api.openai.com/v1/audio/speech", request.url.toString())
        assertEquals("Bearer sk-test", request.header("Authorization"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals(AiSpeechDefaults.OPENAI_TTS_MODEL, json.str("model"))
        assertEquals("你好", json.str("input"))
        assertEquals("nova", json.str("voice"))
        assertEquals("pcm", json.str("response_format"))
        assertEquals(true, json.str("speed")?.toFloat() == 1.5f)
        assertEquals("语气温和", json.str("instructions"))
    }

    /** 不支持指令的模型不发送 instructions，默认语速不发送 speed。 */
    @Test
    fun `OpenAI 兼容播报按模型能力裁剪字段`() {
        val config = com.joker.defthand.feature.ai.api.datastore.AiOpenAiTtsConfig(model = "tts-1", voice = "alloy")
        val json = AiSpeechJson.parse(openAiCompatibleTtsRequest(config, "sk-test", "hi").bodyText())
        assertNull(json.str("instructions"))
        assertNull(json.str("speed"))
    }

    /** OpenAI 兼容识别请求使用 multipart 上传 WAV 并携带模型与语言。 */
    @Test
    fun `OpenAI 兼容识别请求`() {
        val config = com.joker.defthand.feature.ai.api.datastore.AiOpenAiAsrConfig(language = "zh")
        val request = openAiCompatibleAsrRequest(config, "sk-test", byteArrayOf(1, 2, 3))
        assertEquals("https://api.openai.com/v1/audio/transcriptions", request.url.toString())
        assertEquals("Bearer sk-test", request.header("Authorization"))
        assertTrue(request.body?.contentType().toString().orEmpty().startsWith("multipart/form-data"))
        val text = request.bodyText()
        assertTrue(text.contains("name=\"file\""))
        assertTrue(text.contains("speech.wav"))
        assertTrue(text.contains("gpt-transcribe"))
        assertTrue(text.contains("zh"))
    }

    /** OpenAI 兼容识别响应提取 text，错误对象映射为服务端错误。 */
    @Test
    fun `OpenAI 兼容识别响应解析`() {
        val json = AiSpeechJson.parse("{\"text\":\" 你好世界 \"}")
        assertEquals("你好世界", openAiCompatibleAsrTranscript(json))
        val failure = kotlin.test.assertFailsWith<AiSpeechFailure> {
            openAiCompatibleAsrTranscript(AiSpeechJson.parse("{\"error\":{\"message\":\"bad\"}}"))
        }
        assertEquals(AiSpeechErrorCode.SERVER, failure.code)
        val missing = kotlin.test.assertFailsWith<AiSpeechFailure> {
            openAiCompatibleAsrTranscript(AiSpeechJson.parse("{}"))
        }
        assertEquals(AiSpeechErrorCode.PROTOCOL, missing.code)
    }

    /** 千问文件转写提交请求携带异步开关、模型、音频地址与语言。 */
    @Test
    fun `千问文件转写提交请求`() {
        val settings = com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings(
            asrProvider = com.joker.defthand.feature.ai.api.datastore.AiAsrProvider.QWEN_FILE,
            language = "zh",
        )
        val request = qwenFileSubmitRequest(settings, "key", "https://example.com/a.wav?sign=1")
        assertEquals("enable", request.header("X-DashScope-Async"))
        assertEquals("Bearer key", request.header("Authorization"))
        val json = AiSpeechJson.parse(request.bodyText())
        assertEquals(AiSpeechModelCatalog.DEFAULT_QWEN_ASR_FILE_MODEL, json.str("model"))
        assertEquals("https://example.com/a.wav?sign=1", json.obj("input")?.str("file_url"))
        assertEquals("zh", json.obj("parameters")?.str("language"))
    }

    /** 千问文件转写结果拼接 transcripts 数组文本。 */
    @Test
    fun `千问文件转写结果解析`() {
        val result = AiSpeechJson.parse("{\"transcripts\":[{\"text\":\"你好\"},{\"text\":\"世界\"}]}")
        assertEquals("你好\n世界", fileTranscript(result))
    }

    /** 账号音色列表请求与响应解析：分类优先复刻与设计音色。 */
    @Test
    fun `账号音色请求与解析`() {
        val request = minimaxAccountVoicesRequest(com.joker.defthand.feature.ai.api.datastore.AiMiniMaxSpeechConfig(), "key")
        assertEquals("https://api.minimax.cn/v1/get_voice", request.url.toString())
        assertEquals("all", AiSpeechJson.parse(request.bodyText()).str("voice_type"))
        val voices = parseMiniMaxAccountVoices(
            AiSpeechJson.parse(
                "{\"base_resp\":{\"status_code\":0},\"voice_cloning\":[{\"voice_id\":\"clone\",\"voice_name\":\"我的音色\"}]," +
                    "\"system_voice\":[{\"voice_id\":\"female-chengshu\",\"voice_name\":\"成熟女声\"}]," +
                    "\"voice_generation\":[{\"voice_id\":\"design\",\"voice_name\":\"设计音色\"}]}",
            ),
        )
        assertEquals(listOf("clone", "design", "female-chengshu"), voices.map { it.id })
        assertEquals(
            listOf(
                com.joker.defthand.feature.ai.api.datastore.AiAccountVoiceCategory.CLONED,
                com.joker.defthand.feature.ai.api.datastore.AiAccountVoiceCategory.DESIGNED,
                com.joker.defthand.feature.ai.api.datastore.AiAccountVoiceCategory.SYSTEM,
            ),
            voices.map { it.category },
        )
        assertTrue(voices.first().description.isEmpty())
    }

    /** Gemini 账号音色响应解析并携带分页令牌。 */
    @Test
    fun `Gemini 账号音色响应解析`() {
        val (voices, next) = parseGeminiAccountVoicesPage(
            AiSpeechJson.parse(
                "{\"voices\":[{\"name\":\"voices/Kore\",\"display_name\":\"Kore\",\"language_code\":\"zh-CN\"}],\"next_page_token\":\"p2\"}",
            ),
        )
        assertEquals("Kore", voices.single().id)
        assertEquals("zh-CN", voices.single().language)
        assertEquals("p2", next)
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
