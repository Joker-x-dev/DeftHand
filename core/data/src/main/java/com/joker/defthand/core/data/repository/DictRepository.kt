package com.joker.defthand.core.data.repository

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.DictDataRequest
import com.joker.defthand.core.network.datasource.dict.DictNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 字典仓库。
 *
 * 字典内容由服务端维护，调用方按字典类型键取用，避免在客户端复制一份易失配的常量表。
 *
 * @param dictNetworkDataSource 字典网络数据源
 * @author Joker.X
 */
class DictRepository @Inject constructor(
    private val dictNetworkDataSource: DictNetworkDataSource,
) {

    /**
     * 按类型键获取字典项。
     *
     * @param type 字典类型键
     * @return 字典项集合响应流
     * @author Joker.X
     */
    fun getDictItems(type: String): Flow<NetworkResponse<List<DictItem>>> = flow {
        val response = dictNetworkDataSource.getDictData(DictDataRequest(types = listOf(type)))
        emit(
            NetworkResponse(
                data = response.data?.get(type).orEmpty(),
                code = response.code,
                message = response.message,
            ),
        )
    }.flowOn(Dispatchers.IO)
}
