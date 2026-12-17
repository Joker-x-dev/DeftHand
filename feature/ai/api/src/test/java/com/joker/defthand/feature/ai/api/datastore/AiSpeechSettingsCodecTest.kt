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
        )
        val decoded = AiSpeechSettingsCodec.decodeOrNull(AiSpeechSettingsCodec.encode(settings))
        assertEquals(settings.normalized(), decoded)
    }

    /** 语速、音调与停顿时长收敛到合法区间。 */
    @Test
    fun `语速音调与停顿时长收敛`() {
        val settings = AiSpeechSettings(
            speechRate = 9f,
            pitch = 0.1f,
            autoSendSilenceMs = 10,
            minimax = AiMiniMaxSpeechConfig(speed = 5f),
        ).normalized()
        assertEquals(AiSpeechSettings.MAX_RATE, settings.speechRate)
        assertEquals(AiSpeechSettings.MIN_PITCH, settings.pitch)
        assertEquals(AiSpeechSettings.MIN_AUTO_SEND_SILENCE_MS, settings.autoSendSilenceMs)
        assertEquals(AiSpeechSettings.MAX_RATE, settings.minimax.speed)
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
