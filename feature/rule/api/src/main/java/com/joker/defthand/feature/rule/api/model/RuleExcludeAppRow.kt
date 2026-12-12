package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.core.ui.component.state.TriState

/**
 * 排除配置中的应用条目。
 *
 * @param appId 应用包名
 * @param appName 应用显示名称
 * @param state 三态开关状态：默认、强制启用、排除
 * @author Joker.X
 */
data class RuleExcludeAppRow(
    val appId: String,
    val appName: String,
    val state: TriState,
)
