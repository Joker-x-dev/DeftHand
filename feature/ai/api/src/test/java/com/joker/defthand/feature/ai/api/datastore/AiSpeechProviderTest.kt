package com.joker.defthand.feature.ai.api.datastore

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 语音服务商契约测试。
 *
 * 覆盖服务商清单顺序、凭据字段映射、断句能力与默认地址解析；服务商下拉与运行时路由都依赖这些结论。
 *
 * @author Joker.X
 */
class AiSpeechProviderTest {

    /** 播报服务商清单与参照实现一致：关闭、系统与六家云端服务。 */
    @Test
    fun `播报服务商清单完整`() {
        assertEquals(
            listOf(
                AiTtsProvider.NONE,
                AiTtsProvider.SYSTEM,
                AiTtsProvider.QWEN,
                AiTtsProvider.DOUBAO,
                AiTtsProvider.GEMINI,
                AiTtsProvider.MINIMAX,
                AiTtsProvider.MIMO,
                AiTtsProvider.DEEPSEEK,
            ),
            AiTtsProvider.entries,
        )
    }

    /** 识别服务商清单包含系统识别与五家云端服务。 */
    @Test
    fun `识别服务商清单完整`() {
        assertEquals(
            listOf(
                AiAsrProvider.SYSTEM,
                AiAsrProvider.QWEN_REALTIME,
                AiAsrProvider.QWEN_FLASH,
                AiAsrProvider.DOUBAO,
                AiAsrProvider.MIMO,
                AiAsrProvider.DEEPSEEK,
            ),
            AiAsrProvider.entries,
        )
    }

    /** 系统播报与关闭不需要凭据，云端服务商映射到各自的播报凭据。 */
    @Test
    fun `播报凭据字段映射`() {
        assertNull(AiTtsProvider.NONE.credentialField())
        assertNull(AiTtsProvider.SYSTEM.credentialField())
        assertEquals(AiSpeechCredentialField.QWEN_TTS, AiTtsProvider.QWEN.credentialField())
        assertEquals(AiSpeechCredentialField.DOUBAO_TTS, AiTtsProvider.DOUBAO.credentialField())
        assertEquals(AiSpeechCredentialField.GEMINI_TTS, AiTtsProvider.GEMINI.credentialField())
        assertEquals(AiSpeechCredentialField.MINIMAX_TTS, AiTtsProvider.MINIMAX.credentialField())
        assertEquals(AiSpeechCredentialField.MIMO_TTS, AiTtsProvider.MIMO.credentialField())
        assertEquals(AiSpeechCredentialField.DEEPSEEK_TTS, AiTtsProvider.DEEPSEEK.credentialField())
    }

    /** 识别凭据字段映射与播报字段区分开。 */
    @Test
    fun `识别凭据字段映射`() {
        assertNull(AiAsrProvider.SYSTEM.credentialField())
        assertEquals(AiSpeechCredentialField.QWEN_ASR, AiAsrProvider.QWEN_REALTIME.credentialField())
        assertEquals(AiSpeechCredentialField.QWEN_ASR, AiAsrProvider.QWEN_FLASH.credentialField())
        assertEquals(AiSpeechCredentialField.DOUBAO_ASR, AiAsrProvider.DOUBAO.credentialField())
        assertEquals(AiSpeechCredentialField.MIMO_ASR, AiAsrProvider.MIMO.credentialField())
        assertEquals(AiSpeechCredentialField.DEEPSEEK_ASR, AiAsrProvider.DEEPSEEK.credentialField())
    }

    /** 流式识别由服务端断句，整段识别需要在本地判定停顿。 */
    @Test
    fun `识别断句能力`() {
        assertTrue(AiAsrProvider.QWEN_REALTIME.usesServerEndpoint())
        assertTrue(AiAsrProvider.DOUBAO.usesServerEndpoint())
        assertFalse(AiAsrProvider.SYSTEM.usesServerEndpoint())
        assertFalse(AiAsrProvider.QWEN_FLASH.usesServerEndpoint())
        assertFalse(AiAsrProvider.MIMO.usesServerEndpoint())
        assertFalse(AiAsrProvider.DEEPSEEK.usesServerEndpoint())
    }

    /** 千问按地域解析官方地址，自定义地址优先。 */
    @Test
    fun `千问地址解析`() {
        assertEquals("https://dashscope.aliyuncs.com", AiQwenSpeechConfig().endpoint())
        assertEquals(
            "https://dashscope-intl.aliyuncs.com",
            AiQwenSpeechConfig(region = AiSpeechRegion.SINGAPORE).endpoint(),
        )
        assertEquals(
            "https://example.com/proxy",
            AiQwenSpeechConfig(baseUrl = " https://example.com/proxy/ ").endpoint(),
        )
    }

    /** 只有千问识别共用千问连接配置。 */
    @Test
    fun `千问地址仅用于千问识别`() {
        assertTrue(AiAsrProvider.QWEN_REALTIME.usesQwenEndpoint())
        assertTrue(AiAsrProvider.QWEN_FLASH.usesQwenEndpoint())
        assertFalse(AiAsrProvider.DOUBAO.usesQwenEndpoint())
        assertFalse(AiAsrProvider.SYSTEM.usesQwenEndpoint())
    }
}
