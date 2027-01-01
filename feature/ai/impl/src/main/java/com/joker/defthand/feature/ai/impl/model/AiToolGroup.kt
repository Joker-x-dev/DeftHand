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

    /** 当前设备可以打开或关闭的工具，不支持的关闭项不阻塞批量禁用。 */
    val switchable: List<AiToolItem>
        get() = tools.filter { it.enabled || (it.implemented && it.visibleOnCurrentDevice) }

    /** 是否整组启用。 */
    val allEnabled: Boolean
        get() = switchable.isNotEmpty() && switchable.all { it.enabled && it.missingActions.isEmpty() }
}
