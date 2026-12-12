package com.joker.defthand.feature.ai.api.model

/**
 * 模型能力声明。
 *
 * AI 模式按能力而非「本地/云端」选择感知路径：文本模型即可完成元素表选择，
 * 视觉能力仅用于纯图标等无文字界面的兜底，因此视觉不是准入门槛。
 *
 * @param text 文本推理能力，几乎所有模型具备
 * @param vision 图片输入能力，仅多模态模型具备
 * @param toolCalling 原生 function calling 能力
 * @param jsonOutput 能按提示输出 JSON，作为工具调用的兜底
 * @param maxContext 最大上下文长度
 * @param isLocal 是否为端侧模型
 * @author Joker.X
 */
data class ModelCapabilities(
    val text: Boolean = true,
    val vision: Boolean = false,
    val toolCalling: Boolean = false,
    val jsonOutput: Boolean = true,
    val maxContext: Int = 4096,
    val isLocal: Boolean = true,
)