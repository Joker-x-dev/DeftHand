package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory

/**
 * 分类筛选标签。
 *
 * 首项固定为全部工具，[category] 为空表示全部；计数基于当前标签页可见的工具。
 *
 * @param category 分区类别，null 表示全部
 * @param enabledCount 已启用数量
 * @param totalCount 工具总数
 * @author Joker.X
 */
internal data class AiToolFilterChip(
    val category: AgentToolCategory?,
    val enabledCount: Int,
    val totalCount: Int,
)
