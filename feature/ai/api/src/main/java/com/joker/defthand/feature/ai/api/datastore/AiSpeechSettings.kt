package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json

/**
 * 语音设置。
 *
 * 语音识别偏好与语音播报偏好分开保存。播报由 [AiTtsProvider] 决定使用系统引擎还是某个云端服务商，
 * 识别由 [AiAsrProvider] 决定；各服务商的地域、地址、模型与音色来自各自独立的配置对象。
 * 凭据不在本对象内，单独由 `AiSpeechCredentials` 保存，避免普通配置导出带出密钥。
 *
 * 语速与音调限制在系统 TTS 接受的区间内，避免非法值导致引擎初始化失败。
 * 枚举与数值区间都是持久化格式，重命名会破坏已保存设置。
 *
 * @param recognitionEnabled 是否启用语音识别
 * @param recognitionLanguage 系统语音识别的语言
 * @param synthesisEnabled 是否启用语音播报，由 [ttsProvider] 派生，仅用于兼容旧版本
 * @param synthesisLanguage 系统播报语言
 * @param speechRate 系统播报语速，1.0 为系统默认
 * @param pitch 系统播报音调，1.0 为系统默认
 * @param autoSpeak 助手浮窗回答完成后是否自动朗读
 * @param ttsProvider 语音播报服务商
 * @param asrProvider 语音识别服务商
 * @param qwen 千问播报连接配置
 * @param doubao 豆包播报连接配置
 * @param qwenAsr 千问识别连接配置
 * @param doubaoAsr 豆包识别连接配置
 * @param gemini Gemini 合成配置
 * @param minimax MiniMax 合成配置
 * @param mimo 旧版本共用的 MiMo 配置，仅用于兼容迁移
 * @param deepseek 旧版本共用的 DeepSeek 配置，仅用于兼容迁移
 * @param mimoAsr MiMo 识别配置
 * @param mimoTts MiMo 播报配置
 * @param deepseekAsr DeepSeek 识别配置
 * @param deepseekTts DeepSeek 播报配置
 * @param openaiAsr OpenAI 兼容音频转写配置
 * @param openaiTts OpenAI 兼容语音合成配置
 * @param oss 千问文件转写使用的 OSS 临时存储配置
 * @param autoSendOnPause 识别停顿后是否自动发送
 * @param autoSendSilenceMs 判定停顿的静音时长，单位毫秒；0 表示不自动发送
 * @param refineTranscript 是否在回填前对识别结果做智能纠错
 * @param chatAutoSpeak 聊天页回答完成后是否自动朗读最终回答
 * @param language 千问识别语言代码，空字符串表示自动检测
 * @param mimoLanguage 旧版本保存的 MiMo 识别语言枚举名，仅用于迁移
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
    val autoSendOnPause: Boolean = false,
    val autoSendSilenceMs: Int = DEFAULT_AUTO_SEND_SILENCE_MS,
    val refineTranscript: Boolean = true,
    val chatAutoSpeak: Boolean = false,
    val language: String = "",
    val qwenAsr: AiQwenSpeechConfig = AiQwenSpeechConfig(),
    val doubaoAsr: AiDoubaoSpeechConfig = AiDoubaoSpeechConfig(),
    val mimoAsr: AiMimoAsrConfig = AiMimoAsrConfig(),
    val mimoTts: AiMimoTtsConfig = AiMimoTtsConfig(),
    val deepseekAsr: AiDeepSeekAsrConfig = AiDeepSeekAsrConfig(),
    val deepseekTts: AiDeepSeekTtsConfig = AiDeepSeekTtsConfig(),
    val openaiAsr: AiOpenAiAsrConfig = AiOpenAiAsrConfig(),
    val openaiTts: AiOpenAiTtsConfig = AiOpenAiTtsConfig(),
    val oss: AiSpeechOssConfig = AiSpeechOssConfig(),
    val mimoLanguage: String = "",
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
            minimax = minimax.copy(
                speed = normalizeFinite(minimax.speed, 1f).coerceIn(MIN_RATE, MAX_RATE),
                model = normalizeAiModelId(minimax.model, AiSpeechDefaults.MINIMAX_TTS_MODEL, legacyMiniMaxModelMap),
            ),
            gemini = gemini.copy(
                style = gemini.style.take(MAX_STYLE_LENGTH),
                model = normalizeAiModelId(gemini.model, AiSpeechDefaults.GEMINI_TTS_MODEL, legacyGeminiModelMap),
            ),
            mimo = mimo.copy(style = mimo.style.take(MAX_STYLE_LENGTH)),
            openaiTts = openaiTts.copy(
                speed = normalizeFinite(openaiTts.speed, 1f).coerceIn(OPENAI_MIN_SPEED, OPENAI_MAX_SPEED),
                instructions = openaiTts.instructions.take(MAX_STYLE_LENGTH),
                model = openaiTts.model.trim(),
                voice = openaiTts.voice.trim(),
            ),
            // OSS 地址与签名使用同一份去除首尾空白的字段，避免粘贴内容带空白导致签名不一致。
            oss = oss.copy(
                region = oss.region.trim(),
                endpoint = oss.endpoint.trim(),
                bucket = oss.bucket.trim(),
                prefix = oss.prefix.trim(),
            ),
        )
    }

    /**
     * 补齐旧版本共用配置未携带的识别与播报专属字段。
     *
     * 旧版本的 MiMo 与 DeepSeek 共享一份配置，升级后拆分为独立的识别与播报配置；
     * 读取时只在独立字段仍为默认值时回填旧值，用户已保存的独立配置不被覆盖。
     *
     * @param legacyMimo 旧版本共用 MiMo 配置
     * @param legacyDeepseek 旧版本共用 DeepSeek 配置
     * @param legacyMimoLanguage 旧版本保存的 MiMo 识别语言枚举名
     * @return 迁移后的设置
     * @author Joker.X
     */
    fun migrateLegacy(
        legacyMimo: AiMimoSpeechConfig,
        legacyDeepseek: AiDeepSeekSpeechConfig,
        legacyMimoLanguage: String,
    ): AiSpeechSettings {
        val migrated = copy(
            mimoAsr = if (mimoAsr == AiMimoAsrConfig()) {
                AiMimoAsrConfig(baseUrl = legacyMimo.baseUrl, model = AiSpeechDefaults.MIMO_ASR_MODEL)
            } else {
                mimoAsr
            },
            mimoTts = if (mimoTts == AiMimoTtsConfig()) {
                AiMimoTtsConfig(
                    baseUrl = legacyMimo.baseUrl,
                    voice = legacyMimo.voice,
                    style = legacyMimo.style,
                    model = AiSpeechDefaults.MIMO_TTS_MODEL,
                )
            } else {
                mimoTts
            },
            deepseekAsr = if (deepseekAsr == AiDeepSeekAsrConfig()) {
                AiDeepSeekAsrConfig(baseUrl = legacyDeepseek.baseUrl)
            } else {
                deepseekAsr
            },
            deepseekTts = if (deepseekTts == AiDeepSeekTtsConfig()) {
                AiDeepSeekTtsConfig(
                    baseUrl = legacyDeepseek.baseUrl,
                    voice = legacyDeepseek.voice,
                    filterMarkdown = legacyDeepseek.filterMarkdown,
                )
            } else {
                deepseekTts
            },
        )
        if (migrated.mimoAsr.language != AiMimoAsrLanguage.AUTO || legacyMimoLanguage.isBlank()) return migrated
        val language = AiMimoAsrLanguage.entries.firstOrNull { it.name == legacyMimoLanguage.trim() } ?: return migrated
        return migrated.copy(mimoAsr = migrated.mimoAsr.copy(language = language))
    }

    /**
     * 读取服务商实际使用的识别语言代码。
     *
     * 千问识别语言为空时使用系统语音识别的语言设置，避免未填写时失去语言约束。
     *
     * @return 语言标签，空字符串表示由服务端自动检测
     * @author Joker.X
     */
    fun qwenLanguage(): String = language.trim().ifEmpty {
        if (recognitionLanguage == AiSpeechLanguage.SYSTEM) "" else recognitionLanguage.toLanguageCode()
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

        /** OpenAI 兼容播报语速下限。 */
        const val OPENAI_MIN_SPEED = 0.25f

        /** OpenAI 兼容播报语速上限。 */
        const val OPENAI_MAX_SPEED = 4.0f

        /** 默认停顿判定时长，单位毫秒。 */
        const val DEFAULT_AUTO_SEND_SILENCE_MS = 2_000

        /** 停顿判定时长下限，单位毫秒。 */
        const val MIN_AUTO_SEND_SILENCE_MS = 0

        /** 停顿判定时长上限，单位毫秒。 */
        const val MAX_AUTO_SEND_SILENCE_MS = 10_000

        /** 朗读风格长度上限。 */
        const val MAX_STYLE_LENGTH = 500

        /** 停顿判定时长可选值，单位毫秒；0 表示只在用户点击完成或松手时发送。 */
        val AUTO_SEND_SILENCE_OPTIONS = listOf(1_000, 1_500, 2_000, 3_000, 0)

        /** 旧版 Gemini 枚举名到模型标识的映射。 */
        private val legacyGeminiModelMap = mapOf(
            "FLASH" to AiSpeechDefaults.GEMINI_TTS_MODEL,
            "FLASH_LITE" to AiSpeechDefaults.GEMINI_TTS_MODEL_LITE,
        )

        /** 旧版 MiniMax 枚举名到模型标识的映射。 */
        private val legacyMiniMaxModelMap = mapOf(
            "TURBO" to AiSpeechDefaults.MINIMAX_TTS_MODEL,
            "HD" to AiSpeechDefaults.MINIMAX_TTS_MODEL_HD,
        )

        /**
         * 收敛模型标识，空白时回落默认值。
         *
         * @param value 已保存的模型标识
         * @param default 默认模型标识
         * @param legacy 旧枚举名映射
         * @return 模型标识
         */
        internal fun normalizeAiModelId(value: String, default: String, legacy: Map<String, String>): String {
            val trimmed = value.trim()
            return legacy[trimmed] ?: trimmed.ifEmpty { default }
        }

        /**
         * 收敛非法浮点数为默认值，避免 NaN 或无穷值绕过区间校验。
         *
         * @param value 原始数值
         * @param default 默认数值
         * @return 有限数值
         */
        internal fun normalizeFinite(value: Float, default: Float): Float =
            if (value.isFinite()) value else default
    }
}

/**
 * 语音设置语言对应的识别语言代码。
 *
 * @return ISO 语言代码
 * @author Joker.X
 */
internal fun AiSpeechLanguage.toLanguageCode(): String = when (this) {
    AiSpeechLanguage.SYSTEM -> ""
    AiSpeechLanguage.CHINESE -> "zh"
    AiSpeechLanguage.ENGLISH -> "en"
}

/**
 * 旧版本共用 MiMo 配置，仅用于读取历史存储内容。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param style 朗读风格
 * @param language 识别语言
 * @author Joker.X
 */
@Serializable
public data class AiMimoSpeechConfig(
    val baseUrl: String = AiSpeechDefaults.MIMO_BASE_URL,
    val voice: String = "mimo_default",
    val style: String = "",
    val language: AiMimoAsrLanguage = AiMimoAsrLanguage.AUTO,
)

/**
 * 旧版本共用 DeepSeek 配置，仅用于读取历史存储内容。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param filterMarkdown 播报是否过滤 Markdown
 * @author Joker.X
 */
@Serializable
public data class AiDeepSeekSpeechConfig(
    val baseUrl: String = AiSpeechDefaults.DEEPSEEK_BASE_URL,
    val voice: String = "stella",
    val filterMarkdown: Boolean = true,
)

/**
 * 语音设置的 JSON 编解码。
 *
 * 解码容忍未知字段与缺失字段，非法 JSON 或非法枚举回落默认设置，保证朗读链路不会因存储损坏中断。
 * 旧版本共用配置在读取时迁移到独立的识别与播报配置。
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

    /** 迁移阶段读取历史字段的解码器。 */
    private val legacyJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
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
     * 解码 JSON 文本并迁移历史字段。
     *
     * @param raw 已保存的 JSON 文本，null 或空白表示未保存
     * @return 语音设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): AiSpeechSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val settings = json.decodeFromString(AiSpeechSettings.serializer(), text)
            // 旧版共用配置位于顶层 mimo 与 deepseek 字段，单独读取历史子对象后再回填独立字段。
            val root = json.parseToJsonElement(text) as? JsonObject
            val legacyMimo = root?.get("mimo")
                ?.let { element -> runCatching { legacyJson.decodeFromJsonElement(AiMimoSpeechConfig.serializer(), element) }.getOrNull() }
                ?: AiMimoSpeechConfig()
            val legacyDeepseek = root?.get("deepseek")
                ?.let { element -> runCatching { legacyJson.decodeFromJsonElement(AiDeepSeekSpeechConfig.serializer(), element) }.getOrNull() }
                ?: AiDeepSeekSpeechConfig()
            settings.migrateLegacy(
                legacyMimo = legacyMimo,
                legacyDeepseek = legacyDeepseek,
                legacyMimoLanguage = settings.mimoLanguage.ifBlank { legacyMimo.language.name },
            )
        }.getOrNull()?.normalized()
    }
}
