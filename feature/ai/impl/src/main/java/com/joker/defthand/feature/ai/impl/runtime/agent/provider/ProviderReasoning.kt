package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlin.math.max
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.providerName

/**
 * 思考强度到请求字段的映射。
 *
 * 各服务商表达思考强度的字段不同：有的用 `reasoning_effort` 命名强度，有的用思考开关加预算，
 * 有的只能开关不能调强度。本类按来源类型与模型标识把统一思考强度翻译成对应字段，
 * 服务商未声明能力且不是已知思考模型时保持请求原样。
 *
 * @author Joker.X
 */
internal object ProviderReasoning {

    /** Anthropic 高强度思考使用的输出上限。 */
    private const val ANTHROPIC_LARGE_MAX_TOKENS = 65_536

    /**
     * 为 OpenAI 兼容请求写入思考字段。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @throws IllegalArgumentException 模型不支持所选思考强度时
     * @author Joker.X
     */
    fun applyOpenAiCompatibleRequest(request: MutableMap<String, JsonElement>, config: ModelConfig) {
        val effort = validatedEffort(config)
        val sourceType = ProviderSourceRegistry.resolve(config)
        if (
            config.reasoningCapabilities == null &&
            !isLegacyReasoningModel(sourceType, config.model)
        ) {
            return
        }
        if (effort == ReasoningEffort.DEFAULT) {
            applyProviderDefault(request, config, sourceType)
            return
        }
        when (sourceType) {
            ProviderSourceTypes.BAILIAN -> applyBailian(request, config, effort)
            ProviderSourceTypes.SILICONFLOW -> applySiliconFlow(request, config, effort)
            ProviderSourceTypes.DEEPSEEK -> applyDeepSeek(request, effort)
            ProviderSourceTypes.MOONSHOT -> applyMoonshot(request, config, effort)
            ProviderSourceTypes.MIMO -> applyToggleOnlyProvider(request, "MiMo", effort)
            ProviderSourceTypes.MINIMAX -> unsupportedEffort("MiniMax", effort)
            ProviderSourceTypes.OPENROUTER -> applyOpenRouter(request, effort)
            ProviderSourceTypes.STEPFUN -> applyStepFun(request, config, effort)
            ProviderSourceTypes.OPENAI -> applyNamedReasoningEffort(request, effort)
            ProviderSourceTypes.XAI -> applyNamedReasoningEffort(request, effort)
            ProviderSourceTypes.CUSTOM -> applyNamedReasoningEffort(request, effort)
        }
    }

    /**
     * 为 Responses 请求写入思考字段。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @throws IllegalArgumentException 模型不支持所选思考强度时
     * @author Joker.X
     */
    fun applyResponsesRequest(request: MutableMap<String, JsonElement>, config: ModelConfig) {
        if (config.reasoningCapabilities == null) return
        val effort = validatedEffort(config)
        request.putValue(
            "reasoning",
            buildJsonObject {
                if (effort == ReasoningEffort.OFF) {
                    put("effort", "none")
                } else {
                    put("summary", "auto")
                    if (effort != ReasoningEffort.DEFAULT) put("effort", effort.wireValue)
                }
            },
        )
    }

    /**
     * 为 Anthropic Messages 请求写入思考字段。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @throws IllegalArgumentException 模型不支持所选思考强度时
     * @author Joker.X
     */
    fun applyAnthropicRequest(request: MutableMap<String, JsonElement>, config: ModelConfig) {
        val effort = validatedEffort(config)
        if (effort == ReasoningEffort.DEFAULT) return
        if (effort == ReasoningEffort.OFF) {
            request.putValue("thinking", buildJsonObject { put("type", "disabled") })
            val outputConfig = request.objectValue("output_config")
            if (outputConfig != null) {
                val remaining = outputConfig.filterKeys { it != "effort" }
                if (remaining.isEmpty()) request.remove("output_config") else {
                    request.putValue("output_config", JsonObject(remaining))
                }
            }
            return
        }
        require(effort != ReasoningEffort.MINIMAL) {
            "Anthropic 不支持 Minimal thinking effort"
        }
        request.putValue(
            "thinking",
            buildJsonObject {
                put("type", "adaptive")
                put("display", "summarized")
            },
        )
        val outputConfig = request.objectValue("output_config")?.toMutableMap() ?: mutableMapOf()
        outputConfig["effort"] = JsonPrimitive(effort.wireValue)
        request.putValue("output_config", JsonObject(outputConfig))
        if (effort == ReasoningEffort.XHIGH || effort == ReasoningEffort.MAX) {
            request.putValue(
                "max_tokens",
                max(request.intValue("max_tokens") ?: 0, ANTHROPIC_LARGE_MAX_TOKENS),
            )
        }
    }

    /**
     * 写入服务商默认思考配置。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param sourceType 服务商来源类型
     * @author Joker.X
     */
    private fun applyProviderDefault(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        sourceType: String,
    ) {
        if (request.containsKey("thinking")) return
        val model = config.model.trim().lowercase()
        if (
            (sourceType == ProviderSourceTypes.MOONSHOT || sourceType == ProviderSourceTypes.BAILIAN) &&
            model.startsWith("kimi-k2.6")
        ) {
            request.putValue(
                "thinking",
                buildJsonObject {
                    put("type", "enabled")
                    put("keep", "all")
                },
            )
        }
    }

    /**
     * 写入百炼的思考字段。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyBailian(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        effort: ReasoningEffort,
    ) {
        val model = config.model.trim().lowercase()
        when {
            model.startsWith("qwen3.7-") -> applyQwenBudget(request, config, effort)
            model.startsWith("qwen3.8-") -> {
                request.remove("thinking_budget")
                applyNamedReasoningEffort(request, effort)
            }
            "deepseek" in model || model.startsWith("kimi-k3") ->
                applyNamedReasoningEffort(request, effort)
            model.startsWith("kimi-k2.6") || model.startsWith("kimi-k2.5") ->
                applyToggleOnlyProvider(
                    request = request,
                    providerName = "百炼 Kimi",
                    effort = effort,
                    keepAll = model.startsWith("kimi-k2.6"),
                )
            else -> applyNamedReasoningEffort(request, effort)
        }
    }

    /**
     * 写入百炼 Qwen 的思考开关与预算。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyQwenBudget(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        effort: ReasoningEffort,
    ) {
        if (effort == ReasoningEffort.OFF) {
            request.putValue("enable_thinking", false)
            request.remove("thinking_budget")
            return
        }
        val requestedBudget = when (effort) {
            ReasoningEffort.MINIMAL -> unsupportedEffort("百炼 Qwen", effort)
            ReasoningEffort.LOW -> 4_096
            ReasoningEffort.MEDIUM -> 16_384
            ReasoningEffort.HIGH -> 32_768
            ReasoningEffort.XHIGH -> 65_536
            ReasoningEffort.MAX -> config.reasoningCapabilities?.maxBudgetTokens ?: 65_536
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT -> return
        }
        request.putValue("enable_thinking", true)
        request.putValue("thinking_budget", clampBudgetToCompletionLimit(request, requestedBudget))
    }

    /**
     * 把思考预算收敛到输出上限之内。
     *
     * @param request 请求构建器
     * @param requestedBudget 请求的思考预算
     * @return 不影响正文输出的思考预算
     * @author Joker.X
     */
    private fun clampBudgetToCompletionLimit(request: MutableMap<String, JsonElement>, requestedBudget: Int): Int {
        if (request.isMissingOrNull("max_completion_tokens")) return requestedBudget
        val completionLimit = request.intValue("max_completion_tokens") ?: return requestedBudget
        if (completionLimit <= 0) return requestedBudget
        val answerReserve = max(2_048, completionLimit / 8)
        return requestedBudget.coerceAtMost((completionLimit - answerReserve).coerceAtLeast(1))
    }

    /**
     * 写入硅基流动的思考预算。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applySiliconFlow(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        effort: ReasoningEffort,
    ) {
        if (effort == ReasoningEffort.OFF) {
            request.putValue("enable_thinking", false)
            request.remove("thinking_budget")
            return
        }
        val budget = when (effort) {
            ReasoningEffort.MINIMAL -> 128
            ReasoningEffort.LOW -> 1_024
            ReasoningEffort.MEDIUM -> 4_096
            ReasoningEffort.HIGH -> 8_192
            ReasoningEffort.XHIGH -> 16_384
            ReasoningEffort.MAX -> 32_768
            ReasoningEffort.OFF,
            ReasoningEffort.DEFAULT -> return
        }.coerceAtMost(config.reasoningCapabilities?.maxBudgetTokens ?: 32_768)
        if (config.reasoningCapabilities?.canDisable == true) {
            request.putValue("enable_thinking", true)
        }
        request.putValue("thinking_budget", budget)
    }

    /**
     * 写入 DeepSeek 的思考开关与强度。
     *
     * @param request 请求构建器
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyDeepSeek(request: MutableMap<String, JsonElement>, effort: ReasoningEffort) {
        applyThinkingToggle(request, effort)
        if (effort != ReasoningEffort.OFF) {
            val providerEffort = when (effort) {
                ReasoningEffort.MINIMAL -> unsupportedEffort("DeepSeek", effort)
                ReasoningEffort.LOW -> ReasoningEffort.LOW
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH -> ReasoningEffort.HIGH
                ReasoningEffort.XHIGH,
                ReasoningEffort.MAX -> ReasoningEffort.MAX
                ReasoningEffort.DEFAULT,
                ReasoningEffort.OFF -> return
            }
            request.putValue("reasoning_effort", providerEffort.wireValue)
        } else {
            request.remove("reasoning_effort")
        }
    }

    /**
     * 写入 Kimi 的思考字段。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyMoonshot(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        effort: ReasoningEffort,
    ) {
        val model = config.model.trim().lowercase()
        when {
            model.startsWith("kimi-k3") -> {
                require(
                    effort in setOf(
                        ReasoningEffort.LOW,
                        ReasoningEffort.HIGH,
                        ReasoningEffort.MAX,
                    ),
                ) { "Kimi K3 不支持 ${effort.displayName} thinking effort" }
                applyNamedReasoningEffort(request, effort)
            }
            model.startsWith("kimi-k2.7-code") -> unsupportedEffort("Kimi K2.7 Code", effort)
            model.startsWith("kimi-k2.6") || model.startsWith("kimi-k2.5") ->
                applyToggleOnlyProvider(
                    request = request,
                    providerName = "Kimi",
                    effort = effort,
                    keepAll = model.startsWith("kimi-k2.6"),
                )
            else -> applyNamedReasoningEffort(request, effort)
        }
    }

    /**
     * 写入只支持开关的服务商思考字段。
     *
     * @param request 请求构建器
     * @param providerName 服务商展示名，用于失败说明
     * @param effort 思考强度
     * @param keepAll 是否保留完整思考内容
     * @author Joker.X
     */
    private fun applyToggleOnlyProvider(
        request: MutableMap<String, JsonElement>,
        providerName: String,
        effort: ReasoningEffort,
        keepAll: Boolean = false,
    ) {
        if (effort != ReasoningEffort.OFF) unsupportedEffort(providerName, effort)
        applyThinkingToggle(request, effort, keepAll)
    }

    /**
     * 写入阶跃星辰的思考强度。
     *
     * @param request 请求构建器
     * @param config 模型配置
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyStepFun(
        request: MutableMap<String, JsonElement>,
        config: ModelConfig,
        effort: ReasoningEffort,
    ) {
        val model = config.model.trim().lowercase()
        val supported = if (model == "step-5-preview" || model == "step-3.7-flash") {
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)
        } else {
            setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH)
        }
        require(effort in supported) {
            "StepFun 不支持 ${effort.displayName} thinking effort"
        }
        applyNamedReasoningEffort(request, effort)
    }

    /**
     * 写入思考开关。
     *
     * @param request 请求构建器
     * @param effort 思考强度
     * @param keepAll 是否保留完整思考内容
     * @author Joker.X
     */
    private fun applyThinkingToggle(
        request: MutableMap<String, JsonElement>,
        effort: ReasoningEffort,
        keepAll: Boolean = false,
    ) {
        val enabled = effort != ReasoningEffort.OFF
        request.putValue(
            "thinking",
            buildJsonObject {
                put("type", if (enabled) "enabled" else "disabled")
                if (enabled && keepAll) put("keep", "all")
            },
        )
    }

    /**
     * 写入 OpenRouter 的思考强度。
     *
     * @param request 请求构建器
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyOpenRouter(request: MutableMap<String, JsonElement>, effort: ReasoningEffort) {
        val reasoning = request.objectValue("reasoning")?.toMutableMap() ?: mutableMapOf()
        reasoning["effort"] = JsonPrimitive(if (effort == ReasoningEffort.OFF) "none" else effort.wireValue)
        request.putValue("reasoning", JsonObject(reasoning))
    }

    /**
     * 以命名强度写入思考字段。
     *
     * @param request 请求构建器
     * @param effort 思考强度
     * @author Joker.X
     */
    private fun applyNamedReasoningEffort(request: MutableMap<String, JsonElement>, effort: ReasoningEffort) {
        request.putValue("reasoning_effort", if (effort == ReasoningEffort.OFF) "none" else effort.wireValue)
    }

    /**
     * 报告服务商不支持的思考强度。
     *
     * @param providerName 服务商展示名
     * @param effort 思考强度
     * @return 不会返回
     * @throws IllegalArgumentException 始终抛出
     * @author Joker.X
     */
    private fun unsupportedEffort(providerName: String, effort: ReasoningEffort): Nothing =
        throw IllegalArgumentException("${providerName} 不支持 ${effort.displayName} thinking effort")

    /**
     * 校验思考强度与模型能力一致。
     *
     * @param config 模型配置
     * @return 校验后的思考强度
     * @throws IllegalArgumentException 模型不支持所选思考强度时
     * @author Joker.X
     */
    private fun validatedEffort(config: ModelConfig): ReasoningEffort {
        val effort = config.effectiveReasoningEffort
        val capabilities = config.reasoningCapabilities ?: return effort
        require(effort in capabilities.selectableEfforts) {
            "当前模型不支持 ${effort.displayName} thinking effort"
        }
        require(!capabilities.mandatory || effort != ReasoningEffort.OFF) {
            "当前模型强制启用思考，不能选择 Off"
        }
        return effort
    }

    /**
     * 判断模型是否为未声明能力的已知思考模型。
     *
     * @param sourceType 服务商来源类型
     * @param modelId 模型标识
     * @return 按模型命名规则判定为思考模型时为 true
     * @author Joker.X
     */
    private fun isLegacyReasoningModel(sourceType: String, modelId: String): Boolean {
        val model = modelId.trim().lowercase()
        return when (sourceType) {
            ProviderSourceTypes.OPENAI ->
                model.startsWith("gpt-5") || model.startsWith("gpt-6") || model.startsWith("o")
            ProviderSourceTypes.ANTHROPIC -> model.startsWith("claude-")
            ProviderSourceTypes.BAILIAN ->
                model.startsWith("qwen3.7-") ||
                    model.startsWith("qwen3.8-") ||
                    model.startsWith("kimi-") ||
                    "deepseek" in model
            ProviderSourceTypes.DEEPSEEK -> true
            ProviderSourceTypes.MOONSHOT -> model.startsWith("kimi-")
            ProviderSourceTypes.MIMO -> model.startsWith("mimo-v2.5") || model.startsWith("mimo-v2.6")
            ProviderSourceTypes.STEPFUN ->
                model == "step-5-preview" ||
                    model == "step-3.7-flash" ||
                    model.startsWith("step-3.5-flash-2603")
            ProviderSourceTypes.OPENROUTER -> true
            ProviderSourceTypes.MINIMAX,
            ProviderSourceTypes.SILICONFLOW,
            ProviderSourceTypes.CUSTOM -> false
            else -> false
        }
    }
}
