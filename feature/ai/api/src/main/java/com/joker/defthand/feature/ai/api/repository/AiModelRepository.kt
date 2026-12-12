package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.PageRequest
import com.joker.defthand.feature.ai.api.network.AiModelNetworkDataSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * AI 模型仓库。
 *
 * 只负责后端可下载模型清单的网络分页请求，不做本地持久化；
 * 用户下载或导入的模型存于 `ai_local_model` 表（见 `LocalModelRepository`）。
 *
 * @param aiModelNetworkDataSource AI 模型网络数据源
 * @author Joker.X
 */
@Singleton
class AiModelRepository @Inject constructor(
    private val aiModelNetworkDataSource: AiModelNetworkDataSource,
) {

    /**
     * 分页查询端侧模型。
     *
     * @param params 分页请求参数
     * @return 模型分页数据 Flow
     * @author Joker.X
     */
    fun getModelPage(params: PageRequest): Flow<NetworkResponse<NetworkPageData<AiModel>>> =
        flow {
            emit(aiModelNetworkDataSource.getModelPage(params))
        }.flowOn(Dispatchers.IO)
}
