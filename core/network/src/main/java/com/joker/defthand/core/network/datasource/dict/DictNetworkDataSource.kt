package com.joker.defthand.core.network.datasource.dict

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.DictDataRequest

/**
 * 字典数据源接口。
 *
 * @author Joker.X
 */
interface DictNetworkDataSource {

    /**
     * 获取字典数据。
     *
     * @param params 字典类型键集合
     * @return 以字典类型键为键的字典项集合响应
     * @author Joker.X
     */
    suspend fun getDictData(
        params: DictDataRequest,
    ): NetworkResponse<Map<String, List<DictItem>>>
}
