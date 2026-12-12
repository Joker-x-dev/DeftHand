package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

/**
 * 语音配置校验测试。
 *
 * 覆盖未配置密钥、非法服务地址与超长风格；错误必须携带服务商，界面才能给出「请先配置千问播报 API Key」
 * 这类明确提示。
 *
 * @author Joker.X
 */
class AiSpeechValidationTest {

    /** 空凭据抛出凭据错误并带上服务商。 */
    @Test
    fun `空凭据抛出凭据错误`() {
        val failure = assertFailsWith<AiSpeechFailure> {
            "  ".requireSpeechKey(ttsProvider = AiTtsProvider.QWEN)
        }
        assertEquals(AiSpeechErrorCode.CREDENTIALS, failure.code)
        assertEquals(AiTtsProvider.QWEN, failure.ttsProvider)
    }

    /** 非 HTTPS 地址抛出配置错误。 */
    @Test
    fun `非法地址抛出配置错误`() {
        val failure = assertFailsWith<AiSpeechFailure> {
            "http://example.com".requireSpeechBaseUrl(ttsProvider = AiTtsProvider.GEMINI)
        }
        assertEquals(AiSpeechErrorCode.CONFIGURATION, failure.code)
    }

    /** 带查询参数的地址不被接受，避免把凭据写进地址。 */
    @Test
    fun `带查询参数地址被拒绝`() {
        assertFailsWith<AiSpeechFailure> {
            "https://example.com/path?key=1".requireSpeechBaseUrl(ttsProvider = AiTtsProvider.MIMO)
        }
    }

    /** 合法地址去除结尾斜杠。 */
    @Test
    fun `合法地址收敛结尾斜杠`() {
        assertEquals(
            "https://example.com/proxy",
            " https://example.com/proxy/ ".requireSpeechBaseUrl(ttsProvider = AiTtsProvider.QWEN),
        )
    }

    /** 超长朗读风格被拒绝。 */
    @Test
    fun `超长风格被拒绝`() {
        assertFailsWith<AiSpeechFailure> {
            "字".repeat(MAX_STYLE_LENGTH + 1).requireSpeechStyle(AiTtsProvider.GEMINI)
        }
    }

    /** 云端合成判定与系统播报区分。 */
    @Test
    fun `云端合成判定`() {
        assertEquals(false, AiTtsProvider.NONE.isCloudSynthesis())
        assertEquals(false, AiTtsProvider.SYSTEM.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.QWEN.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.DOUBAO.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.GEMINI.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.MINIMAX.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.MIMO.isCloudSynthesis())
        assertEquals(true, AiTtsProvider.DEEPSEEK.isCloudSynthesis())
    }
}
