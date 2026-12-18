package com.joker.defthand.feature.ai.api.model.agent

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement

/**
 * Provider 协议与思考能力的共享契约。
 *
 * 集中定义服务商协议类型、端点形态、认证方式、来源类型与思考强度，供设置页、Provider 工厂、
 * 请求编解码与 UI 能力展示共同引用。协议类型以字符串常量表达，注册表按类型动态查找工厂，
 * 调用方不需要枚举协议分支。
 *
 * 服务商协议类型取值对应请求编解码实现，由 Provider 工厂注册表按类型解析。
 *
 * @author Joker.X
 */
object ProviderTypes {

    /** OpenAI 兼容协议。 */
    const val OPENAI_COMPATIBLE = "openai_compatible"

    /** Anthropic Messages 协议。 */
    const val ANTHROPIC = "anthropic"

    /** Gemini Interactions 协议。 */
    const val GEMINI = "gemini"

    /** 用户自定义的 OpenAI 兼容协议。 */
    const val CUSTOM = "custom"

    /** 端侧模型协议，由 LiteRT-LM 本地引擎承担推理。 */
    const val LOCAL = "local"
}

/**
 * OpenAI 兼容协议的端点形态。
 *
 * @author Joker.X
 */
object OpenAiEndpointMode {

    /** Chat Completions 端点。 */
    const val CHAT_COMPLETIONS = "chat_completions"

    /** Responses 端点。 */
    const val RESPONSES = "responses"
}

/**
 * Gemini 协议族的端点形态。
 *
 * 同一 Gemini 协议类型由端点形态区分 AI Studio Interactions、GenerateContent 与 Vertex AI；
 * 未识别的持久化取值回落为 AI Studio Interactions。
 */
object GeminiEndpointMode {

    /** AI Studio Interactions 端点。 */
    const val AI_STUDIO = "ai_studio"

    /** AI Studio GenerateContent 端点。 */
    const val GENERATE_CONTENT = "generate_content"

    /** Vertex AI GenerateContent 端点。 */
    const val VERTEX_AI = "vertex_ai"

    /**
     * 规范化端点形态。
     *
     * @param value 持久化取值
     * @return 已注册的端点形态，未知取值回落为 AI Studio Interactions
     */
    fun normalize(value: String?): String = when (value?.trim()?.lowercase()) {
        VERTEX_AI -> VERTEX_AI
        GENERATE_CONTENT -> GENERATE_CONTENT
        else -> AI_STUDIO
    }
}

/**
 * 服务商认证方式。
 *
 * @author Joker.X
 */
object ProviderAuthModes {

    /** API Key 认证。 */
    const val API_KEY = "api_key"

    /** OpenAI 账号订阅认证。 */
    const val OPENAI_CHATGPT = "openai_chatgpt"

    /** xAI Grok 账号订阅认证。 */
    const val XAI_GROK = "xai_grok"

    /**
     * 判断认证方式是否为账号订阅。
     *
     * @param mode 认证方式
     * @return 账号订阅认证时为 true
     * @author Joker.X
     */
    fun isOAuth(mode: String): Boolean = mode == OPENAI_CHATGPT || mode == XAI_GROK
}

/**
 * 服务商来源类型。
 *
 * 用于按服务商品牌聚合模型目录与内置默认地址，与协议类型相互独立。
 *
 * @author Joker.X
 */
object ProviderSourceTypes {

    /** 自定义服务商。 */
    const val CUSTOM = "custom"

    /** OpenAI。 */
    const val OPENAI = "openai"

    /** xAI。 */
    const val XAI = "xai"

    /** Anthropic。 */
    const val ANTHROPIC = "anthropic"

    /** Gemini。 */
    const val GEMINI = "gemini"

    /** 阿里云百炼。 */
    const val BAILIAN = "bailian"

    /** DeepSeek。 */
    const val DEEPSEEK = "deepseek"

    /** Moonshot Kimi。 */
    const val MOONSHOT = "moonshot"

    /** 小米 MiMo。 */
    const val MIMO = "mimo"

    /** MiniMax。 */
    const val MINIMAX = "minimax"

    /** 阶跃星辰。 */
    const val STEPFUN = "stepfun"

    /** 硅基流动。 */
    const val SILICONFLOW = "siliconflow"

    /** OpenRouter。 */
    const val OPENROUTER = "openrouter"

    /** 火山方舟。 */
    const val VOLCENGINE = "volcengine"

    /** 智谱 AI。 */
    const val ZHIPU = "zhipu"

    /** 腾讯混元。 */
    const val HUNYUAN = "hunyuan"

    /** Mistral AI。 */
    const val MISTRAL = "mistral"
}

/**
 * 思考强度。
 *
 * [wireValue] 为请求字段取值，[displayName] 为设置页展示文案；[enablesReasoning] 用于判断
 * 是否启用思考输出，选择项由 [ModelReasoningCapabilities] 约束。
 *
 * @param wireValue 请求字段取值
 * @param displayName 设置页展示文案
 * @param rank 强度排序权重
 * @author Joker.X
 */
@Serializable(with = ReasoningEffortSerializer::class)
enum class ReasoningEffort(
    val wireValue: String,
    val displayName: String,
    internal val rank: Int,
) {

    /** 关闭思考。 */
    OFF("off", "Off", 0),

    /** 由服务商决定默认强度。 */
    DEFAULT("default", "Default", 1),

    /** 最小思考。 */
    MINIMAL("minimal", "Minimal", 2),

    /** 低强度思考。 */
    LOW("low", "Low", 3),

    /** 中强度思考。 */
    MEDIUM("medium", "Medium", 4),

    /** 高强度思考。 */
    HIGH("high", "High", 5),

    /** 极高强度思考。 */
    XHIGH("xhigh", "XHigh", 6),

    /** 最大强度思考。 */
    MAX("max", "Max", 7),
    ;

    /** 是否启用思考输出。 */
    val enablesReasoning: Boolean
        get() = this != OFF

    companion object {

        /**
         * 按请求字段取值反查思考强度。
         *
         * @param value 请求字段取值
         * @return 匹配的思考强度，无法识别时为 null
         * @author Joker.X
         */
        fun fromWireValue(value: String?): ReasoningEffort? {
            val normalized = value?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireValue == normalized }
                ?: when (normalized) {
                    "none" -> OFF
                    "x-high", "extra_high", "extra-high" -> XHIGH
                    else -> null
                }
        }

        /**
         * 按旧版思考开关推导思考强度。
         *
         * @param thinkingEnabled 是否启用思考
         * @return 启用时为 [DEFAULT]，否则为 [OFF]
         * @author Joker.X
         */
        fun fromLegacy(thinkingEnabled: Boolean): ReasoningEffort =
            if (thinkingEnabled) DEFAULT else OFF
    }
}

/**
 * 思考强度序列化器。
 *
 * 以 [ReasoningEffort.wireValue] 作为持久化文本，未知取值回落为 [ReasoningEffort.DEFAULT]，
 * 保证跨版本配置不会反序列化失败。
 *
 * @author Joker.X
 */
object ReasoningEffortSerializer : KSerializer<ReasoningEffort> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ReasoningEffort", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ReasoningEffort) {
        encoder.encodeString(value.wireValue)
    }

    override fun deserialize(decoder: Decoder): ReasoningEffort =
        ReasoningEffort.fromWireValue(decoder.decodeString()) ?: ReasoningEffort.DEFAULT
}

/**
 * 模型思考能力声明。
 *
 * 由服务商模型目录下发或本地模型元数据提供，决定设置页可选强度、强制思考约束与预算能力。
 *
 * @param supportedEfforts 服务商支持的思考强度
 * @param defaultEffort 服务商默认思考强度
 * @param defaultEnabled 服务商默认是否启用思考
 * @param mandatory 是否强制启用思考，true 时不能选择关闭
 * @param canDisable 是否允许关闭思考
 * @param supportsBudget 是否支持思考预算
 * @param maxBudgetTokens 思考预算上限
 * @param supportsMaxTokens 是否支持最大输出 Token 约束
 * @author Joker.X
 */
@Serializable
data class ModelReasoningCapabilities(
    val supportedEfforts: List<ReasoningEffort> = emptyList(),
    val defaultEffort: ReasoningEffort? = null,
    val defaultEnabled: Boolean? = null,
    val mandatory: Boolean = false,
    val canDisable: Boolean = false,
    val supportsBudget: Boolean = false,
    val maxBudgetTokens: Int? = null,
    val supportsMaxTokens: Boolean? = null,
) {

    /**
     * 设置页可选的思考强度列表。
     *
     * 关闭项只在允许关闭且非强制思考时出现，其余项按强度排序去重。
     */
    val selectableEfforts: List<ReasoningEffort>
        get() = buildList {
            if (canDisable && !mandatory) add(ReasoningEffort.OFF)
            add(ReasoningEffort.DEFAULT)
            supportedEfforts
                .asSequence()
                .filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }
                .distinct()
                .sortedBy(ReasoningEffort::rank)
                .forEach(::add)
        }

    /**
     * 将请求的思考强度收敛到可选项。
     *
     * @param requested 请求的思考强度
     * @return 服务商可接受的思考强度
     * @author Joker.X
     */
    fun normalize(requested: ReasoningEffort): ReasoningEffort {
        val selectable = selectableEfforts
        if (requested in selectable) return requested
        if (requested == ReasoningEffort.OFF || requested == ReasoningEffort.DEFAULT) {
            return ReasoningEffort.DEFAULT
        }
        return selectable
            .filter { it != ReasoningEffort.OFF && it.rank <= requested.rank }
            .maxByOrNull(ReasoningEffort::rank)
            ?: ReasoningEffort.DEFAULT
    }
}

/**
 * 服务商或模型级的自定义请求头。
 *
 * 危险 Header 由网络层统一过滤，避免破坏 HTTP 协议约定。
 *
 * @param name Header 名称
 * @param value Header 值
 * @author Joker.X
 */
@Serializable
data class ProviderCustomHeader(
    val name: String,
    val value: String,
)

/**
 * 服务商或模型级的自定义请求体字段。
 *
 * 网络层递归合并到最终请求 JSON，模型级覆盖服务商级。
 *
 * @param key 请求体字段名
 * @param value 请求体字段值
 * @author Joker.X
 */
@Serializable
data class ProviderCustomBody(
    val key: String,
    val value: JsonElement,
)
