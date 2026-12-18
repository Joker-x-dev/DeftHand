package com.joker.defthand.feature.ai.api.datastore

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 语音凭据编解码测试。
 *
 * 覆盖字段读写、空值判定、编码往返、损坏内容回落与字符串脱敏；凭据不得以明文出现在 toString 中。
 *
 * @author Joker.X
 */
class AiSpeechCredentialsCodecTest {

    /** 凭据字段读写互相独立。 */
    @Test
    fun `凭据字段读写独立`() {
        val credentials = AiSpeechCredentials()
            .withValue(AiSpeechCredentialField.QWEN_TTS, "  qwen-key  ")
            .withValue(AiSpeechCredentialField.DEEPSEEK_ASR, "ds-key")
        assertEquals("qwen-key", credentials.qwenTts)
        assertEquals("ds-key", credentials.deepseekAsr)
        assertEquals("", credentials.qwenAsr)
        assertTrue(credentials.hasValue(AiSpeechCredentialField.QWEN_TTS))
        assertFalse(credentials.hasValue(AiSpeechCredentialField.QWEN_ASR))
    }

    /** 编码后可完整解码全部字段。 */
    @Test
    fun `凭据编码往返保持取值`() {
        val credentials = AiSpeechCredentials(
            qwenAsr = "a",
            qwenTts = "b",
            doubaoAsr = "c",
            doubaoTts = "d",
            geminiTts = "e",
            minimaxTts = "f",
            mimoAsr = "g",
            mimoTts = "h",
            deepseekAsr = "i",
            deepseekTts = "j",
            openaiAsr = "k",
            openaiTts = "l",
            ossAccessKeyId = "m",
            ossAccessKeySecret = "n",
        )
        assertEquals(credentials, AiSpeechCredentialsCodec.decodeOrNull(AiSpeechCredentialsCodec.encode(credentials)))
        assertNull(AiSpeechCredentialsCodec.decodeOrNull(null))
        assertNull(AiSpeechCredentialsCodec.decodeOrNull("{not-json"))
    }

    /** 字符串形态脱敏，不包含任何密钥。 */
    @Test
    fun `凭据字符串脱敏`() {
        val text = AiSpeechCredentials(qwenTts = "secret-key").toString()
        assertFalse(text.contains("secret-key"))
        assertTrue(text.contains("redacted"))
    }

    /** 未知字段容错。 */
    @Test
    fun `凭据解码容错`() {
        val decoded = AiSpeechCredentialsCodec.decodeOrNull("{\"qwenTts\":\"k\",\"future\":1}")
        assertEquals("k", decoded?.qwenTts)
    }
}
