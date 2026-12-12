package com.joker.defthand.feature.market.api.model

import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan

/**
 * 方案市场搜索结果条目。
 *
 * 搜索同时命中规则与录制方案，列表项因此携带方案类型，用于卡片渲染与详情跳转。
 *
 * @param plan 方案摘要
 * @param mode 方案类型
 * @author Joker.X
 */
data class MarketSearchItem(
    val plan: MarketPlan,
    val mode: MarketMode,
)
