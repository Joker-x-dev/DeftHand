package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 语音服务凭据。
 *
 * 与语音设置分开持久化：设置对象会出现在页面状态与调试输出中，凭据对象重写 [toString] 以免密钥
 * 随日志泄漏。播报与识别分别保存，同一服务商可以为两种能力配置不同的 Key。
 *
 * @param qwenAsr 千问识别 API Key
 * @param qwenTts 千问播报 API Key
 * @param doubaoAsr 豆包识别凭据
 * @param doubaoTts 豆包播报凭据
 * @param geminiTts Gemini 播报 API Key
 * @param minimaxTts MiniMax 播报 API Key
 * @param mimoAsr MiMo 识别 API Key
 * @param mimoTts MiMo 播报 API Key
 * @param deepseekAsr DeepSeek 识别 API Key
 * @param deepseekTts DeepSeek 播报 API Key
 * @param openaiAsr OpenAI 兼容识别 API Key
 * @param openaiTts OpenAI 兼容播报 API Key
 * @param ossAccessKeyId OSS AccessKey ID
 * @param ossAccessKeySecret OSS AccessKey Secret
 * @author Joker.X
 */
@Serializable
data class AiSpeechCredentials(
    val qwenAsr: String = "",
    val qwenTts: String = "",
    val doubaoAsr: String = "",
    val doubaoTts: String = "",
    val geminiTts: String = "",
    val minimaxTts: String = "",
    val mimoAsr: String = "",
    val mimoTts: String = "",
    val deepseekAsr: String = "",
    val deepseekTts: String = "",
    val openaiAsr: String = "",
    val openaiTts: String = "",
    val ossAccessKeyId: String = "",
    val ossAccessKeySecret: String = "",
) {

    /**
     * 读取指定字段的凭据。
     *
     * @param field 凭据字段
     * @return 已保存的凭据，未配置时为空字符串
     * @author Joker.X
     */
    fun value(field: AiSpeechCredentialField): String = when (field) {
        AiSpeechCredentialField.QWEN_ASR -> qwenAsr
        AiSpeechCredentialField.QWEN_TTS -> qwenTts
        AiSpeechCredentialField.DOUBAO_ASR -> doubaoAsr
        AiSpeechCredentialField.DOUBAO_TTS -> doubaoTts
        AiSpeechCredentialField.GEMINI_TTS -> geminiTts
        AiSpeechCredentialField.MINIMAX_TTS -> minimaxTts
        AiSpeechCredentialField.MIMO_ASR -> mimoAsr
        AiSpeechCredentialField.MIMO_TTS -> mimoTts
        AiSpeechCredentialField.DEEPSEEK_ASR -> deepseekAsr
        AiSpeechCredentialField.DEEPSEEK_TTS -> deepseekTts
        AiSpeechCredentialField.OPENAI_ASR -> openaiAsr
        AiSpeechCredentialField.OPENAI_TTS -> openaiTts
        AiSpeechCredentialField.OSS_KEY_ID -> ossAccessKeyId
        AiSpeechCredentialField.OSS_KEY_SECRET -> ossAccessKeySecret
    }

    /**
     * 写入指定字段的凭据。
     *
     * @param field 凭据字段
     * @param value 新凭据，去除首尾空白
     * @return 更新后的凭据
     * @author Joker.X
     */
    fun withValue(field: AiSpeechCredentialField, value: String): AiSpeechCredentials {
        val trimmed = value.trim()
        return when (field) {
            AiSpeechCredentialField.QWEN_ASR -> copy(qwenAsr = trimmed)
            AiSpeechCredentialField.QWEN_TTS -> copy(qwenTts = trimmed)
            AiSpeechCredentialField.DOUBAO_ASR -> copy(doubaoAsr = trimmed)
            AiSpeechCredentialField.DOUBAO_TTS -> copy(doubaoTts = trimmed)
            AiSpeechCredentialField.GEMINI_TTS -> copy(geminiTts = trimmed)
            AiSpeechCredentialField.MINIMAX_TTS -> copy(minimaxTts = trimmed)
            AiSpeechCredentialField.MIMO_ASR -> copy(mimoAsr = trimmed)
            AiSpeechCredentialField.MIMO_TTS -> copy(mimoTts = trimmed)
            AiSpeechCredentialField.DEEPSEEK_ASR -> copy(deepseekAsr = trimmed)
            AiSpeechCredentialField.DEEPSEEK_TTS -> copy(deepseekTts = trimmed)
            AiSpeechCredentialField.OPENAI_ASR -> copy(openaiAsr = trimmed)
            AiSpeechCredentialField.OPENAI_TTS -> copy(openaiTts = trimmed)
            AiSpeechCredentialField.OSS_KEY_ID -> copy(ossAccessKeyId = trimmed)
            AiSpeechCredentialField.OSS_KEY_SECRET -> copy(ossAccessKeySecret = trimmed)
        }
    }

    /**
     * 是否已配置指定字段的凭据。
     *
     * @param field 凭据字段
     * @return 已配置且非空时为 true
     * @author Joker.X
     */
    fun hasValue(field: AiSpeechCredentialField): Boolean = value(field).isNotBlank()

    /**
     * 凭据摘要，禁止输出密钥。
     *
     * @return 固定脱敏文本
     * @author Joker.X
     */
    override fun toString(): String = "AiSpeechCredentials(redacted)"
}

/**
 * 语音凭据的 JSON 编解码。
 *
 * 解码容忍未知字段与缺失字段，非法 JSON 回落空凭据；凭据缺失只影响对应服务商，不影响其他配置。
 *
 * @author Joker.X
 */
internal object AiSpeechCredentialsCodec {

    /** 凭据编解码器。 */
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param credentials 语音凭据
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(credentials: AiSpeechCredentials): String =
        json.encodeToString(AiSpeechCredentials.serializer(), credentials)

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 语音凭据，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiSpeechCredentials? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiSpeechCredentials.serializer(), text)
        }.getOrNull()
    }
}
