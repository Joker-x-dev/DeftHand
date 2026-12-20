package com.joker.defthand.feature.ai.impl.runtime.voice

import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.feature.ai.api.datastore.AiAsrProvider
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechOssConfig
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiTtsProvider
import com.joker.defthand.feature.ai.impl.viewmodel.SpeechDraft
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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

    /** 表单收集全部错误，运行时仍按原预检顺序抛出首错。 */
    @Test
    fun reportsAllSynthesisErrors() {
        val initial = AiSpeechSettings(ttsProvider = AiTtsProvider.OPENAI_COMPATIBLE)
        val draft = initial.copy(openaiTts = initial.openaiTts.copy(model = "", baseUrl = "http://invalid", voice = ""))
        val keys = AiSpeechCredentials()
        assertEquals(
            listOf(SpeechField.Model, SpeechField.Endpoint, SpeechField.Key, SpeechField.Voice),
            speechFormErrors(draft, keys, true, false).keys.toList(),
        )
        val first = assertFailsWith<AiSpeechFailure> { validateSpeechSettingsForSave(draft, keys, true) }
        assertEquals("config_missing:key_openai_tts", first.detail)
        assertTrue(speechFormErrors(draft.copy(ttsProvider = AiTtsProvider.NONE), keys, true, false).isEmpty())
    }

    /** 旧版鉴权与供应商凭据复用仅影响当前方向。 */
    @Test
    fun credentialRequirementsFollowProvider() {
        val initial = AiSpeechSettings(recognitionEnabled = true, asrProvider = AiAsrProvider.DOUBAO)
        val legacy = initial.copy(doubaoAsr = initial.doubaoAsr.copy(legacyAuth = true, appId = ""))
        val keys = AiSpeechCredentials()
        assertEquals(
            listOf(SpeechField.Key, SpeechField.AppId),
            speechFormErrors(legacy, keys, false, false).keys.toList(),
        )
        val reused = legacy.copy(asrProvider = AiAsrProvider.DEEPSEEK)
        assertEquals(setOf(SpeechField.Key), speechFormErrors(reused, keys, false, false).keys)
        assertTrue(speechFormErrors(reused, keys, false, true).isEmpty())
        assertTrue(speechFormErrors(legacy.copy(recognitionEnabled = false), keys, false, false).isEmpty())
    }

    /** 存储页按显示顺序校验，目录前缀可留空。 */
    @Test
    fun storageFieldsHaveIndependentErrors() {
        val oss = AiSpeechOssConfig(region = "", endpoint = "bad", bucket = "!", prefix = "../")
        val keys = AiSpeechCredentials()
        assertEquals(
            listOf(
                SpeechField.Region, SpeechField.OssEndpoint, SpeechField.Bucket,
                SpeechField.Prefix, SpeechField.AccessId, SpeechField.AccessSecret,
            ),
            speechOssErrors(oss, keys).keys.toList(),
        )
        assertFalse(SpeechField.Prefix in speechOssErrors(oss.copy(prefix = ""), keys))
    }

    /** 独立存储保存后复验文件转写配置，重置不回滚外部写入。 */
    @Test
    fun storageRefreshKeepsRecognitionEdits() {
        val settings = AiSpeechSettings(recognitionEnabled = true, asrProvider = AiAsrProvider.QWEN_FILE)
        val initial = SpeechDraft(settings, AiSpeechCredentials(qwenAsr = "key"))
        var saved = initial
        val form = FormController(initial) { draft ->
            val current = draft.withStorage(saved.settings, saved.credentials)
            speechFormErrors(current.settings, current.credentials, false, false)
        }
        form.update(initial.copy(settings = settings.copy(language = "zh")))
        assertEquals(SpeechField.Oss, form.validate())
        saved = SpeechDraft(
            settings.copy(oss = AiSpeechOssConfig(bucket = "demo-bucket")),
            AiSpeechCredentials(ossAccessKeyId = "id", ossAccessKeySecret = "secret"),
        )
        assertEquals(null, form.validate())
        assertTrue(form.isDirty.value)
        assertEquals("zh", form.value.value.settings.language)
        form.reset()
        assertFalse(form.isDirty.value)
        assertEquals(initial, form.value.value)
        assertEquals(null, form.validate())
    }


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

    /** 关闭播报时空配置仍可保存，启用播报时缺少服务商仍被拒绝。 */
    @Test
    fun `关闭播报可保存且启用播报要求服务商`() {
        val disabled = AiSpeechSettings(ttsProvider = AiTtsProvider.NONE)
        validateSpeechSettingsForSave(disabled, AiSpeechCredentials(), synthesis = true)
        val failure = assertFailsWith<AiSpeechFailure> {
            validateSpeechSettings(disabled, AiSpeechCredentials(), synthesis = true)
        }
        assertEquals(AiSpeechErrorCode.CONFIGURATION, failure.code)
        assertEquals("no_provider", failure.detail)
        assertFailsWith<AiSpeechFailure> {
            validateSpeechSettingsForSave(
                AiSpeechSettings(ttsProvider = AiTtsProvider.QWEN),
                AiSpeechCredentials(),
                synthesis = true,
            )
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
