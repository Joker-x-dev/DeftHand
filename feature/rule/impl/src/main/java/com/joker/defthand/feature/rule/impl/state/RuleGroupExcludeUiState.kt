package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleExcludeAppRow
import com.joker.defthand.feature.rule.api.model.RuleExcludePageRow

/**
 * 规则组排除配置页面状态。
 *
 * @param title 规则组名称
 * @param isGlobal 是否为全局规则组
 * @param apps 候选应用，已按名称排序
 * @param pages 候选页面，仅应用规则组有值
 * @author Joker.X
 */
data class RuleGroupExcludeUiState(
    val title: String = "",
    val isGlobal: Boolean = false,
    val apps: List<RuleExcludeAppRow> = emptyList(),
    val pages: List<RuleExcludePageRow> = emptyList(),
)
