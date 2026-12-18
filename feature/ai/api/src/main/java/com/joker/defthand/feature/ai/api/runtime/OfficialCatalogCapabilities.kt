package com.joker.defthand.feature.ai.api.runtime

import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort

/**
 * 官方模型目录条目定义：一个模型的内置能力与元数据。
 *
 * @param modelKey 模型条目标识，官方目录内稳定
 * @param modelId 模型标识
 * @param displayName 展示名称
 * @param ownedBy 归属厂商
 * @param inputModalities 输入模态
 * @param toolCall 是否支持工具调用
 * @param reasoning 是否支持思考
 * @param structuredOutput 是否支持结构化输出
 * @param contextWindow 上下文窗口
 * @param maxOutputTokens 最大输出 Token
 * @param reasoningCapabilities 官方声明的思考能力；空表示使用通用推断
 */
data class OfficialCatalogEntry(
    val modelKey: String,
    val modelId: String,
    val displayName: String,
    val ownedBy: String,
    val inputModalities: List<String> = listOf("text"),
    val toolCall: Boolean? = null,
    val reasoning: Boolean? = null,
    val structuredOutput: Boolean? = null,
    val contextWindow: Int? = null,
    val maxOutputTokens: Int? = null,
    val reasoningCapabilities: com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities? = null,
)

/**
 * 官方目录能力解析。
 *
 * 按服务商品牌与模型标识给出已确认的思考能力约束；未知模型返回空，由调用方按通用规则推断。
 */
object OfficialCatalogCapabilities {

    private val lowToMax = listOf(
        com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.LOW,
        com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.MEDIUM,
        com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.HIGH,
        com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.XHIGH,
        com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort.MAX,
    )
    private val lowToXHigh = lowToMax.dropLast(1)

    /** 已知 Gemini 模型的能力表：模型标识 → 思考能力。 */
    private val geminiCapabilities: Map<String, ModelReasoningCapabilities> = mapOf(
        "gemini-4-neon" to gemini(lowToXHigh, ReasoningEffort.HIGH),
        "gemini-4-hydrogen" to gemini(lowToXHigh, ReasoningEffort.HIGH),
        "gemini-4-carbon" to gemini(lowToMax.dropLast(1), ReasoningEffort.MEDIUM),
        "gemini-4-argon" to gemini(lowToMax.dropLast(1), ReasoningEffort.MEDIUM),
        "gemini-3.8-flash" to gemini(lowToMax.dropLast(1), ReasoningEffort.MEDIUM),
        "gemini-3.5-flash-lite" to gemini(listOf(ReasoningEffort.MINIMAL, ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH), ReasoningEffort.MINIMAL),
    )

    private fun gemini(efforts: List<ReasoningEffort>, default: ReasoningEffort): ModelReasoningCapabilities =
        ModelReasoningCapabilities(supportedEfforts = efforts, defaultEffort = default, defaultEnabled = true, mandatory = true, canDisable = false)

    /**
     * 官方目录模型的思考能力约束。
     *
     * @param sourceType 服务商来源类型
     * @param modelId 模型标识
     * @return 思考能力，未知时为 null
     */
    fun catalogCapabilities(sourceType: String, modelId: String): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.OPENAI -> when (model) {
                "gpt-6-astra" -> caps(lowToMax, mandatory = true)
                "gpt-6.1-sol" -> caps(lowToMax, mandatory = true, defaultEffort = ReasoningEffort.MEDIUM)
                "gpt-6-sol", "gpt-6-luna", "gpt-5.6", "gpt-5.6-sol", "gpt-5.6-terra", "gpt-5.6-luna" ->
                    caps(lowToMax, canDisable = true, defaultEffort = ReasoningEffort.MEDIUM)
                "gpt-5.5" -> caps(lowToXHigh, canDisable = true, defaultEffort = ReasoningEffort.MEDIUM)
                else -> null
            }
            ProviderSourceTypes.GEMINI -> geminiCapabilities[model]
            ProviderSourceTypes.ANTHROPIC -> when (model) {
                "claude-fable-5", "claude-fable-5-1" -> caps(lowToMax, mandatory = true, defaultEffort = ReasoningEffort.HIGH)
                "claude-opus-5-5", "claude-opus-4-8" -> caps(lowToMax, mandatory = true, defaultEffort = ReasoningEffort.HIGH)
                "claude-sonnet-5" -> caps(lowToMax, canDisable = true, defaultEffort = ReasoningEffort.HIGH)
                else -> null
            }
            else -> null
        }
    }

    /**
     * 按品牌族推断未在目录中声明的模型思考能力。
     *
     * @param sourceType 服务商来源类型
     * @param modelId 模型标识
     * @return 推断的思考能力，无已知族规则时为 null
     */
    fun familyCapabilities(sourceType: String, modelId: String): ModelReasoningCapabilities? {
        val model = modelId.trim().lowercase()
        return when {
            sourceType == ProviderSourceTypes.DEEPSEEK && ("deepseek" in model) -> caps(lowToMax, canDisable = true, defaultEffort = ReasoningEffort.MEDIUM)
            sourceType == ProviderSourceTypes.OPENAI -> null
            sourceType == ProviderSourceTypes.ANTHROPIC -> when {
                "claude" in model && ("fable" in model || "opus" in model || "sonnet" in model) ->
                    caps(lowToMax, canDisable = true, defaultEffort = ReasoningEffort.HIGH)
                else -> null
            }
            else -> null
        }
    }

    /**
     * 构造思考能力声明。
     *
     * @param efforts 支持的强度
     * @param canDisable 是否可关闭
     * @param mandatory 是否强制思考
     * @param defaultEffort 默认强度
     * @return 思考能力
     */
    fun caps(
        efforts: List<ReasoningEffort>,
        canDisable: Boolean = false,
        mandatory: Boolean = false,
        defaultEffort: ReasoningEffort? = null,
    ): ModelReasoningCapabilities = ModelReasoningCapabilities(
        supportedEfforts = efforts,
        defaultEffort = defaultEffort,
        defaultEnabled = true,
        mandatory = mandatory && !canDisable,
        canDisable = canDisable,
    )
}