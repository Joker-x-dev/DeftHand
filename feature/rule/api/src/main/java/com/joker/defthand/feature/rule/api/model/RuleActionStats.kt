package com.joker.defthand.feature.rule.api.model

import kotlin.math.roundToInt

/**
 * 规则动作执行统计
 *
 * 由触发记录聚合而来，今日次数与成功率共用同一份统计，避免分别查询造成口径不一致。
 *
 * @param total 记录总数
 * @param succeeded 执行成功的记录数
 * @author Joker.X
 */
data class RuleActionStats(
    val total: Int = 0,
    val succeeded: Int = 0,
) {

    /**
     * 成功率百分比（四舍五入取整）。
     *
     * @return 成功率百分比，无记录时为 null
     * @author Joker.X
     */
    val successRatePercent: Int?
        get() = if (total <= 0) null else (succeeded * 100f / total).roundToInt()
}
