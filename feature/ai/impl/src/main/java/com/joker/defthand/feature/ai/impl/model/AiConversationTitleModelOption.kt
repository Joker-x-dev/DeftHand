package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.impl.component.providerName

/**
 * 会话标题设置页可选的模型。
 *
 * [configId] 为空表示跟随当前对话模型；[reasoningEfforts] 是该模型可选的思考强度，
 * 为空表示服务商未声明能力，标题生成使用自动最低强度。
 *
 * @param configId 供应商配置标识，空字符串表示跟随当前模型
 * @param providerName 供应商显示名
 * @param modelName 模型标识
 * @param reasoningEfforts 可选思考强度
 * @author Joker.X
 */
internal data class AiConversationTitleModelOption(
    val configId: String,
    val providerName: String,
    val modelName: String,
    val reasoningEfforts: List<ReasoningEffort>,
)
