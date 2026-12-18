package com.joker.defthand.feature.ai.api.model.subagent

import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import kotlinx.serialization.Serializable

/**
 * 子智能体运行与模型配置。
 *
 * [modelId] 仅作用于干净上下文的子任务：为空表示跟随主模型并复用请求前缀缓存，非空时使用启用的
 * 独立模型配置；继承父上下文的 fork 始终沿用父模型，保证历史前缀与思考签名兼容。
 *
 * @param enabled 是否向主智能体发布 subagent 工具
 * @param modelId 独立模型标识，null 表示跟随主模型；本地模型以 local: 前缀携带模型标识
 * @param reasoningEffort 思考强度请求取值，null 表示跟随模型默认
 * @param maxConcurrent 同时运行的子智能体上限，未经验证的持久化值按有效范围收敛
 * @param maxSteps 单次子任务允许的模型轮次上限
 */
@Serializable
data class SubagentSettings(
    val enabled: Boolean = true,
    val modelId: String? = null,
    val reasoningEffort: String? = null,
    val maxConcurrent: Int = DEFAULT_MAX_CONCURRENT,
    val maxSteps: Int = DEFAULT_MAX_STEPS,
) {

    /** 可解析的思考强度，非法取值视为跟随模型默认。 */
    val resolvedReasoningEffort: ReasoningEffort?
        get() = ReasoningEffort.fromWireValue(reasoningEffort)

    /** 收敛到有效范围的并发上限。 */
    val effectiveMaxConcurrent: Int
        get() = maxConcurrent.coerceIn(MIN_MAX_CONCURRENT, MAX_MAX_CONCURRENT)

    /** 收敛到有效范围的步数上限。 */
    val effectiveMaxSteps: Int
        get() = maxSteps.coerceIn(MIN_MAX_STEPS, MAX_MAX_STEPS)

    /**
     * 收敛持久化取值。
     *
     * 空白模型标识表示跟随主模型；思考强度只保留可识别的请求取值；并发与步数按有效范围裁剪。
     *
     * @return 收敛后的设置
     */
    fun normalized(): SubagentSettings = copy(
        modelId = modelId?.trim()?.takeIf { it.isNotEmpty() },
        reasoningEffort = resolvedReasoningEffort?.wireValue,
        maxConcurrent = effectiveMaxConcurrent,
        maxSteps = effectiveMaxSteps,
    )

    companion object {

        /** 默认并发上限。 */
        const val DEFAULT_MAX_CONCURRENT = 4

        /** 并发上限最小值。 */
        const val MIN_MAX_CONCURRENT = 1

        /** 并发上限最大值。 */
        const val MAX_MAX_CONCURRENT = 8

        /** 默认步数上限。 */
        const val DEFAULT_MAX_STEPS = 24

        /** 步数上限最小值。 */
        const val MIN_MAX_STEPS = 8

        /** 步数上限最大值。 */
        const val MAX_MAX_STEPS = 64

        /** 并发上限的快捷候选。 */
        val CONCURRENT_CHOICES = listOf(2, 3, 4, 6, 8)

        /** 步数上限的快捷候选。 */
        val MAX_STEPS_CHOICES = listOf(16, 24, 32, 48)
    }
}
