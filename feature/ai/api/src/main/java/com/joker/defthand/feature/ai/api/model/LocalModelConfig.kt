package com.joker.defthand.feature.ai.api.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * 端侧推理后端。
 *
 * 与 Google AI Edge Gallery 一致：只提供 GPU / CPU 两种，由用户选择，默认 GPU。
 * 图片识别由 GPU 上的视觉编码器完成，主后端可独立选择 CPU 或 GPU。
 *
 * @author Joker.X
 */
@Serializable
enum class ModelBackend {
    /** GPU 后端；图片识别需要它。 */
    GPU,

    /** CPU 后端；纯文本，速度通常慢于 GPU。 */
    CPU,
}

/**
 * 单个端侧模型的推理属性。
 *
 * @param backend 推理后端
 * @param maxNumTokens 上下文最大 token 数
 * @param topK 采样 Top-K
 * @param topP 采样 Top-P
 * @param temperature 采样温度
 * @param enableSpeculativeDecoding 是否启用投机解码（仅模型支持时生效）
 * @param recognitionMode 识别模式（仅视觉模型可调，默认综合）
 * @param thinkingEnabled 是否请求模型输出思考过程（仅模型支持时生效）
 * @param thinkingBudget 思考预算（token），仅在开启思考时生效
 * @author Joker.X
 */
@Immutable
@Serializable
data class LocalModelConfig(
    val backend: ModelBackend = ModelBackend.GPU,
    val maxNumTokens: Int = DEFAULT_MAX_TOKENS,
    val topK: Int = DEFAULT_TOP_K,
    val topP: Float = DEFAULT_TOP_P,
    val temperature: Float = DEFAULT_TEMPERATURE,
    val enableSpeculativeDecoding: Boolean = false,
    val recognitionMode: RecognitionMode = RecognitionMode.AUTO,
    val thinkingEnabled: Boolean = false,
    val thinkingBudget: Int = DEFAULT_THINKING_BUDGET,
) {
    companion object {
        /** 默认上下文长度（与 Google AI Edge Gallery 对齐）。 */
        const val DEFAULT_MAX_TOKENS = 1024

        /**
         * Agent 模型的上下文下限。
         *
         * 全量工具声明（约 8K token）加上系统提示与首轮输入会超过普通聊天默认值，
         * 低于该值时模型会在预填充阶段直接失败；实际仍受模型 [LocalModel.maxContextLength] 约束。
         */
        const val AGENT_MIN_CONTEXT_TOKENS = 16_384

        /** 默认思考预算（token）。 */
        const val DEFAULT_THINKING_BUDGET = 2048

        /** 默认 Top-K。 */
        const val DEFAULT_TOP_K = 64

        /** 默认 Top-P。 */
        const val DEFAULT_TOP_P = 0.95f

        /** 默认温度。 */
        const val DEFAULT_TEMPERATURE = 1.0f

        /** 上下文长度可选范围（与 Gallery 对齐：100~4096）。 */
        val MAX_TOKENS_RANGE = 100..4096

        /** Top-K 可选范围（与 Gallery 对齐：1~100）。 */
        val TOP_K_RANGE = 1..100
    }
}