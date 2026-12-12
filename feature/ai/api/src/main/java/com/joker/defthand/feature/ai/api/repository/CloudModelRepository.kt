package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.network.CloudModelNetworkDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 云端模型接口探测仓库。
 *
 * 以 OpenAI 兼容协议访问用户自建接口的 `/models` 端点，返回可用模型 ID 列表；
 * 「拉取模型列表」与「测试连接」共用本仓库，避免页面层直接发起网络请求。
 *
 * 地址与 API Key 都由用户提供，因此走外部端点数据源，不经过本应用的鉴权链路。
 *
 * @param cloudModelNetworkDataSource 云端模型接口数据源
 * @author Joker.X
 */
@Singleton
class CloudModelRepository @Inject constructor(
    private val cloudModelNetworkDataSource: CloudModelNetworkDataSource,
) {

    /**
     * 拉取 OpenAI 兼容接口的模型 ID 列表。
     *
     * @param baseUrl 用户填写的接口地址
     * @param apiKey 用户填写的 API Key，为空时不附带鉴权头
     * @return 模型 ID 列表
     * @author Joker.X
     */
    suspend fun fetchModelIds(baseUrl: String, apiKey: String): List<String> =
        cloudModelNetworkDataSource.fetchModelIds(baseUrl, apiKey)
}
