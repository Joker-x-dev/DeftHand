package com.joker.defthand.feature.rule.api.model

/**
 * 规则组详情中的单条规则。
 *
 * @param name 规则名称
 * @param action 动作名称
 * @param selectors 选择器文本列表
 * @author Joker.X
 */
data class RuleRow(
    val name: String,
    val action: String?,
    val selectors: List<String>,
)
