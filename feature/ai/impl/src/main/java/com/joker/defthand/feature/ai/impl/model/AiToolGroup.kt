package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory

/**
 * 工具列表分区。
 *
 * 分区与工具目录的 [AgentToolCategory] 一一对应，顺序沿用工具目录分区声明顺序；
 * [enabledCount] 与 [allEnabled] 由组内工具启用状态派生，不单独持久化。
 *
 * @param category 分区类别
 * @param tools 分区内的工具
 * @author Joker.X
 */
internal data class AiToolGroup(
    val category: AgentToolCategory,
    val tools: List<AiToolItem>,
) {

    /** 已启用工具数量。 */
    val enabledCount: Int
        get() = tools.count { tool -> tool.enabled }

    /** 是否整组启用。 */
    val allEnabled: Boolean
        get() = tools.isNotEmpty() && enabledCount == tools.size
}
