package com.joker.defthand.feature.market.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * 我的发布-录制方案 ViewModel。
 *
 * 读取本人发布的录制方案，包含待审核、已拒绝与已下架记录，按更新时间倒序。
 *
 * @param marketRepository 方案市场仓库
 * @author Joker.X
 */
@HiltViewModel
class MarketMyPublishRecordViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
) : BaseNetWorkListViewModel<MarketPlan>() {

    override val pageSize: Int get() = MY_PUBLISH_PAGE_SIZE

    init {
        initLoad()
    }

    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> =
        marketRepository.recordMy(page = currentPage, size = pageSize)

    private companion object {

        /** 我的发布每页条数。 */
        const val MY_PUBLISH_PAGE_SIZE = 10
    }
}
