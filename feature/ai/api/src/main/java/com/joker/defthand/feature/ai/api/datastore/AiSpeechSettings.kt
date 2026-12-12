package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 语音设置。
 *
 * 语音识别偏好与语音播报偏好分开保存。播报由 [AiTtsProvider] 决定使用系统引擎还是某个云端服务商，
 * 识别由 [AiAsrProvider] 决定；各服务商的地域、地址、模型与音色来自 [AiSpeechProvider] 中的配置对象。
 * 凭据不在本对象内，单独由 `AiSpeechCredentials` 保存，避免普通配置导出带出密钥。
 *
 * 语速与音调限制在系统 TTS 接受的区间内，避免非法值导致引擎初始化失败。
 * 枚举与数值区间都是持久化格式，重命名会破坏已保存设置。
 *
 * @param recognitionEnabled 是否启用语音识别
 * @param recognitionLanguage 语音识别语言
 * @param synthesisEnabled 是否启用语音播报，由 [ttsProvider] 派生，仅用于兼容旧版本
 * @param synthesisLanguage 语音播报语言
 * @param speechRate 系统播报语速，1.0 为系统默认
 * @param pitch 系统播报音调，1.0 为系统默认
 * @param autoSpeak 是否自动朗读模型回复
 * @param ttsProvider 语音播报服务商
 * @param asrProvider 语音识别服务商
 * @param qwen 千问连接配置
 * @param doubao 豆包连接配置
 * @param gemini Gemini 合成配置
 * @param minimax MiniMax 合成配置
 * @param mimo MiMo 语音配置
 * @param deepseek DeepSeek 语音配置
 * @param autoSendOnPause 识别停顿后是否自动发送
 * @param autoSendSilenceMs 判定停顿的静音时长，单位毫秒
 * @param refineTranscript 是否在回填前对识别结果做智能纠错
 * @author Joker.X
 */
@Serializable
data class AiSpeechSettings(
    val recognitionEnabled: Boolean = false,
    val recognitionLanguage: AiSpeechLanguage = AiSpeechLanguage.SYSTEM,
    val synthesisEnabled: Boolean = true,
    val synthesisLanguage: AiSpeechLanguage = AiSpeechLanguage.SYSTEM,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val autoSpeak: Boolean = false,
    val ttsProvider: AiTtsProvider = AiTtsProvider.SYSTEM,
    val asrProvider: AiAsrProvider = AiAsrProvider.SYSTEM,
    val qwen: AiQwenSpeechConfig = AiQwenSpeechConfig(),
    val doubao: AiDoubaoSpeechConfig = AiDoubaoSpeechConfig(),
    val gemini: AiGeminiSpeechConfig = AiGeminiSpeechConfig(),
    val minimax: AiMiniMaxSpeechConfig = AiMiniMaxSpeechConfig(),
    val mimo: AiMimoSpeechConfig = AiMimoSpeechConfig(),
    val deepseek: AiDeepSeekSpeechConfig = AiDeepSeekSpeechConfig(),
    val autoSendOnPause: Boolean = true,
    val autoSendSilenceMs: Int = DEFAULT_AUTO_SEND_SILENCE_MS,
    val refineTranscript: Boolean = false,
) {

    /**
     * 收敛数值区间，并把旧版本只保存的播报开关映射为服务商。
     *
     * 旧版本用 [synthesisEnabled] 表示系统播报开关，没有服务商字段；读取时若播报已关闭且服务商仍是
     * 默认系统引擎，则映射为关闭，保证升级后不会突然开始朗读。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): AiSpeechSettings {
        val provider = if (!synthesisEnabled && ttsProvider == AiTtsProvider.SYSTEM) {
            AiTtsProvider.NONE
        } else {
            ttsProvider
        }
        return copy(
            speechRate = speechRate.coerceIn(MIN_RATE, MAX_RATE),
            pitch = pitch.coerceIn(MIN_PITCH, MAX_PITCH),
            ttsProvider = provider,
            synthesisEnabled = provider != AiTtsProvider.NONE,
            autoSendSilenceMs = autoSendSilenceMs.coerceIn(MIN_AUTO_SEND_SILENCE_MS, MAX_AUTO_SEND_SILENCE_MS),
            minimax = minimax.copy(speed = minimax.speed.coerceIn(MIN_RATE, MAX_RATE)),
            gemini = gemini.copy(style = gemini.style.take(MAX_STYLE_LENGTH)),
            mimo = mimo.copy(style = mimo.style.take(MAX_STYLE_LENGTH)),
        )
    }

    companion object {

        /** 语速下限。 */
        const val MIN_RATE = 0.5f

        /** 语速上限。 */
        const val MAX_RATE = 2.0f

        /** 音调下限。 */
        const val MIN_PITCH = 0.5f

        /** 音调上限。 */
        const val MAX_PITCH = 2.0f

        /** 默认停顿判定时长，单位毫秒。 */
        const val DEFAULT_AUTO_SEND_SILENCE_MS = 2_000

        /** 停顿判定时长下限，单位毫秒。 */
        const val MIN_AUTO_SEND_SILENCE_MS = 500

        /** 停顿判定时长上限，单位毫秒。 */
        const val MAX_AUTO_SEND_SILENCE_MS = 10_000

        /** 朗读风格长度上限。 */
        const val MAX_STYLE_LENGTH = 500

        /** 停顿判定时长可选值，单位毫秒。 */
        val AUTO_SEND_SILENCE_OPTIONS = listOf(1_000, 1_500, 2_000, 3_000)
    }
}

/**
 * 语音设置的 JSON 编解码。
 *
 * 解码容忍未知字段与缺失字段，非法 JSON 或非法枚举回落默认设置，保证朗读链路不会因存储损坏中断。
 *
 * @author Joker.X
 */
internal object AiSpeechSettingsCodec {

    /** 设置编解码器。 */
    private val json = Json {
        // 新增字段不破坏旧版本读取。
        ignoreUnknownKeys = true
        // 非法枚举取值回落到字段默认值。
        coerceInputValues = true
        encodeDefaults = true
    }

    /**
     * 编码为 JSON 文本。
     *
     * @param settings 语音设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: AiSpeechSettings): String =
        json.encodeToString(AiSpeechSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 语音设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiSpeechSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            json.decodeFromString(AiSpeechSettings.serializer(), text)
        }.getOrNull()?.normalized()
    }
}
