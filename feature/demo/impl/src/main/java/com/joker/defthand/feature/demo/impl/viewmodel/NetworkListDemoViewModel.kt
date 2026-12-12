package com.joker.defthand.feature.demo.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.core.data.repository.GoodsRepository
import com.joker.defthand.core.model.entity.Goods
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.GoodsSearchRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * Network List Demo 示例页 ViewModel
 *
 * @param goodsRepository 商品数据仓库
 * @author Joker.X
 */
@HiltViewModel
class NetworkListDemoViewModel @Inject constructor(
    private val goodsRepository: GoodsRepository
) : BaseNetWorkListViewModel<Goods>(
) {

    /** 首屏加载至少保持基类规定的最短时长 */
    override val enableMinLoadingTime: Boolean get() = true

    /** 商品列表每页请求数量 */
    override val pageSize: Int get() = 15

    init {
        initLoad()
    }

    /**
     * 获取商品列表响应流
     *
     * @return 商品分页数据流
     * @author Joker.X
     */
    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<Goods>>> {
        return goodsRepository.getGoodsPage(
            GoodsSearchRequest(
                page = currentPage,
                size = pageSize
            )
        )
    }
}
