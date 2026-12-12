package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable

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
}

/**
 * 语音识别服务商。
 *
 * [SYSTEM] 使用系统识别服务；[QWEN_REALTIME] 与 [DOUBAO] 为流式识别，[QWEN_FLASH]、[MIMO]、
 * [DEEPSEEK] 接收整段录音后返回文本。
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

    /** 豆包流式识别。 */
    DOUBAO,

    /** MiMo 整段识别。 */
    MIMO,

    /** DeepSeek 整段识别。 */
    DEEPSEEK,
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
 * Gemini 语音合成模型。
 *
 * @param apiId 接口使用的模型标识
 * @author Joker.X
 */
@Serializable
enum class AiGeminiTtsModel(val apiId: String) {

    /** 标准合成模型。 */
    FLASH("gemini-3.8-flash-tts"),

    /** 轻量合成模型。 */
    FLASH_LITE("gemini-3.8-flash-lite-tts"),
}

/**
 * MiniMax 语音合成模型。
 *
 * @param apiId 接口使用的模型标识
 * @author Joker.X
 */
@Serializable
enum class AiMiniMaxTtsModel(val apiId: String) {

    /** 低延迟模型。 */
    TURBO("speech-2.8-turbo"),

    /** 高保真模型。 */
    HD("speech-2.8-hd"),
}

/**
 * 千问语音连接配置。
 *
 * @param region 服务地域
 * @param baseUrl 自定义地址，空字符串表示按地域取官方地址
 * @param voice 播报音色
 * @author Joker.X
 */
@Serializable
data class AiQwenSpeechConfig(
    val region: AiSpeechRegion = AiSpeechRegion.BEIJING,
    val baseUrl: String = "",
    val voice: String = "Cherry",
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
 * 新版使用单凭据鉴权；旧版需要应用标识与访问密钥两个值，[legacyAuth] 决定鉴权头组合。
 *
 * @param baseUrl 服务地址
 * @param legacyAuth 是否使用旧版双凭据鉴权
 * @param appId 旧版鉴权使用的应用标识
 * @param resourceId 接口资源标识，空字符串表示按能力取默认值
 * @param voice 播报音色
 * @author Joker.X
 */
@Serializable
data class AiDoubaoSpeechConfig(
    val baseUrl: String = "https://openspeech.bytedance.com",
    val legacyAuth: Boolean = false,
    val appId: String = "",
    val resourceId: String = "",
    val voice: String = "zh_female_vv_uranus_bigtts",
)

/**
 * Gemini 语音合成配置。
 *
 * @param baseUrl 服务地址
 * @param model 合成模型
 * @param voice 音色
 * @param style 朗读风格，最长 500 字
 * @author Joker.X
 */
@Serializable
data class AiGeminiSpeechConfig(
    val baseUrl: String = "https://generativelanguage.googleapis.com",
    val model: AiGeminiTtsModel = AiGeminiTtsModel.FLASH,
    val voice: String = "Kore",
    val style: String = "",
)

/**
 * MiniMax 语音合成配置。
 *
 * @param baseUrl 服务地址
 * @param model 合成模型
 * @param voice 音色
 * @param speed 语速，0.5 到 2 倍
 * @author Joker.X
 */
@Serializable
data class AiMiniMaxSpeechConfig(
    val baseUrl: String = "https://api.minimax.cn",
    val model: AiMiniMaxTtsModel = AiMiniMaxTtsModel.TURBO,
    val voice: String = "female-chengshu",
    val speed: Float = 1f,
)

/**
 * MiMo 语音配置。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param style 朗读风格，最长 500 字
 * @param language 识别语言
 * @author Joker.X
 */
@Serializable
data class AiMimoSpeechConfig(
    val baseUrl: String = "https://api.xiaomimimo.com/v1",
    val voice: String = "mimo_default",
    val style: String = "",
    val language: AiMimoAsrLanguage = AiMimoAsrLanguage.AUTO,
)

/**
 * DeepSeek 语音配置。
 *
 * @param baseUrl 服务地址
 * @param voice 播报音色
 * @param filterMarkdown 合成前是否由服务端剔除 Markdown 标记
 * @author Joker.X
 */
@Serializable
data class AiDeepSeekSpeechConfig(
    val baseUrl: String = "https://api.deepseek.com",
    val voice: String = "stella",
    val filterMarkdown: Boolean = true,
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
}

/**
 * 识别服务商使用的凭据字段。
 *
 * @return 需要凭据的字段，系统识别时返回 null
 * @author Joker.X
 */
fun AiAsrProvider.credentialField(): AiSpeechCredentialField? = when (this) {
    AiAsrProvider.SYSTEM -> null
    AiAsrProvider.QWEN_REALTIME, AiAsrProvider.QWEN_FLASH -> AiSpeechCredentialField.QWEN_ASR
    AiAsrProvider.DOUBAO -> AiSpeechCredentialField.DOUBAO_ASR
    AiAsrProvider.MIMO -> AiSpeechCredentialField.MIMO_ASR
    AiAsrProvider.DEEPSEEK -> AiSpeechCredentialField.DEEPSEEK_ASR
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
    AiAsrProvider.SYSTEM, AiAsrProvider.QWEN_FLASH, AiAsrProvider.MIMO, AiAsrProvider.DEEPSEEK -> false
}

/**
 * 识别服务商是否使用千问的地域与地址配置。
 *
 * @return 使用千问连接配置时为 true
 * @author Joker.X
 */
fun AiAsrProvider.usesQwenEndpoint(): Boolean =
    this == AiAsrProvider.QWEN_REALTIME || this == AiAsrProvider.QWEN_FLASH
