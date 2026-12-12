package com.joker.defthand.feature.demo.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseNetWorkViewModel
import com.joker.defthand.core.data.repository.GoodsRepository
import com.joker.defthand.core.model.entity.Goods
import com.joker.defthand.core.model.network.NetworkResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * 网络状态 Demo 页面 ViewModel
 *
 * @param goodsRepository 商品数据仓库
 * @author Joker.X
 */
@HiltViewModel
class NetworkDemoViewModel @Inject constructor(
    private val goodsRepository: GoodsRepository
) : BaseNetWorkViewModel<Goods>() {

    init {
        super.executeRequest()
    }

    /**
     * 获取商品信息响应流
     *
     * @return 商品信息响应流
     * @author Joker.X
     */
    override fun requestApiFlow(): Flow<NetworkResponse<Goods>> {
        return goodsRepository.getGoodsInfo("1")
    }
}
