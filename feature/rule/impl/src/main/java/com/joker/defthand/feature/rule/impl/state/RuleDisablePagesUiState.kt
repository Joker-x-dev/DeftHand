package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleDisabledPageRow

/**
 * 按页面禁用页面状态。
 *
 * @param disabled 已禁用规则的页面，按应用名与界面名排序
 * @param candidates 可添加的页面，来自界面日志中记录过的顶层界面
 * @author Joker.X
 */
data class RuleDisablePagesUiState(
    val disabled: List<RuleDisabledPageRow> = emptyList(),
    val candidates: List<RuleDisabledPageRow> = emptyList(),
)
