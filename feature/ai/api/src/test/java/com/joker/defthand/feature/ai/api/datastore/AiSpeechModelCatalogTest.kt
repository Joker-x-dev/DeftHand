package com.joker.defthand.feature.ai.api.datastore

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 语音模型目录与音色目录测试。
 *
 * 覆盖各服务商的预置解析、能力声明、开放模型标识透传、豆包资源分组推断以及切换模型时的音色迁移。
 *
 * @author Joker.X
 */
class AiSpeechModelCatalogTest {

    /** 默认设置下千问识别与播报解析到官方默认模型。 */
    @Test
    fun `千问默认模型解析`() {
        val asr = AiSpeechModelCatalog.resolveAsr(AiSpeechSettings(asrProvider = AiAsrProvider.QWEN_REALTIME))
        assertEquals("qwen3-asr-flash-realtime", asr.modelId)
        assertEquals(asr.modelId, asr.preset?.id)
        val flash = AiSpeechModelCatalog.resolveAsr(AiSpeechSettings(asrProvider = AiAsrProvider.QWEN_FLASH))
        assertEquals("qwen3-asr-flash", flash.modelId)
        val file = AiSpeechModelCatalog.resolveAsr(AiSpeechSettings(asrProvider = AiAsrProvider.QWEN_FILE))
        assertEquals("qwen3-asr-flash-filetrans", file.modelId)
        assertTrue(file.capabilities.requiresOss)
        assertTrue(file.capabilities.supportsQwenLanguage)
        val tts = AiSpeechModelCatalog.resolveTts(AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN))
        assertEquals("qwen3-tts-flash", tts.modelId)
        assertEquals("qwen3-tts-flash-realtime", tts.streamModelId)
        assertTrue(tts.capabilities.supportsSessionStream)
        assertTrue(tts.capabilities.supportsStreamModelOverride)
    }

    /** 千问自定义非实时模型不回落旧版实时模型，显式流式模型优先作为覆写。 */
    @Test
    fun `千问流式模型解析`() {
        val custom = AiSpeechSettings(
            ttsProvider = AiTtsProvider.QWEN,
            qwen = AiQwenSpeechConfig(model = "qwen-custom"),
        )
        val resolved = AiSpeechModelCatalog.resolveTts(custom)
        assertEquals("qwen-custom", resolved.modelId)
        assertEquals(null, resolved.streamModelId)
        assertFalse(resolved.capabilities.supportsSessionStream)
        val override = custom.copy(qwen = custom.qwen.copy(streamModel = "qwen-stream-custom"))
        assertEquals("qwen-stream-custom", AiSpeechModelCatalog.resolveTts(override).streamModelId)
    }

    /** 豆包资源标识与子模型缺省值按能力解析。 */
    @Test
    fun `豆包模型与子模型解析`() {
        val settings = AiSpeechSettings(
            asrProvider = AiAsrProvider.DOUBAO,
            ttsProvider = AiTtsProvider.DOUBAO,
        )
        val asr = AiSpeechModelCatalog.resolveAsr(settings)
        assertEquals("volc.seedasr.sauc.duration", asr.modelId)
        assertEquals("bigmodel", asr.subModelId)
        assertTrue(asr.capabilities.usesResourceId)
        assertTrue(asr.capabilities.supportsSubModel)
        val tts = AiSpeechModelCatalog.resolveTts(settings)
        assertEquals("seed-tts-2.0", tts.modelId)
        assertEquals(AiSpeechVoiceCatalog.GROUP_DOUBAO_V2, tts.voiceGroup)
        assertTrue(tts.capabilities.usesResourceId)
    }

    /** 未知豆包资源标识按包含的世代关键词推断音色分组。 */
    @Test
    fun `豆包自定义资源推断音色分组`() {
        val v3 = AiSpeechSettings(
            ttsProvider = AiTtsProvider.DOUBAO,
            doubao = AiDoubaoSpeechConfig(resourceId = "seed-tts-3.0-custom"),
        )
        assertEquals(AiSpeechVoiceCatalog.GROUP_DOUBAO_V3, AiSpeechModelCatalog.resolveTts(v3).voiceGroup)
        val icl = v3.copy(doubao = v3.doubao.copy(resourceId = "seed-icl-2.0"))
        assertEquals(AiSpeechVoiceCatalog.GROUP_DOUBAO_ICL, AiSpeechModelCatalog.resolveTts(icl).voiceGroup)
        assertTrue(AiSpeechModelCatalog.resolveTts(icl).preset != null)
    }

    /** 开放模型标识原样透传，并继承同协议的能力声明。 */
    @Test
    fun `开放模型标识透传`() {
        val gemini = AiSpeechSettings(
            ttsProvider = AiTtsProvider.GEMINI,
            gemini = AiGeminiSpeechConfig(model = "gemini-custom"),
        )
        val resolvedGemini = AiSpeechModelCatalog.resolveTts(gemini)
        assertEquals("gemini-custom", resolvedGemini.modelId)
        assertEquals(null, resolvedGemini.preset)
        assertTrue(resolvedGemini.capabilities.supportsStyle)
        assertTrue(resolvedGemini.capabilities.supportsAccountVoices)

        val minimax = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(ttsProvider = AiTtsProvider.MINIMAX, minimax = AiMiniMaxSpeechConfig(model = "HD")),
        )
        assertEquals("speech-2.8-hd", minimax.modelId)

        val openai = AiSpeechModelCatalog.resolveTts(
            AiSpeechSettings(
                ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE,
                openaiTts = AiOpenAiTtsConfig(model = "tts-1", voice = "alloy"),
            ),
        )
        assertFalse(openai.capabilities.supportsStyle)
        assertTrue(openai.capabilities.supportsSpeed)

        val asr = AiSpeechModelCatalog.resolveAsr(
            AiSpeechSettings(
                asrProvider = AiAsrProvider.OPENAI_COMPATIBLE,
                openaiAsr = AiOpenAiAsrConfig(model = "whisper-custom"),
            ),
        )
        assertEquals("whisper-custom", asr.modelId)
        assertTrue(asr.capabilities.supportsOpenAiLanguage)
        assertFalse(asr.capabilities.supportsPauseAutoSend)
    }

    /** DeepSeek 无模型选择，播报仅支持过滤 Markdown。 */
    @Test
    fun `DeepSeek 能力声明`() {
        val tts = AiSpeechModelCatalog.resolveTts(AiSpeechSettings(ttsProvider = AiTtsProvider.DEEPSEEK))
        assertFalse(tts.capabilities.supportsModelSelection)
        assertTrue(tts.capabilities.supportsFilterMarkdown)
        assertEquals(AiSpeechVoiceCatalog.GROUP_DEEPSEEK, tts.voiceGroup)
        val asr = AiSpeechModelCatalog.resolveAsr(AiSpeechSettings(asrProvider = AiAsrProvider.DEEPSEEK))
        assertFalse(asr.capabilities.supportsModelSelection)
    }

    /** 豆包 2.0 切换到 3.0 时内置预置音色按人设迁移，未知自定义值保持原样。 */
    @Test
    fun `切换豆包资源迁移预置音色`() {
        val v2 = AiSpeechSettings(
            ttsProvider = AiTtsProvider.DOUBAO,
            doubao = AiDoubaoSpeechConfig(voice = "zh_female_vv_uranus_bigtts"),
        )
        val v3 = AiSpeechModelCatalog.applyTtsModel(v2, AiSpeechModelCatalog.DOUBAO_TTS_3_RESOURCE_ID)
        assertEquals("multi_female_vv_v3_uranus_bigtts", v3.doubao.voice)
        val custom = v2.copy(doubao = v2.doubao.copy(voice = "my-cloned-voice"))
        assertEquals(
            "my-cloned-voice",
            AiSpeechModelCatalog.applyTtsModel(custom, AiSpeechModelCatalog.DOUBAO_TTS_3_RESOURCE_ID).doubao.voice,
        )
        val back = AiSpeechModelCatalog.applyTtsModel(v3, AiSpeechModelCatalog.DEFAULT_DOUBAO_TTS_RESOURCE_ID)
        assertEquals("zh_female_vv_uranus_bigtts", back.doubao.voice)
        val icl = AiSpeechModelCatalog.applyTtsModel(v3, AiSpeechModelCatalog.DOUBAO_TTS_ICL_2_RESOURCE_ID)
        assertEquals("", icl.doubao.voice)
        val cleared = AiSpeechModelCatalog.applyTtsModel(
            v2.copy(doubao = v2.doubao.copy(model = "seed-tts-custom")),
            AiSpeechModelCatalog.DEFAULT_DOUBAO_TTS_RESOURCE_ID,
            subModelId = "",
        )
        assertEquals("", cleared.doubao.model)
    }

    /** 音色预置目录真实 ID 唯一且覆盖各分组，支持自定义音色写入。 */
    @Test
    fun `音色预置目录`() {
        val groups = listOf(
            AiSpeechVoiceCatalog.GROUP_QWEN,
            AiSpeechVoiceCatalog.GROUP_DOUBAO_V2,
            AiSpeechVoiceCatalog.GROUP_DOUBAO_V3,
            AiSpeechVoiceCatalog.GROUP_GEMINI,
            AiSpeechVoiceCatalog.GROUP_MINIMAX,
            AiSpeechVoiceCatalog.GROUP_MIMO,
            AiSpeechVoiceCatalog.GROUP_DEEPSEEK,
            AiSpeechVoiceCatalog.GROUP_OPENAI,
        )
        for (group in groups) {
            val presets = AiSpeechVoiceCatalog.presetsForGroup(group)
            assertTrue(presets.isNotEmpty(), group)
            assertEquals(presets.size, presets.map { it.id }.distinct().size, group)
        }
        assertTrue(AiSpeechVoiceCatalog.presetsForGroup(AiSpeechVoiceCatalog.GROUP_DOUBAO_ICL).isEmpty())
        val settings = AiSpeechModelCatalog.withVoice(
            AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN, qwen = AiQwenSpeechConfig(voice = "Cherry")),
            AiTtsProvider.QWEN,
            "Serena",
        )
        assertEquals("Serena", AiSpeechModelCatalog.voiceFor(settings, AiTtsProvider.QWEN))
        assertEquals(
            "Cherry",
            AiSpeechVoiceCatalog.reconcileVoiceForGroup("Cherry", AiSpeechVoiceCatalog.GROUP_QWEN, AiSpeechVoiceCatalog.GROUP_QWEN),
        )
    }
}
