package com.joker.defthand.core.network.datasource.dict

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.DictDataRequest
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.core.network.service.DictService
import javax.inject.Inject

/**
 * 字典数据源实现。
 *
 * @param dictService 字典服务接口
 * @author Joker.X
 */
class DictNetworkDataSourceImpl @Inject constructor(
    private val dictService: DictService,
) : BaseNetworkDataSource(), DictNetworkDataSource {

    override suspend fun getDictData(
        params: DictDataRequest,
    ): NetworkResponse<Map<String, List<DictItem>>> = dictService.getDictData(params)
}
