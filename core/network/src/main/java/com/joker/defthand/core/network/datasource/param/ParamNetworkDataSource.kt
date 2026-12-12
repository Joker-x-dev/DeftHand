package com.joker.defthand.core.network.datasource.param

import com.joker.defthand.core.model.network.NetworkResponse

/**
 * 系统参数数据源接口。
 *
 * @author Joker.X
 */
interface ParamNetworkDataSource {

    /**
     * 按参数键获取参数内容。
     *
     * @param key 参数键
     * @return 参数内容响应
     * @author Joker.X
     */
    suspend fun getParam(key: String): NetworkResponse<String>
}
