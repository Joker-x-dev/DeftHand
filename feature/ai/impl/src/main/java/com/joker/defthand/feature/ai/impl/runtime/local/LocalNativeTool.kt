package com.joker.defthand.feature.ai.impl.runtime.local

/**
 * 端侧原生工具声明。
 *
 * 只承载交给 LiteRT-LM 的 OpenAI function Schema JSON，与具体推理库类型解耦，
 * 便于 Provider 层、会话预算与单元测试在不加载推理库类的情况下读取工具声明。
 *
 * @param descriptionJson 工具 Schema JSON
 * @author Joker.X
 */
data class LocalNativeTool(
    val descriptionJson: String,
)
