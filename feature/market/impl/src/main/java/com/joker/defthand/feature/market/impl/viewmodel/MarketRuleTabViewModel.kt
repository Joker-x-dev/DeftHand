package com.joker.defthand.feature.market.impl.viewmodel

import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.feature.market.impl.viewmodel.MarketFavoriteToggler
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * 方案市场-订阅方案标签 ViewModel。
 *
 * 只负责已上架订阅方案的分页读取与收藏切换；排序与分类切换由 [BaseMarketTabViewModel] 提供，
 * 方案详情跳转由页面承担。
 *
 * @param marketRepository 方案市场仓库
 * @param favoriteToggler 方案收藏切换器
 * @author Joker.X
 */
@HiltViewModel
class MarketRuleTabViewModel @Inject constructor(
    marketRepository: MarketRepository,
    favoriteToggler: MarketFavoriteToggler,
) : BaseMarketTabViewModel(marketRepository, favoriteToggler) {

    /** 订阅标签固定读取规则方案。 */
    override val marketMode: MarketMode = MarketMode.RULE

    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> =
        marketRepository.rulePage(
            page = currentPage,
            size = pageSize,
            sort = currentSort,
            category = currentCategory,
            keyword = currentKeyword,
        )
}
