package com.joker.defthand.feature.rule.api.model

/**
 * 规则组列表中的分组。
 *
 * 按类别查看时每个应用一个分组，按应用查看与全局查看时只有一个分组。
 *
 * @param subscriptionId 所属订阅 ID
 * @param appId 应用包名，全局分组为 null
 * @param title 分组标题
 * @param rows 分组内的规则组
 * @author Joker.X
 */
data class RuleGroupSection(
    val subscriptionId: Long = 0L,
    val appId: String?,
    val title: String,
    val rows: List<RuleGroupRow>,
)
