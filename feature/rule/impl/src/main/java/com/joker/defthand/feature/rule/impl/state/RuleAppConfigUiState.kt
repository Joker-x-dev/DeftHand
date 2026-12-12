package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.feature.rule.api.model.RuleGroupSection

/**
 * 应用规则组配置页面状态。
 *
 * 聚合全部启用订阅中该应用的规则组与适用于该应用的全局规则组，按订阅分节展示。
 *
 * @param appId 应用包名
 * @param title 页面标题，取应用名称
 * @param sections 按订阅分节的规则组
 * @author Joker.X
 */
data class RuleAppConfigUiState(
    val appId: String = "",
    val title: String = "",
    val sections: List<RuleGroupSection> = emptyList(),
)
