package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.core.accessibility.NodeTreeEntry

/**
 * 节点检查页面状态。
 *
 * @param available 无障碍服务是否已连接
 * @param rows 当前页面的节点树，按层级展开
 * @author Joker.X
 */
data class RuleNodeInspectorUiState(
    val available: Boolean = false,
    val rows: List<NodeTreeEntry> = emptyList(),
)
