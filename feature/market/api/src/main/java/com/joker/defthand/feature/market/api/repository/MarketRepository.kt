package com.joker.defthand.feature.market.api.repository

import com.joker.defthand.feature.market.api.model.MarketFavoriteData
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.model.MarketSort
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.MarketFavoritePageRequest
import com.joker.defthand.core.model.request.MarketFavoriteRequest
import com.joker.defthand.core.model.request.MarketPageRequest
import com.joker.defthand.core.model.request.MarketPublishRequest
import com.joker.defthand.core.model.request.MarketReportRequest
import com.joker.defthand.core.model.request.MarketUpdateRequest
import com.joker.defthand.feature.market.api.network.MarketNetworkDataSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * 方案市场仓库。
 *
 * 按方案类型分发到对应的列表、详情与发布接口，页面只提交业务字段，不感知后端的分表结构。
 *
 * @param marketNetworkDataSource 方案市场网络数据源
 * @author Joker.X
 */
class MarketRepository @Inject internal constructor(
    private val marketNetworkDataSource: MarketNetworkDataSource,
) {

    /**
     * 规则方案市场列表。
     *
     * @param page 页码
     * @param size 每页大小
     * @param sort 排序方式
     * @param category 分类筛选，为空表示不限分类
     * @param keyword 搜索关键词，按方案名称模糊匹配，为空表示不筛选
     * @return 规则方案分页响应流
     * @author Joker.X
     */
    fun rulePage(
        page: Int,
        size: Int,
        sort: MarketSort = MarketSort.LATEST,
        category: String? = null,
        keyword: String? = null,
    ): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> = flow {
        emit(
            marketNetworkDataSource.rulePage(
                MarketPageRequest(
                    page = page,
                    size = size,
                    sort = sort.value,
                    category = category,
                    keyword = keyword,
                ),
            ),
        )
    }.flowOn(Dispatchers.IO)

    /**
     * 规则方案详情。
     *
     * @param id 方案 ID
     * @return 规则方案详情响应流
     * @author Joker.X
     */
    fun ruleInfo(id: Long): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.ruleInfo(id))
    }.flowOn(Dispatchers.IO)

    /**
     * 我发布的规则方案。
     *
     * @param page 页码
     * @param size 每页大小
     * @return 规则方案分页响应流，包含全部审核状态
     * @author Joker.X
     */
    fun ruleMy(page: Int, size: Int): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> = flow {
        emit(marketNetworkDataSource.ruleMy(MarketPageRequest(page = page, size = size)))
    }.flowOn(Dispatchers.IO)

    /**
     * 规则方案正文。
     *
     * 正文下载同时计入下载数，导入流程与检查更新共用同一份文本。
     *
     * @param id 方案 ID
     * @return 规则方案 JSON5 原文流
     * @author Joker.X
     */
    fun ruleRaw(id: Long): Flow<String> = flow {
        emit(marketNetworkDataSource.ruleRaw(id))
    }.flowOn(Dispatchers.IO)

    /**
     * 发布规则方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案响应流
     * @author Joker.X
     */
    fun publishRule(params: MarketPublishRequest): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.publishRule(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 录制方案市场列表。
     *
     * @param page 页码
     * @param size 每页大小
     * @param sort 排序方式
     * @param category 分类筛选，为空表示不限分类
     * @param keyword 搜索关键词，按方案名称模糊匹配，为空表示不筛选
     * @return 录制方案分页响应流
     * @author Joker.X
     */
    fun updateRule(params: MarketUpdateRequest): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.updateRule(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 录制方案市场列表。
     *
     * @param page 页码
     * @param size 每页大小
     * @param sort 排序方式
     * @param category 分类筛选，为空表示不限分类
     * @param keyword 搜索关键词，为空表示不筛选
     * @return 录制方案分页响应流
     * @author Joker.X
     */
    fun recordPage(
        page: Int,
        size: Int,
        sort: MarketSort = MarketSort.LATEST,
        category: String? = null,
        keyword: String? = null,
    ): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> = flow {
        emit(
            marketNetworkDataSource.recordPage(
                MarketPageRequest(
                    page = page,
                    size = size,
                    sort = sort.value,
                    category = category,
                    keyword = keyword,
                ),
            ),
        )
    }.flowOn(Dispatchers.IO)

    /**
     * 录制方案详情。
     *
     * @param id 方案 ID
     * @return 录制方案详情响应流
     * @author Joker.X
     */
    fun recordInfo(id: Long): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.recordInfo(id))
    }.flowOn(Dispatchers.IO)

    /**
     * 我发布的录制方案。
     *
     * @param page 页码
     * @param size 每页大小
     * @return 录制方案分页响应流，包含全部审核状态
     * @author Joker.X
     */
    fun recordMy(page: Int, size: Int): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> = flow {
        emit(marketNetworkDataSource.recordMy(MarketPageRequest(page = page, size = size)))
    }.flowOn(Dispatchers.IO)

    /**
     * 录制方案正文。
     *
     * @param id 方案 ID
     * @return 录制方案 JSON 原文流
     * @author Joker.X
     */
    fun recordRaw(id: Long): Flow<String> = flow {
        emit(marketNetworkDataSource.recordRaw(id))
    }.flowOn(Dispatchers.IO)

    /**
     * 发布录制方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案响应流
     * @author Joker.X
     */
    fun publishRecord(params: MarketPublishRequest): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.publishRecord(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 举报方案。
     *
     * @param params 举报请求参数
     * @return 举报结果响应流
     * @author Joker.X
     */
    fun updateRecord(params: MarketUpdateRequest): Flow<NetworkResponse<MarketPlan>> = flow {
        emit(marketNetworkDataSource.updateRecord(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 举报方案。
     *
     * @param params 举报请求参数
     * @return 举报结果响应流
     * @author Joker.X
     */
    fun report(params: MarketReportRequest): Flow<NetworkResponse<Unit>> = flow {
        emit(marketNetworkDataSource.report(params))
    }.flowOn(Dispatchers.IO)

    /**
     * 切换方案收藏状态。
     *
     * @param mode 方案类型
     * @param planId 方案 ID
     * @return 切换后的收藏状态与收藏数响应流
     * @author Joker.X
     */
    fun favoriteToggle(
        mode: MarketMode,
        planId: Long,
    ): Flow<NetworkResponse<MarketFavoriteData>> = flow {
        emit(
            marketNetworkDataSource.favoriteToggle(
                MarketFavoriteRequest(mode = mode.value, planId = planId),
            ),
        )
    }.flowOn(Dispatchers.IO)

    /**
     * 我的收藏列表。
     *
     * @param page 页码
     * @param size 每页大小
     * @param mode 方案类型，为空表示不限类型
     * @return 收藏方案分页响应流
     * @author Joker.X
     */
    fun favoritePage(
        page: Int,
        size: Int,
        mode: MarketMode? = null,
    ): Flow<NetworkResponse<NetworkPageData<MarketPlan>>> = flow {
        emit(
            marketNetworkDataSource.favoritePage(
                MarketFavoritePageRequest(page = page, size = size, mode = mode?.value),
            ),
        )
    }.flowOn(Dispatchers.IO)
}
