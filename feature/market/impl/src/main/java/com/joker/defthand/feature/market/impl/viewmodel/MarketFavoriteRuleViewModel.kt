package com.joker.defthand.feature.market.impl.viewmodel

import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 我的收藏-订阅方案 ViewModel。
 *
 * 固定读取当前用户收藏的订阅方案，与录制标签各自持有独立分页状态。
 *
 * @param marketRepository 方案市场仓库
 * @param favoriteToggler 方案收藏切换器
 * @author Joker.X
 */
@HiltViewModel
class MarketFavoriteRuleViewModel @Inject constructor(
    marketRepository: MarketRepository,
    favoriteToggler: MarketFavoriteToggler,
) : MarketFavoriteListViewModel(marketRepository, favoriteToggler, MarketMode.RULE)
