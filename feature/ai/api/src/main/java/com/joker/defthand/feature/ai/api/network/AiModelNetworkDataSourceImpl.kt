package com.joker.defthand.feature.ai.api.network

import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.PageRequest
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import javax.inject.Inject

/**
 * AI 模型相关数据源实现类
 *
 * @param aiModelService AI 模型服务接口，用于发起实际的网络请求
 * @author Joker.X
 */
class AiModelNetworkDataSourceImpl @Inject constructor(
    private val aiModelService: AiModelService
) : BaseNetworkDataSource(), AiModelNetworkDataSource {

    /**
     * 分页查询端侧模型
     *
     * @param params 分页请求参数
     * @return 模型分页数据响应
     * @author Joker.X
     */
    override suspend fun getModelPage(params: PageRequest): NetworkResponse<NetworkPageData<AiModel>> {
        return aiModelService.getModelPage(params)
    }
}
