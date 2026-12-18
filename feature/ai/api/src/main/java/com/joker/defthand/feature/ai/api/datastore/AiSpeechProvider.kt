package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * 语音服务商与连接配置契约。
 *
 * 各服务商的默认地址、地域、模型与音色集中声明，运行期的合成与识别实现只读取这些配置，
 * 不在实现文件中散落常量。枚举均为持久化格式，重命名会破坏已保存设置。
 *
 * @author Joker.X
 */

/**
 * 语音播报服务商。
 *
 * [SYSTEM] 使用系统 TTS 引擎；[NONE] 表示关闭播报。其余服务商走各自的云端合成接口。
 *
 * @author Joker.X
 */
@Serializable
enum class AiTtsProvider {

    /** 关闭播报。 */
    NONE,

    /** 系统语音引擎，无网络与凭据要求，作为保底选项。 */
    SYSTEM,

    /** 千问语音合成。 */
    QWEN,

    /** 豆包语音合成。 */
    DOUBAO,

    /** Gemini 语音合成。 */
    GEMINI,

    /** MiniMax 语音合成。 */
    MINIMAX,

    /** MiMo 语音合成。 */
    MIMO,

    /** DeepSeek 语音合成。 */
    DEEPSEEK,

    /** OpenAI 兼容协议语音合成。 */
    OPENAI_COMPATIBLE,
}

/**
 * 语音识别服务商。
 *
 * [SYSTEM] 使用系统识别服务；[QWEN_REALTIME] 与 [DOUBAO] 为流式识别，[QWEN_FLASH]、[QWEN_FILE]、
 * [MIMO]、[DEEPSEEK]、[OPENAI_COMPATIBLE] 接收整段录音后返回文本。
 *
 * @author Joker.X
 */
@Serializable
enum class AiAsrProvider {

    /** 系统语音识别服务。 */
    SYSTEM,

    /** 千问实时识别。 */
    QWEN_REALTIME,

    /** 千问短音频识别。 */
    QWEN_FLASH,

    /** 千问异步文件转写，音频先上传至 OSS。 */
    QWEN_FILE,

    /** 豆包流式识别。 */
    DOUBAO,

    /** MiMo 整段识别。 */
    MIMO,

    /** DeepSeek 整段识别。 */
    DEEPSEEK,

    /** OpenAI 兼容音频转写。 */
    OPENAI_COMPATIBLE,
}

/**
 * 语音服务地域。
 *
 * 千问按地域区分国内与国际站点，其余服务商使用单一站点。
 *
 * @author Joker.X
 */
@Serializable
enum class AiSpeechRegion {

    /** 国内站点。 */
    BEIJING,

    /** 国际站点。 */
    SINGAPORE,
}

/**
 * 语音设置语言。
 *
 * 跟随系统时使用设备当前区域语言；固定语言用于避免系统语言变化影响朗读与识别效果。
 *
 * @author Joker.X
 */
@Serializable
enum class AiSpeechLanguage {

    /** 跟随系统区域语言。 */
    SYSTEM,

    /** 简体中文。 */
    CHINESE,

    /** 美式英语。 */
    ENGLISH,
}

/**
 * MiMo 识别语言。
 *
 * @param apiId 接口使用的语言标识
 * @author Joker.X
 */
@Serializable
enum class AiMimoAsrLanguage(val apiId: String) {

    /** 自动识别。 */
    AUTO("auto"),

    /** 中文。 */
    CHINESE("zh"),

    /** 英文。 */
    ENGLISH("en"),
}

/**
 * 兼容旧版以闭集枚举名落盘的模型字段。
 *
 * 升级后模型按开放模型标识字符串持久化，旧枚举名在读取时映射为对应的模型标识，
 * 新模型发布时无需修改客户端枚举。
 *
 * @param serialName 序列化描述名
 * @param legacyMapping 旧枚举名到模型标识的映射
 * @author Joker.X
 */
internal open class AiLegacyMappedModelIdSerializer(
    serialName: String,
    private val legacyMapping: Map<String, String>,
) : KSerializer<String> {

    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(serialName, PrimitiveKind.STRING)

    /**
     * 读取模型标识，旧枚举名映射为对应模型 ID。
     *
     * @param decoder 解码器
     * @return 模型标识
     */
    override fun deserialize(decoder: Decoder): String {
        val raw = decoder.decodeString().trim()
        return legacyMapping[raw] ?: raw
    }

    /**
     * 写入模型标识，去除首尾空白并转换旧枚举名。
     *
     * @param encoder 编码器
     * @param value 模型标识
     */
    override fun serialize(encoder: Encoder, value: String) {
        val trimmed = value.trim()
        encoder.encodeString(legacyMapping[trimmed] ?: trimmed)
    }
}

/** Gemini 播报模型标识序列化器，兼容旧版 FLASH 与 FLASH_LITE 枚举名。 */
internal object AiGeminiTtsModelIdSerializer : AiLegacyMappedModelIdSerializer(
    serialName = "AiGeminiTtsModelId",
    legacyMapping = mapOf(
        "FLASH" to AiSpeechDefaults.GEMINI_TTS_MODEL,
        "FLASH_LITE" to AiSpeechDefaults.GEMINI_TTS_MODEL_LITE,
    ),
)

/** MiniMax 播报模型标识序列化器，兼容旧版 TURBO 与 HD 枚举名。 */
internal object AiMiniMaxTtsModelIdSerializer : AiLegacyMappedModelIdSerializer(
    serialName = "AiMiniMaxTtsModelId",
    legacyMapping = mapOf(
        "TURBO" to AiSpeechDefaults.MINIMAX_TTS_MODEL,
        "HD" to AiSpeechDefaults.MINIMAX_TTS_MODEL_HD,
    ),
)

/**
 * 语音配置默认值。
 *
 * 默认模型标识、默认地址与默认音色集中声明，供配置模型、目录与校验共用。
 *
 * @author Joker.X
 */
object AiSpeechDefaults {

    /** MiMo 服务根地址。 */
    const val MIMO_BASE_URL = "https://api.xiaomimimo.com/v1"

    /** DeepSeek 服务根地址。 */
    const val DEEPSEEK_BASE_URL = "https://api.deepseek.com"

    /** OpenAI 服务根地址。 */
    const val OPENAI_BASE_URL = "https://api.openai.com/v1"

    /** Gemini 默认播报模型。 */
    const val GEMINI_TTS_MODEL = "gemini-3.8-flash-tts"

    /** Gemini 轻量播报模型。 */
    const val GEMINI_TTS_MODEL_LITE = "gemini-3.8-flash-lite-tts"

    /** MiniMax 默认播报模型。 */
    const val MINIMAX_TTS_MODEL = "speech-2.8-turbo"

    /** MiniMax 高保真播报模型。 */
    const val MINIMAX_TTS_MODEL_HD = "speech-2.8-hd"

    /** MiMo 默认识别模型。 */
    const val MIMO_ASR_MODEL = "mimo-v2.5-asr"

    /** MiMo 默认播报模型。 */
    const val MIMO_TTS_MODEL = "mimo-v2.5-tts"

    /** OpenAI 兼容默认识别模型。 */
    const val OPENAI_ASR_MODEL = "gpt-transcribe"

    /** OpenAI 兼容默认播报模型。 */
    const val OPENAI_TTS_MODEL = "gpt-4o-mini-tts"
}

/**
 * 千问语音连接配置。
 *
 * 识别与播报各自保存一份配置；模型、流式模型、短音频模型与文件模型均使用开放模型标识，
 * 留空时按服务能力取默认值。
 *
 * @param region 服务地域
 * @param baseUrl 自定义地址，空字符串表示按地域取官方地址
 * @param voice 播报音色
 * @param model 实时识别或播报主模型标识
 * @param streamModel 播报实时 WebSocket 模型覆写
 * @param flashModel 短音频识别模型标识
 * @param fileModel 异步文件转写模型标识
 * @author Joker.X
 */
@Serializable
data class AiQwenSpeechConfig(
    val region: AiSpeechRegion = AiSpeechRegion.BEIJING,
    val baseUrl: String = "",
    val voice: String = "Cherry",
    val model: String = "",
    val streamModel: String = "",
    val flashModel: String = "",
    val fileModel: String = "",
) {

    /**
     * 解析实际服务地址。
     *
     * @return 不含结尾斜杠的服务地址
     * @author Joker.X
     */
    fun endpoint(): String = baseUrl.trim().trimEnd('/').ifEmpty {
        if (region == AiSpeechRegion.BEIJING) {
            "https://dashscope.aliyuncs.com"
        } else {
            "https://dashscope-intl.aliyuncs.com"
        }
    }
}

/**
 * 豆包语音连接配置。
 *
 * 识别与播报各自保存一份配置。新版使用单凭据鉴权；旧版需要应用标识与访问密钥两个值，
 * [legacyAuth] 决定鉴权头组合。
 *
 * @param baseUrl 服务地址
 * @param legacyAuth 是否使用旧版双凭据鉴权
 * @param appId 旧版鉴权使用的应用标识
 * @param resourceId 接口资源标识，空字符串表示按能力取默认值
 * @param model 可选子模型标识：播报对应请求体 model，识别对应 model_name
 * @param voice 播报音色
 * @author Joker.X
 */
@Serializable
data class AiDoubaoSpeechConfig(
    val baseUrl: String = "https://openspeech.bytedance.com",
    val legacyAuth: Boolean = false,
    val appId: String = "",
    val resourceId: String = "",
    val model: String = "",
    val voice: String = "zh_female_vv_uranus_bigtts",
)

/**
 * Gemini 语音合成配置。
 *
 * @param baseUrl 服务地址
 * @param model 合成模型标识
 * @param voice 音色
 * @param style 朗读风格，最长 500 字
 * @author Joker.X
 */
@Serializable
data class AiGeminiSpeechConfig(
    val baseUrl: String = "https://generativelanguage.googleapis.com",
    @Serializable(with = AiGeminiTtsModelIdSerializer::class)
    val model: String = AiSpeechDefaults.GEMINI_TTS_MODEL,
    val voice: String = "Kore",
    val style: String = "",
)

/**
 * MiniMax 语音合成配置。
 *
 * @param baseUrl 服务地址
 * @param model 合成模型标识
 * @param voice 音色
 * @param speed 语速，0.5 到 2 倍
 * @author Joker.X
 */
@Serializable
data class AiMiniMaxSpeechConfig(
    val baseUrl: String = "https://api.minimax.cn",
    @Serializable(with = AiMiniMaxTtsModelIdSerializer::class)
    val model: String = AiSpeechDefaults.MINIMAX_TTS_MODEL,
    val voice: String = "female-chengshu",
    val speed: Float = 1f,
)

/**
 * MiMo 识别配置。
 *
 * @param baseUrl 服务地址
 * @param language 识别语言
 * @param model 识别模型标识
 * @author Joker.X
 */
@Serializable
data class AiMimoAsrConfig(
    val baseUrl: String = AiSpeechDefaults.MIMO_BASE_URL,
    val language: AiMimoAsrLanguage = AiMimoAsrLanguage.AUTO,
    val model: String = AiSpeechDefaults.MIMO_ASR_MODEL,
)

/**
 * MiMo 播报配置。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param style 朗读风格，最长 500 字
 * @param model 播报模型标识
 * @author Joker.X
 */
@Serializable
data class AiMimoTtsConfig(
    val baseUrl: String = AiSpeechDefaults.MIMO_BASE_URL,
    val voice: String = "mimo_default",
    val style: String = "",
    val model: String = AiSpeechDefaults.MIMO_TTS_MODEL,
)

/**
 * DeepSeek 识别配置。
 *
 * @param baseUrl 服务地址
 * @author Joker.X
 */
@Serializable
data class AiDeepSeekAsrConfig(
    val baseUrl: String = AiSpeechDefaults.DEEPSEEK_BASE_URL,
)

/**
 * DeepSeek 播报配置。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param filterMarkdown 合成前是否由服务端剔除 Markdown 标记
 * @author Joker.X
 */
@Serializable
data class AiDeepSeekTtsConfig(
    val baseUrl: String = AiSpeechDefaults.DEEPSEEK_BASE_URL,
    val voice: String = "stella",
    val filterMarkdown: Boolean = true,
)

/**
 * OpenAI 兼容音频转写配置。
 *
 * @param baseUrl 服务地址，包含版本路径
 * @param model 转写模型标识
 * @param language 可选 ISO-639-1 语言代码，留空由服务端自动检测
 * @author Joker.X
 */
@Serializable
data class AiOpenAiAsrConfig(
    val baseUrl: String = AiSpeechDefaults.OPENAI_BASE_URL,
    val model: String = AiSpeechDefaults.OPENAI_ASR_MODEL,
    val language: String = "",
)

/**
 * OpenAI 兼容语音合成配置。
 *
 * @param baseUrl 服务地址，包含版本路径
 * @param model 合成模型标识
 * @param voice 音色
 * @param speed 语速，0.25 到 4 倍
 * @param instructions 自然语言朗读风格，最长 500 字
 * @author Joker.X
 */
@Serializable
data class AiOpenAiTtsConfig(
    val baseUrl: String = AiSpeechDefaults.OPENAI_BASE_URL,
    val model: String = AiSpeechDefaults.OPENAI_TTS_MODEL,
    val voice: String = "alloy",
    val speed: Float = 1f,
    val instructions: String = "",
)

/**
 * 千问文件转写使用的 OSS 临时存储配置。
 *
 * 录音以私有对象上传，签名读取链接交给文件转写服务，任务结束后删除对象。
 *
 * @param region OSS 地域标识
 * @param endpoint OSS 地域域名
 * @param bucket 存储桶名称
 * @param prefix 对象目录前缀
 * @author Joker.X
 */
@Serializable
data class AiSpeechOssConfig(
    val region: String = "cn-beijing",
    val endpoint: String = "https://oss-cn-beijing.aliyuncs.com",
    val bucket: String = "",
    val prefix: String = "defthand-speech/",
)

/**
 * 语音凭据字段。
 *
 * 播报与识别分别保存凭据，同一服务商可以为两种能力配置不同的 Key。
 *
 * @author Joker.X
 */
enum class AiSpeechCredentialField {

    /** 千问识别。 */
    QWEN_ASR,

    /** 千问播报。 */
    QWEN_TTS,

    /** 豆包识别。 */
    DOUBAO_ASR,

    /** 豆包播报。 */
    DOUBAO_TTS,

    /** Gemini 播报。 */
    GEMINI_TTS,

    /** MiniMax 播报。 */
    MINIMAX_TTS,

    /** MiMo 识别。 */
    MIMO_ASR,

    /** MiMo 播报。 */
    MIMO_TTS,

    /** DeepSeek 识别。 */
    DEEPSEEK_ASR,

    /** DeepSeek 播报。 */
    DEEPSEEK_TTS,

    /** OpenAI 兼容识别。 */
    OPENAI_ASR,

    /** OpenAI 兼容播报。 */
    OPENAI_TTS,

    /** OSS AccessKey ID。 */
    OSS_KEY_ID,

    /** OSS AccessKey Secret。 */
    OSS_KEY_SECRET,
}

/**
 * 播报服务商使用的凭据字段。
 *
 * @return 需要凭据的字段，系统播报或关闭时返回 null
 * @author Joker.X
 */
fun AiTtsProvider.credentialField(): AiSpeechCredentialField? = when (this) {
    AiTtsProvider.NONE, AiTtsProvider.SYSTEM -> null
    AiTtsProvider.QWEN -> AiSpeechCredentialField.QWEN_TTS
    AiTtsProvider.DOUBAO -> AiSpeechCredentialField.DOUBAO_TTS
    AiTtsProvider.GEMINI -> AiSpeechCredentialField.GEMINI_TTS
    AiTtsProvider.MINIMAX -> AiSpeechCredentialField.MINIMAX_TTS
    AiTtsProvider.MIMO -> AiSpeechCredentialField.MIMO_TTS
    AiTtsProvider.DEEPSEEK -> AiSpeechCredentialField.DEEPSEEK_TTS
    AiTtsProvider.OPENAI_COMPATIBLE -> AiSpeechCredentialField.OPENAI_TTS
}

/**
 * 识别服务商使用的凭据字段。
 *
 * @return 需要凭据的字段，系统识别时返回 null
 * @author Joker.X
 */
fun AiAsrProvider.credentialField(): AiSpeechCredentialField? = when (this) {
    AiAsrProvider.SYSTEM -> null
    AiAsrProvider.QWEN_REALTIME, AiAsrProvider.QWEN_FLASH, AiAsrProvider.QWEN_FILE ->
        AiSpeechCredentialField.QWEN_ASR
    AiAsrProvider.DOUBAO -> AiSpeechCredentialField.DOUBAO_ASR
    AiAsrProvider.MIMO -> AiSpeechCredentialField.MIMO_ASR
    AiAsrProvider.DEEPSEEK -> AiSpeechCredentialField.DEEPSEEK_ASR
    AiAsrProvider.OPENAI_COMPATIBLE -> AiSpeechCredentialField.OPENAI_ASR
}

/**
 * 识别服务商是否为流式识别。
 *
 * 流式识别由服务端断句，整段识别需要在本地判定停顿后结束录音。
 *
 * @return 服务端断句时为 true
 * @author Joker.X
 */
fun AiAsrProvider.usesServerEndpoint(): Boolean = when (this) {
    AiAsrProvider.QWEN_REALTIME, AiAsrProvider.DOUBAO -> true
    AiAsrProvider.SYSTEM, AiAsrProvider.QWEN_FLASH, AiAsrProvider.QWEN_FILE, AiAsrProvider.MIMO,
    AiAsrProvider.DEEPSEEK, AiAsrProvider.OPENAI_COMPATIBLE -> false
}

/**
 * 识别服务商是否支持停顿后自动发送。
 *
 * 流式识别由服务端或客户端静音监测断句；系统识别保留本地静音监测能力。
 *
 * @return 支持停顿自动发送时为 true
 * @author Joker.X
 */
fun AiAsrProvider.supportsPauseAutoSend(): Boolean =
    usesServerEndpoint() || this == AiAsrProvider.SYSTEM

/**
 * 识别服务商是否使用千问的地域与地址配置。
 *
 * @return 使用千问连接配置时为 true
 * @author Joker.X
 */
fun AiAsrProvider.usesQwenEndpoint(): Boolean =
    this == AiAsrProvider.QWEN_REALTIME || this == AiAsrProvider.QWEN_FLASH || this == AiAsrProvider.QWEN_FILE
