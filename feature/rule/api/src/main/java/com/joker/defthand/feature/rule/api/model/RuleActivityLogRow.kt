package com.joker.defthand.feature.rule.api.model

/**
 * 界面切换记录展示行
 *
 * @param id 记录主键
 * @param appId 应用包名
 * @param appName 应用名称
 * @param activityId 界面名
 * @param ctime 记录时间
 * @author Joker.X
 */
data class RuleActivityLogRow(
    val id: Int,
    val appId: String,
    val appName: String,
    val activityId: String?,
    val ctime: Long,
)
