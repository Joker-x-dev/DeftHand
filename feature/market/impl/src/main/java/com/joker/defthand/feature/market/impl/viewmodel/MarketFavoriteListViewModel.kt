package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.model.withFavoriteState
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 我的收藏分页列表基类。
 *
 * 收藏页按「录制 / 订阅」拆成两个独立标签，每个标签持有自己的分页状态，
 * 因此方案类型由子类固定传入，切标签只切换展示的标签，不复用分页状态。
 *
 * @param marketRepository 方案市场仓库
 * @param favoriteToggler 方案收藏切换器
 * @param mode 当前标签的方案类型
 * @author Joker.X
 */
abstract class MarketFavoriteListViewModel(
    private val marketRepository: MarketRepository,
    private val favoriteToggler: MarketFavoriteToggler,
    val mode: MarketMode,
) : BaseNetWorkListViewModel<MarketPlan>() {

    /** 我的收藏每页条数。 */
    override val pageSize: Int get() = FAVORITE_PAGE_SIZE

    /** 列表首屏是否保留最短加载时间。 */
    override val enableMinLoadingTime: Boolean get() = true

    init {
        initLoad()
    }

    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> =
        marketRepository.favoritePage(page = currentPage, size = pageSize, mode = mode)
            .map { response ->
                // 收藏列表里的方案本身已处于收藏状态，接口不回填该字段，这里统一置为已收藏。
                response.copy(
                    data = response.data?.let { page ->
                        page.copy(
                            list = page.list?.map { plan -> plan.copy(favorited = true) },
                        )
                    },
                )
            }

    /**
     * 切换收藏列表中某个方案的收藏状态。
     *
     * 列表项先按点击结果就地更新，服务端确认取消收藏后再移除该方案，避免请求失败时丢失条目。
     *
     * @param plan 被点击的方案
     * @author Joker.X
     */
    fun onToggleFavorite(plan: MarketPlan) {
        viewModelScope.launch {
            val result = favoriteToggler.toggle(mode, plan) { favorited, favoriteCount ->
                _listData.value =
                    _listData.value.withFavoriteState(plan.id, favorited, favoriteCount)
            }
            if (result != null && !result.favorited) {
                _listData.value = _listData.value.filterNot { it.id == plan.id }
                if (_listData.value.isEmpty()) {
                    _uiState.value = BaseNetWorkListUiState.Empty
                }
            }
        }
    }

    private companion object {

        /** 我的收藏每页条数。 */
        const val FAVORITE_PAGE_SIZE = 10
    }
}
