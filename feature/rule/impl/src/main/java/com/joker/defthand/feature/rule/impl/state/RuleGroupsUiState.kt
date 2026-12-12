package com.joker.defthand.feature.rule.impl.state

import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.api.model.RuleGroupSection

/**
 * 规则组列表页面状态。
 *
 * @param title 顶部栏标题
 * @param subtitle 顶部栏副标题，用于说明进入方式
 * @param sections 规则组分组
 * @param sort 当前排序字段
 * @author Joker.X
 */
data class RuleGroupsUiState(
    val title: String = "",
    val subtitle: String? = null,
    val sections: List<RuleGroupSection> = emptyList(),
    val sort: AppSortOption = AppSortOption.ByAppName,
)
