package com.joker.defthand.feature.rule.api.model

/**
 * 规则组类型。
 *
 * 数值会写入触发记录并参与备份兼容，需保持稳定。
 *
 * @author Joker.X
 */
object RuleGroupType {
    /** 应用规则组 */
    const val App = 2

    /** 全局规则组 */
    const val Global = 3
}
