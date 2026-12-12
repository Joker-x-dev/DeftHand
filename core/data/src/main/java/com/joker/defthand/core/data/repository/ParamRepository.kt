package com.joker.defthand.core.data.repository

import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.datasource.param.ParamNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 系统参数仓库。
 *
 * 协议与隐私政策正文由服务端维护，客户端只按参数键取用，不在本地内置文案。
 *
 * @param paramNetworkDataSource 系统参数网络数据源
 * @author Joker.X
 */
class ParamRepository @Inject constructor(
    private val paramNetworkDataSource: ParamNetworkDataSource,
) {

    /**
     * 获取富文本参数内容。
     *
     * 服务端未配置时返回空字符串，由页面按缺省文案处理。
     *
     * @param key 参数键
     * @return 富文本内容的响应流
     * @author Joker.X
     */
    fun getRichText(key: String): Flow<NetworkResponse<String>> = flow {
        val response = paramNetworkDataSource.getParam(key)
        emit(response.copy(data = response.data.orEmpty()))
    }.flowOn(Dispatchers.IO)
}
