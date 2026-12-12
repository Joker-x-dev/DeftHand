package com.joker.defthand.feature.ai.api.network

import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.PageRequest
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * AI 模型相关接口
 *
 * @author Joker.X
 */
interface AiModelService {

    /**
     * 分页查询端侧模型
     *
     * @param params 分页请求参数
     * @return 模型分页数据响应
     * @author Joker.X
     */
    @POST("ai/model/page")
    suspend fun getModelPage(@Body params: PageRequest): NetworkResponse<NetworkPageData<AiModel>>
}
