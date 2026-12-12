package com.joker.defthand.feature.ai.api.network

import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.PageRequest

/**
 * AI 模型相关数据源接口
 *
 * @author Joker.X
 */
interface AiModelNetworkDataSource {

    /**
     * 分页查询端侧模型
     *
     * @param params 分页请求参数
     * @return 模型分页数据响应
     * @author Joker.X
     */
    suspend fun getModelPage(params: PageRequest): NetworkResponse<NetworkPageData<AiModel>>
}
