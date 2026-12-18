package com.joker.defthand.feature.ai.api.datastore

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 语音设置编解码测试。
 *
 * 覆盖默认值、字段往返、语速与音调收敛、停顿时长收敛、旧版本播报开关映射、非法 JSON 与未知枚举；
 * 存储损坏时必须回落默认设置，保证朗读链路不因配置损坏中断。
 *
 * @author Joker.X
 */
class AiSpeechSettingsCodecTest {

    /** 未保存时使用可用系统语音的默认设置。 */
    @Test
    fun `默认设置启用系统导航播报`() {
        val settings = AiSpeechSettings()
        assertTrue(settings.synthesisEnabled)
        assertEquals(AiTtsProvider.SYSTEM, settings.ttsProvider)
        assertEquals(AiAsrProvider.SYSTEM, settings.asrProvider)
        assertEquals(AiSpeechLanguage.SYSTEM, settings.synthesisLanguage)
        assertEquals(1.0f, settings.speechRate)
        assertEquals(1.0f, settings.pitch)
        assertEquals(false, settings.autoSpeak)
        assertEquals(false, settings.autoSendOnPause)
        assertEquals(true, settings.refineTranscript)
        assertEquals(2_000, settings.autoSendSilenceMs)
        assertNull(AiSpeechSettingsCodec.decodeOrNull(null))
        assertNull(AiSpeechSettingsCodec.decodeOrNull(" "))
    }

    /** 编码后可完整解码全部字段。 */
    @Test
    fun `设置编码往返保持取值`() {
        val settings = AiSpeechSettings(
            recognitionEnabled = true,
            recognitionLanguage = AiSpeechLanguage.CHINESE,
            synthesisEnabled = true,
            synthesisLanguage = AiSpeechLanguage.ENGLISH,
            speechRate = 1.5f,
            pitch = 0.8f,
            autoSpeak = true,
            ttsProvider = AiTtsProvider.QWEN,
            asrProvider = AiAsrProvider.QWEN_REALTIME,
            qwen = AiQwenSpeechConfig(region = AiSpeechRegion.SINGAPORE, voice = "Ethan"),
            minimax = AiMiniMaxSpeechConfig(speed = 1.25f),
            autoSendOnPause = false,
            autoSendSilenceMs = 3_000,
            refineTranscript = true,
            chatAutoSpeak = true,
            language = "zh",
            qwenAsr = AiQwenSpeechConfig(voice = "Ethan", flashModel = "qwen3-asr-flash-custom", fileModel = "qwen3-asr-flash-filetrans-custom"),
            doubaoAsr = AiDoubaoSpeechConfig(legacyAuth = true, appId = "app", resourceId = "volc.custom", model = "bigmodel"),
            mimoAsr = AiMimoAsrConfig(language = AiMimoAsrLanguage.ENGLISH, model = "mimo-v2.5-asr-custom"),
            mimoTts = AiMimoTtsConfig(voice = "mimo_custom", style = "温和", model = "mimo-v2.5-tts-custom"),
            deepseekAsr = AiDeepSeekAsrConfig(baseUrl = "https://example.com/ds-asr"),
            deepseekTts = AiDeepSeekTtsConfig(voice = "tide", filterMarkdown = false),
            openaiAsr = AiOpenAiAsrConfig(baseUrl = "https://gateway.example.com/v1", model = "whisper-1", language = "en"),
            openaiTts = AiOpenAiTtsConfig(model = "tts-1", voice = "nova", speed = 1.5f, instructions = "轻快明亮"),
            oss = AiSpeechOssConfig(region = "cn-shanghai", bucket = "defthand-audio", prefix = "speech/"),
        )
        val decoded = AiSpeechSettingsCodec.decodeOrNull(AiSpeechSettingsCodec.encode(settings))
        assertEquals(settings.normalized(), decoded)
    }

    /** 旧版 Gemini 与 MiniMax 模型枚举名映射为开放模型标识。 */
    @Test
    fun `旧版模型枚举名映射为模型标识`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull(
            "{\"ttsProvider\":\"GEMINI\",\"gemini\":{\"model\":\"FLASH\"},\"minimax\":{\"model\":\"HD\"}}",
        )
        assertEquals(AiSpeechDefaults.GEMINI_TTS_MODEL, decoded?.gemini?.model)
        assertEquals(AiSpeechDefaults.MINIMAX_TTS_MODEL_HD, decoded?.minimax?.model)
    }

    /** 旧版共用 MiMo 与 DeepSeek 配置迁移到独立的识别与播报配置。 */
    @Test
    fun `旧版共用配置迁移到独立字段`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull(
            "{\"mimo\":{\"baseUrl\":\"https://mimo.example.com/v1\",\"voice\":\"mimo_custom\",\"style\":\"活泼\"}," +
                "\"deepseek\":{\"baseUrl\":\"https://ds.example.com\",\"voice\":\"tide\",\"filterMarkdown\":false}," +
                "\"mimoLanguage\":\"CHINESE\"}",
        )
        assertEquals("https://mimo.example.com/v1", decoded?.mimoAsr?.baseUrl)
        assertEquals(AiSpeechDefaults.MIMO_ASR_MODEL, decoded?.mimoAsr?.model)
        assertEquals(AiMimoAsrLanguage.CHINESE, decoded?.mimoAsr?.language)
        assertEquals("https://mimo.example.com/v1", decoded?.mimoTts?.baseUrl)
        assertEquals("mimo_custom", decoded?.mimoTts?.voice)
        assertEquals("活泼", decoded?.mimoTts?.style)
        assertEquals(AiSpeechDefaults.MIMO_TTS_MODEL, decoded?.mimoTts?.model)
        assertEquals("https://ds.example.com", decoded?.deepseekAsr?.baseUrl)
        assertEquals("https://ds.example.com", decoded?.deepseekTts?.baseUrl)
        assertEquals("tide", decoded?.deepseekTts?.voice)
        assertEquals(false, decoded?.deepseekTts?.filterMarkdown)
    }

    /** 独立的识别与播报配置优先于旧版共用配置。 */
    @Test
    fun `独立配置不被旧版共用配置覆盖`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull(
            "{\"mimo\":{\"voice\":\"old\"},\"mimoTts\":{\"voice\":\"new\"}," +
                "\"deepseek\":{\"baseUrl\":\"https://old.example.com\"}," +
                "\"deepseekTts\":{\"baseUrl\":\"https://new.example.com\",\"voice\":\"tide\"}}",
        )
        assertEquals("new", decoded?.mimoTts?.voice)
        assertEquals("https://new.example.com", decoded?.deepseekTts?.baseUrl)
        assertEquals("tide", decoded?.deepseekTts?.voice)
        assertEquals("https://old.example.com", decoded?.deepseekAsr?.baseUrl)
    }

    /** OpenAI 兼容与默认值保持关闭自动朗读与默认 OSS 配置。 */
    @Test
    fun `默认字段与 OSS 默认值`() {
        val settings = AiSpeechSettings()
        assertEquals(false, settings.chatAutoSpeak)
        assertEquals("", settings.language)
        assertEquals(AiSpeechDefaults.OPENAI_ASR_MODEL, settings.openaiAsr.model)
        assertEquals(AiSpeechDefaults.OPENAI_TTS_MODEL, settings.openaiTts.model)
        assertEquals(1f, settings.openaiTts.speed)
        assertEquals("cn-beijing", settings.oss.region)
        assertEquals("https://oss-cn-beijing.aliyuncs.com", settings.oss.endpoint)
        assertEquals("defthand-speech/", settings.oss.prefix)
    }

    /** OpenAI 速度与风格长度在规范化时收敛。 */
    @Test
    fun `OpenAI 语速与朗读指令收敛`() {
        val normalized = AiSpeechSettings(
            openaiTts = AiOpenAiTtsConfig(speed = 12f, instructions = "字".repeat(600)),
        ).normalized()
        assertEquals(AiSpeechSettings.OPENAI_MAX_SPEED, normalized.openaiTts.speed)
        assertEquals(AiSpeechSettings.MAX_STYLE_LENGTH, normalized.openaiTts.instructions.length)
    }

    /** 语速、音调与停顿时长收敛到合法区间。 */
    @Test
    fun `语速音调与停顿时长收敛`() {
        val settings = AiSpeechSettings(
            speechRate = 9f,
            pitch = 0.1f,
            autoSendSilenceMs = -5,
            minimax = AiMiniMaxSpeechConfig(speed = 5f),
        ).normalized()
        assertEquals(AiSpeechSettings.MAX_RATE, settings.speechRate)
        assertEquals(AiSpeechSettings.MIN_PITCH, settings.pitch)
        assertEquals(AiSpeechSettings.MIN_AUTO_SEND_SILENCE_MS, settings.autoSendSilenceMs)
        assertEquals(AiSpeechSettings.MAX_RATE, settings.minimax.speed)
    }

    /** OSS 字段在规范化时去除首尾空白，供校验、签名与保存共用同一取值。 */
    @Test
    fun `OSS 配置字段去除首尾空白`() {
        val normalized = AiSpeechSettings(
            oss = AiSpeechOssConfig(
                region = " cn-beijing ",
                endpoint = " https://oss-cn-beijing.aliyuncs.com ",
                bucket = " defthand-recordings ",
                prefix = " speech/ ",
            ),
        ).normalized()
        assertEquals("cn-beijing", normalized.oss.region)
        assertEquals("https://oss-cn-beijing.aliyuncs.com", normalized.oss.endpoint)
        assertEquals("defthand-recordings", normalized.oss.bucket)
        assertEquals("speech/", normalized.oss.prefix)
    }

    /** 旧版本只保存播报开关，关闭时映射为关闭服务商。 */
    @Test
    fun `旧版本播报开关映射为关闭`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull("{\"synthesisEnabled\":false}")
        assertEquals(AiTtsProvider.NONE, decoded?.ttsProvider)
        assertEquals(false, decoded?.synthesisEnabled)
    }

    /** 旧版本开启播报时保持系统引擎。 */
    @Test
    fun `旧版本开启播报保持系统引擎`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull("{\"synthesisEnabled\":true}")
        assertEquals(AiTtsProvider.SYSTEM, decoded?.ttsProvider)
        assertEquals(true, decoded?.synthesisEnabled)
    }

    /** 收敛是幂等的，重复规范化不改变结果。 */
    @Test
    fun `规范化幂等`() {
        val once = AiSpeechSettings(
            ttsProvider = AiTtsProvider.MIMO,
            autoSendSilenceMs = 12_000,
            gemini = AiGeminiSpeechConfig(style = "a".repeat(600)),
        ).normalized()
        assertEquals(once, once.normalized())
        assertEquals(AiSpeechSettings.MAX_STYLE_LENGTH, once.gemini.style.length)
    }

    /** 未知字段与非法 JSON 安全处理。 */
    @Test
    fun `解码容错`() {
        val decoded = AiSpeechSettingsCodec.decodeOrNull(
            "{\"autoSpeak\":true,\"futureField\":1,\"synthesisLanguage\":\"KLINGON\",\"ttsProvider\":\"OPENAI\"}",
        )
        assertEquals(true, decoded?.autoSpeak)
        assertEquals(AiSpeechLanguage.SYSTEM, decoded?.synthesisLanguage)
        assertEquals(AiTtsProvider.SYSTEM, decoded?.ttsProvider)
        assertNull(AiSpeechSettingsCodec.decodeOrNull("{not-json"))
    }
}
