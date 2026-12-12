package com.joker.defthand.feature.rule.api.model

/**
 * 排除配置中的页面条目。
 *
 * @param appId 应用包名
 * @param activityId 界面完整类名
 * @param checked 是否已排除
 * @author Joker.X
 */
data class RuleExcludePageRow(
    val appId: String,
    val activityId: String,
    val checked: Boolean,
)
