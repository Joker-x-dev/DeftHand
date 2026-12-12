package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleRow

/**
 * 规则组详情页面状态。
 *
 * @param title 规则组名称
 * @param desc 规则组说明
 * @param owner 归属说明，应用名或「全局规则」
 * @param checked 规则组当前是否启用
 * @param rules 规则列表
 * @author Joker.X
 */
data class RuleGroupDetailUiState(
    val title: String = "",
    val desc: String? = null,
    val owner: String = "",
    val checked: Boolean = false,
    val rules: List<RuleRow> = emptyList(),
)
