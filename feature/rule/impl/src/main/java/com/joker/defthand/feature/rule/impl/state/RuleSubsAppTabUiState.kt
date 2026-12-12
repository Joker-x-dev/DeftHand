package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleAppRow

/**
 * 订阅应用规则标签页状态。
 *
 * @param rows 按当前排序与筛选条件加工后的应用行列表
 * @author Joker.X
 */
data class RuleSubsAppTabUiState(
    val rows: List<RuleAppRow> = emptyList(),
)
