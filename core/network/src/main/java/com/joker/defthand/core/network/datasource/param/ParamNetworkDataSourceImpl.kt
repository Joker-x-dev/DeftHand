package com.joker.defthand.core.network.datasource.param

import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.core.network.service.ParamService
import javax.inject.Inject

/**
 * 系统参数数据源实现。
 *
 * @param paramService 系统参数接口
 * @author Joker.X
 */
class ParamNetworkDataSourceImpl @Inject constructor(
    private val paramService: ParamService,
) : BaseNetworkDataSource(), ParamNetworkDataSource {

    override suspend fun getParam(key: String): NetworkResponse<String> =
        paramService.getParam(key)
}
