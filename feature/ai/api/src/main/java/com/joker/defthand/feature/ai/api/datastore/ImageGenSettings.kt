package com.joker.defthand.feature.ai.api.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * AI 生图设置与各渠道连接配置。
 *
 * 设置对象只保存普通明文选项，独立 API Key 由 [ImageGenCredentials] 另行加密持久化。
 * 枚举名与默认值属于持久化格式，重命名或修改默认取值会破坏已保存配置。
 *
 * @author Joker.X
 */

/**
 * 生图渠道。
 *
 * @param wireValue 持久化与展示负载使用的取值
 * @author Joker.X
 */
@Serializable
enum class ImageGenBackend(val wireValue: String) {
    /** Google Gemini 原生生图接口。 */
    GEMINI("gemini"),

    /** OpenAI 及兼容中转的图片接口。 */
    OPENAI_COMPATIBLE("openai_compatible"),

    /** xAI Grok Imagine 图片接口。 */
    XAI("xai"),

    /** 火山方舟 Seedream 图片接口。 */
    DOUBAO("doubao"),

    /** 阿里云百炼 Qwen-Image 多模态接口。 */
    QWEN("qwen"),

    /** 硅基流动图片接口。 */
    SILICONFLOW("siliconflow"),
    ;

    companion object {
        /**
         * 按持久化取值查找渠道。
         *
         * @param value 持久化取值，忽略大小写与首尾空白
         * @return 匹配的渠道，未知或为空时为 [GEMINI]
         * @author Joker.X
         */
        fun fromWireValue(value: String?): ImageGenBackend =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: GEMINI
    }
}

/**
 * 画面宽高比。
 *
 * @param wireValue 接口参数与持久化使用的取值
 * @author Joker.X
 */
@Serializable
enum class ImageGenAspectRatio(val wireValue: String) {
    /** 自动，遵循默认偏好或参考图比例。 */
    AUTO("auto"),

    /** 1:1 正方形。 */
    RATIO_1_1("1:1"),

    /** 16:9 横屏。 */
    RATIO_16_9("16:9"),

    /** 9:16 竖屏。 */
    RATIO_9_16("9:16"),

    /** 4:3 横图。 */
    RATIO_4_3("4:3"),

    /** 3:4 竖图。 */
    RATIO_3_4("3:4"),

    /** 3:2 横图。 */
    RATIO_3_2("3:2"),

    /** 2:3 竖图。 */
    RATIO_2_3("2:3"),
    ;

    companion object {
        /**
         * 按持久化取值查找宽高比。
         *
         * @param value 持久化取值，忽略大小写与首尾空白
         * @return 匹配的宽高比，未知或为空时为 [AUTO]
         * @author Joker.X
         */
        fun fromWireValue(value: String?): ImageGenAspectRatio {
            val normalized = value?.trim()?.lowercase() ?: return AUTO
            return entries.firstOrNull { it.wireValue == normalized } ?: AUTO
        }
    }
}

/**
 * 清晰度档位。
 *
 * @param wireValue 模型参数与持久化使用的档位名称
 * @author Joker.X
 */
@Serializable
enum class ImageGenResolution(val wireValue: String) {
    /** 标准档位。 */
    R_1K("1K"),

    /** 高清档位。 */
    R_2K("2K"),

    /** 超清档位。 */
    R_4K("4K"),
    ;

    companion object {
        /**
         * 按持久化取值查找档位。
         *
         * @param value 档位名称或兼容别名，忽略大小写与首尾空白
         * @return 匹配的档位，未知或为空时为 [R_1K]
         * @author Joker.X
         */
        fun fromWireValue(value: String?): ImageGenResolution {
            val normalized = value?.trim()?.uppercase() ?: return R_1K
            return when (normalized) {
                "1K", "STANDARD", "LOW", "MEDIUM" -> R_1K
                "2K", "HD", "HIGH" -> R_2K
                "4K", "ULTRA" -> R_4K
                else -> R_1K
            }
        }
    }
}

/**
 * Gemini 接入平台。
 *
 * @author Joker.X
 */
object ImageGenGeminiEndpoint {
    /** AI Studio 的 Interactions 接口。 */
    const val AI_STUDIO = "ai_studio"

    /** Vertex AI 的 generateContent 接口。 */
    const val VERTEX_AI = "vertex_ai"

    /** AI Studio 官方默认接口根地址。 */
    const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

    /** Vertex AI 官方默认接口根地址。 */
    const val DEFAULT_VERTEX_BASE_URL = "https://aiplatform.googleapis.com/v1beta1"

    /** Vertex AI 默认地域。 */
    const val DEFAULT_VERTEX_LOCATION = "global"

    /**
     * 收敛接入平台取值。
     *
     * @param value 持久化取值
     * @return 仅 [VERTEX_AI] 原样保留，其余回落 [AI_STUDIO]
     * @author Joker.X
     */
    fun normalize(value: String?): String = if (value?.trim() == VERTEX_AI) VERTEX_AI else AI_STUDIO
}

/**
 * Gemini 生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识，空字符串表示自动匹配，[ImageGenSettings.STANDALONE_LINK_ID] 表示独立配置
 * @param model 生图模型标识
 * @param baseUrl 自定义接口地址，空字符串表示按接入平台取官方地址
 * @param endpointMode 接入平台，取值见 [ImageGenGeminiEndpoint]
 * @param vertexProject Vertex AI 项目标识，Express 模式为空
 * @param vertexLocation Vertex AI 地域
 * @author Joker.X
 */
@Serializable
data class GeminiImageConfig(
    val linkedProviderId: String = "",
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = "",
    val endpointMode: String = ImageGenGeminiEndpoint.AI_STUDIO,
    val vertexProject: String = "",
    val vertexLocation: String = ImageGenGeminiEndpoint.DEFAULT_VERTEX_LOCATION,
) {
    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "gemini-nano-banana-2.1"
    }
}

/**
 * OpenAI 及兼容渠道生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识
 * @param model 生图模型标识
 * @param baseUrl 接口根地址
 * @param quality 画质取值，auto 表示按清晰度档位自动选择
 * @author Joker.X
 */
@Serializable
data class OpenAiImageConfig(
    val linkedProviderId: String = "",
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = DEFAULT_BASE_URL,
    val quality: String = "auto",
) {
    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "gpt-image-2.6-flare"

        /** 官方默认接口根地址。 */
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
    }
}

/**
 * xAI 生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识
 * @param model 生图模型标识
 * @param baseUrl 接口根地址
 * @author Joker.X
 */
@Serializable
data class XaiImageConfig(
    val linkedProviderId: String = "",
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = DEFAULT_BASE_URL,
) {
    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "grok-imagine-image-2.0"

        /** 官方默认接口根地址。 */
        const val DEFAULT_BASE_URL = "https://api.x.ai/v1"
    }
}

/**
 * 豆包 Seedream 生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识，默认独立配置
 * @param model 模型标识或接入点标识
 * @param baseUrl 接口根地址
 * @param watermark 是否添加 AI 生成水印
 * @author Joker.X
 */
@Serializable
data class DoubaoImageConfig(
    val linkedProviderId: String = ImageGenSettings.STANDALONE_LINK_ID,
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = DEFAULT_BASE_URL,
    val watermark: Boolean = false,
) {
    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "doubao-seedream-5-5-261028"

        /** 官方默认接口根地址。 */
        const val DEFAULT_BASE_URL = "https://ark.cn-beijing.volces.com/api/v3"
    }
}

/**
 * 千问 Qwen-Image 生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识
 * @param region 百炼地域
 * @param model 生图模型标识
 * @param baseUrl 专属业务空间域名，空字符串表示按地域取官方域名
 * @param promptExtend 是否由服务端智能润色提示词
 * @param watermark 是否添加 Qwen-Image 水印
 * @author Joker.X
 */
@Serializable
data class QwenImageConfig(
    val linkedProviderId: String = "",
    val region: AiSpeechRegion = AiSpeechRegion.BEIJING,
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = "",
    val promptExtend: Boolean = true,
    val watermark: Boolean = false,
) {
    /**
     * 按地域取官方接口根地址。
     *
     * @return 不含结尾斜杠的接口根地址
     * @author Joker.X
     */
    fun defaultEndpoint(): String =
        if (region == AiSpeechRegion.BEIJING) "https://dashscope.aliyuncs.com"
        else "https://dashscope-intl.aliyuncs.com"

    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "qwen-image-2.0-pro"
    }
}

/**
 * 硅基流动生图配置。
 *
 * @param linkedProviderId 关联的已有服务商配置标识
 * @param model 生图模型标识
 * @param baseUrl 接口根地址
 * @author Joker.X
 */
@Serializable
data class SiliconFlowImageConfig(
    val linkedProviderId: String = "",
    val model: String = DEFAULT_MODEL,
    val baseUrl: String = DEFAULT_BASE_URL,
) {
    companion object {
        /** 默认生图模型。 */
        const val DEFAULT_MODEL = "Qwen/Qwen-Image"

        /** 官方默认接口根地址。 */
        const val DEFAULT_BASE_URL = "https://api.siliconflow.cn/v1"
    }
}

/**
 * AI 生图总设置。
 *
 * @param enabled 是否启用生图工具；关闭时不向模型发布 generate_image
 * @param backend 当前选中的生图渠道
 * @param defaultAspectRatio 默认画面宽高比
 * @param defaultResolution 默认清晰度档位
 * @param gemini Gemini 渠道配置
 * @param openAi OpenAI 兼容渠道配置
 * @param xai xAI 渠道配置
 * @param doubao 豆包渠道配置
 * @param qwen 千问渠道配置
 * @param siliconFlow 硅基流动渠道配置
 * @author Joker.X
 */
@Serializable
data class ImageGenSettings(
    val enabled: Boolean = false,
    val backend: ImageGenBackend = ImageGenBackend.GEMINI,
    val defaultAspectRatio: ImageGenAspectRatio = ImageGenAspectRatio.AUTO,
    val defaultResolution: ImageGenResolution = ImageGenResolution.R_1K,
    val gemini: GeminiImageConfig = GeminiImageConfig(),
    val openAi: OpenAiImageConfig = OpenAiImageConfig(),
    val xai: XaiImageConfig = XaiImageConfig(),
    val doubao: DoubaoImageConfig = DoubaoImageConfig(),
    val qwen: QwenImageConfig = QwenImageConfig(),
    val siliconFlow: SiliconFlowImageConfig = SiliconFlowImageConfig(),
) {

    /**
     * 读取指定渠道的关联服务商标识。
     *
     * @param backend 生图渠道
     * @return 关联标识，空字符串表示自动匹配
     * @author Joker.X
     */
    fun linkedProviderId(backend: ImageGenBackend): String = when (backend) {
        ImageGenBackend.GEMINI -> gemini.linkedProviderId
        ImageGenBackend.OPENAI_COMPATIBLE -> openAi.linkedProviderId
        ImageGenBackend.XAI -> xai.linkedProviderId
        ImageGenBackend.DOUBAO -> doubao.linkedProviderId
        ImageGenBackend.QWEN -> qwen.linkedProviderId
        ImageGenBackend.SILICONFLOW -> siliconFlow.linkedProviderId
    }

    /**
     * 更新指定渠道的关联服务商标识。
     *
     * @param backend 生图渠道
     * @param value 关联标识
     * @return 更新后的设置
     * @author Joker.X
     */
    fun withLinkedProviderId(backend: ImageGenBackend, value: String): ImageGenSettings = when (backend) {
        ImageGenBackend.GEMINI -> copy(gemini = gemini.copy(linkedProviderId = value))
        ImageGenBackend.OPENAI_COMPATIBLE -> copy(openAi = openAi.copy(linkedProviderId = value))
        ImageGenBackend.XAI -> copy(xai = xai.copy(linkedProviderId = value))
        ImageGenBackend.DOUBAO -> copy(doubao = doubao.copy(linkedProviderId = value))
        ImageGenBackend.QWEN -> copy(qwen = qwen.copy(linkedProviderId = value))
        ImageGenBackend.SILICONFLOW -> copy(siliconFlow = siliconFlow.copy(linkedProviderId = value))
    }

    /**
     * 读取指定渠道的当前生图模型。
     *
     * @param backend 生图渠道
     * @return 模型标识
     * @author Joker.X
     */
    fun model(backend: ImageGenBackend): String = when (backend) {
        ImageGenBackend.GEMINI -> gemini.model
        ImageGenBackend.OPENAI_COMPATIBLE -> openAi.model
        ImageGenBackend.XAI -> xai.model
        ImageGenBackend.DOUBAO -> doubao.model
        ImageGenBackend.QWEN -> qwen.model
        ImageGenBackend.SILICONFLOW -> siliconFlow.model
    }

    /**
     * 更新指定渠道的生图模型。
     *
     * @param backend 生图渠道
     * @param value 模型标识
     * @return 更新后的设置
     * @author Joker.X
     */
    fun withModel(backend: ImageGenBackend, value: String): ImageGenSettings = when (backend) {
        ImageGenBackend.GEMINI -> copy(gemini = gemini.copy(model = value))
        ImageGenBackend.OPENAI_COMPATIBLE -> copy(openAi = openAi.copy(model = value))
        ImageGenBackend.XAI -> copy(xai = xai.copy(model = value))
        ImageGenBackend.DOUBAO -> copy(doubao = doubao.copy(model = value))
        ImageGenBackend.QWEN -> copy(qwen = qwen.copy(model = value))
        ImageGenBackend.SILICONFLOW -> copy(siliconFlow = siliconFlow.copy(model = value))
    }

    /**
     * 收去首尾空白并规范接入平台取值。
     *
     * @return 收敛后的设置
     * @author Joker.X
     */
    fun normalized(): ImageGenSettings = copy(
        gemini = gemini.copy(
            linkedProviderId = gemini.linkedProviderId.trim(),
            model = gemini.model.trim(),
            endpointMode = ImageGenGeminiEndpoint.normalize(gemini.endpointMode),
        ),
        openAi = openAi.copy(
            linkedProviderId = openAi.linkedProviderId.trim(),
            model = openAi.model.trim(),
            quality = openAi.quality.trim().ifEmpty { "auto" },
        ),
        xai = xai.copy(linkedProviderId = xai.linkedProviderId.trim(), model = xai.model.trim()),
        doubao = doubao.copy(linkedProviderId = doubao.linkedProviderId.trim(), model = doubao.model.trim()),
        qwen = qwen.copy(linkedProviderId = qwen.linkedProviderId.trim(), model = qwen.model.trim()),
        siliconFlow = siliconFlow.copy(
            linkedProviderId = siliconFlow.linkedProviderId.trim(),
            model = siliconFlow.model.trim(),
        ),
    )

    companion object {
        /** 显式独立配置的关联标识。 */
        const val STANDALONE_LINK_ID = "__standalone__"
    }
}

/**
 * AI 生图设置的 JSON 编解码。
 *
 * 解码容忍未知字段、缺失字段与非法枚举取值并回落默认值，无法解析时返回 null。
 *
 * @author Joker.X
 */
internal object ImageGenSettingsCodec {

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
     * @param settings 生图设置
     * @return JSON 文本
     * @author Joker.X
     */
    fun encode(settings: ImageGenSettings): String =
        json.encodeToString(ImageGenSettings.serializer(), settings.normalized())

    /**
     * 解码 JSON 文本。
     *
     * @param raw 已保存的 JSON 文本
     * @return 生图设置，内容缺失或无法解析时为 null
     * @author Joker.X
     */
    fun decodeOrNull(raw: String?): ImageGenSettings? {
        val text = raw?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { json.decodeFromString(ImageGenSettings.serializer(), text) }.getOrNull()?.normalized()
    }
}
