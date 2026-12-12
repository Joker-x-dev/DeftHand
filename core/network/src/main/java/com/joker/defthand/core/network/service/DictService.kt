package com.joker.defthand.core.network.service

import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.DictDataRequest
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * 字典接口。
 *
 * 字典项由服务端维护，客户端只按类型键取用，不在本地复制字典内容。
 *
 * @author Joker.X
 */
interface DictService {

    /**
     * 获取字典数据。
     *
     * @param params 字典类型键集合
     * @return 以字典类型键为键的字典项集合
     * @author Joker.X
     */
    @POST("dict/info/data")
    suspend fun getDictData(
        @Body params: DictDataRequest,
    ): NetworkResponse<Map<String, List<DictItem>>>
}
