package com.joker.defthand.feature.market.impl.viewmodel

import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 我的收藏-录制方案 ViewModel。
 *
 * 固定读取当前用户收藏的录制方案，与订阅标签各自持有独立分页状态。
 *
 * @param marketRepository 方案市场仓库
 * @param favoriteToggler 方案收藏切换器
 * @author Joker.X
 */
@HiltViewModel
class MarketFavoriteRecordViewModel @Inject constructor(
    marketRepository: MarketRepository,
    favoriteToggler: MarketFavoriteToggler,
) : MarketFavoriteListViewModel(marketRepository, favoriteToggler, MarketMode.RECORD)
