package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.LocalModel

/**
 * AI 设置页顶部展示的当前模型摘要。
 *
 * 端侧模型携带 [localModel]，用于展示「性能调节」入口；云端模型该字段为 null。
 *
 * @param name 模型展示名
 * @param sourceLabel 来源标签（本地模型 / 云端模型）
 * @param detail 附加信息（上下文长度或云端模型标识）
 * @param localModel 当前选中的端侧模型
 * @author Joker.X
 */
data class AiSettingsCurrentModel(
    val name: String,
    val sourceLabel: String,
    val detail: String,
    val localModel: LocalModel?,
)
