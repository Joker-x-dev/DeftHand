package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort

/**
 * Gemini GenerateContent 与 Vertex AI 的思考能力推断与预算映射。
 *
 * 已知模型按官方能力表约束可选档位；未列出的 Gemini 2.5 / Gemma 按模型族给出预算或开关约束；
 * Vertex AI 请求仅采用模型已声明的档位，未知模型只使用服务端默认值。
 */
internal object GeminiReasoningCapabilities {

    /** Gemini 4 及以上支持离散思考档位。 */
    private val gemini4ModelId = Regex("gemini-4-[a-z0-9][a-z0-9.-]*")

    /** 低到高强度档位。 */
    private val lowToHigh = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)

    /** 最小到高强度档位。 */
    private val minimalToHigh = listOf(ReasoningEffort.MINIMAL) + lowToHigh

    /** 已知 Gemini 模型的思考能力表。 */
    private val knownModels: Map<String, ModelReasoningCapabilities> = mapOf(
        "gemini-4-neon" to mandatory(lowToHigh + ReasoningEffort.XHIGH, ReasoningEffort.HIGH),
        "gemini-4-hydrogen" to mandatory(lowToHigh + ReasoningEffort.XHIGH, ReasoningEffort.HIGH),
        "gemini-4-carbon" to mandatory(lowToHigh, ReasoningEffort.MEDIUM),
        "gemini-4-argon" to mandatory(lowToHigh, ReasoningEffort.MEDIUM),
        "gemini-3.8-flash" to mandatory(lowToHigh, ReasoningEffort.MEDIUM),
        "gemini-3.6-flash" to mandatory(minimalToHigh, ReasoningEffort.MEDIUM),
        "gemini-3.5-flash-lite" to mandatory(minimalToHigh, ReasoningEffort.MINIMAL),
        "gemini-3.1-pro-preview" to mandatory(lowToHigh, ReasoningEffort.HIGH),
        "gemini-3-flash-preview" to mandatory(minimalToHigh, ReasoningEffort.HIGH),
        "gemini-3-pro-preview" to mandatory(listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH), ReasoningEffort.HIGH),
    )

    /**
     * 构造强制思考能力声明。
     *
     * @param efforts 支持的强度
     * @param default 默认强度
     * @return 思考能力
     */
    private fun mandatory(efforts: List<ReasoningEffort>, default: ReasoningEffort): ModelReasoningCapabilities =
        ModelReasoningCapabilities(
            supportedEfforts = efforts,
            defaultEffort = default,
            defaultEnabled = true,
            mandatory = true,
            canDisable = false,
        )

    /**
     * 规范化 Gemini 模型标识。
     *
     * @param modelId 模型标识
     * @return 去前缀与小写后的标识
     */
    fun normalize(modelId: String): String = modelId.trim().lowercase()
        .removePrefix("publishers/google/models/").removePrefix("models/")

    /**
     * 判断是否属于 Gemini 4 系列。
     *
     * @param modelId 模型标识
     * @return 属于时返回 true
     */
    fun isGemini4(modelId: String): Boolean = gemini4ModelId.matches(normalize(modelId))

    /**
     * 按模型标识查询已知思考能力。
     *
     * @param modelId 模型标识
     * @return 已知能力，未知模型为 null
     */
    fun capabilitiesFor(modelId: String): ModelReasoningCapabilities? = knownModels[normalize(modelId)]

    /**
     * 推断 GenerateContent 请求使用的思考能力。
     *
     * @param modelId 模型标识
     * @param reasoning 配置声明的思考开关
     * @param reasoningOverride 用户覆写的思考开关
     * @return 思考能力，不支持思考时为 null
     */
    fun resolveGenerateContentReasoning(
        modelId: String,
        reasoning: Boolean?,
        reasoningOverride: Boolean?,
    ): ModelReasoningCapabilities? {
        if ((reasoningOverride ?: reasoning) == false) return null
        val id = normalize(modelId)
        knownModels[id]?.let { return it }
        return when {
            "2.5-pro" in id -> ModelReasoningCapabilities(
                supportedEfforts = minimalToHigh,
                defaultEnabled = true,
                mandatory = true,
                supportsBudget = true,
                maxBudgetTokens = 32_768,
            )
            "2.5-flash" in id -> ModelReasoningCapabilities(
                supportedEfforts = minimalToHigh,
                defaultEnabled = true,
                canDisable = true,
                supportsBudget = true,
                maxBudgetTokens = 24_576,
            )
            "gemma-4" in id || "gemma4" in id -> ModelReasoningCapabilities(defaultEnabled = true, canDisable = true)
            reasoningOverride == true || reasoning == true -> ModelReasoningCapabilities(
                defaultEnabled = true,
                mandatory = true,
                canDisable = false,
            )
            else -> null
        }
    }

    /**
     * 解析思考档位对应的 token 预算。
     *
     * @param rawModel 模型标识
     * @param effort 思考强度
     * @param maxBudgetTokens 能力上限
     * @return 预算 Token 数，无法映射时为 -1
     */
    fun thinkingBudget(rawModel: String, effort: ReasoningEffort, maxBudgetTokens: Int?): Int {
        val model = normalize(rawModel)
        val raw = when {
            "2.5-pro" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 128
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH, ReasoningEffort.XHIGH, ReasoningEffort.MAX -> 32_768
                else -> -1
            }
            "2.5-flash-lite" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 512
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH, ReasoningEffort.XHIGH, ReasoningEffort.MAX -> 24_576
                else -> -1
            }
            "2.5-flash" in model -> when (effort) {
                ReasoningEffort.MINIMAL -> 128
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH, ReasoningEffort.XHIGH, ReasoningEffort.MAX -> 24_576
                else -> -1
            }
            maxBudgetTokens != null && maxBudgetTokens > 0 -> when (effort) {
                ReasoningEffort.MINIMAL -> 512
                ReasoningEffort.LOW -> 2_048
                ReasoningEffort.MEDIUM -> 8_192
                ReasoningEffort.HIGH -> 16_384
                ReasoningEffort.XHIGH, ReasoningEffort.MAX -> maxBudgetTokens
                else -> -1
            }
            else -> -1
        }
        return if (raw > 0 && maxBudgetTokens != null && maxBudgetTokens > 0) raw.coerceAtMost(maxBudgetTokens) else raw
    }
}
