package com.joker.defthand.feature.rule.api.model

/**
 * 按页面禁用中的单个页面。
 *
 * @param appId 应用包名
 * @param appName 应用显示名称
 * @param activityId 界面完整类名
 * @author Joker.X
 */
data class RuleDisabledPageRow(
    val appId: String,
    val appName: String,
    val activityId: String,
)
