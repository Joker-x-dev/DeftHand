package com.joker.defthand.feature.market.api.network

import com.joker.defthand.feature.market.api.model.MarketFavoriteData
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.MarketFavoritePageRequest
import com.joker.defthand.core.model.request.MarketFavoriteRequest
import com.joker.defthand.core.model.request.MarketPageRequest
import com.joker.defthand.core.model.request.MarketPublishRequest
import com.joker.defthand.core.model.request.MarketReportRequest
import com.joker.defthand.core.model.request.MarketUpdateRequest

/**
 * 方案市场数据源接口。
 *
 * @author Joker.X
 */
internal interface MarketNetworkDataSource {

    /**
     * 规则方案市场列表。
     *
     * @param params 分页与排序参数
     * @return 规则方案分页响应
     * @author Joker.X
     */
    suspend fun rulePage(params: MarketPageRequest): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 规则方案详情。
     *
     * @param id 方案 ID
     * @return 规则方案详情响应
     * @author Joker.X
     */
    suspend fun ruleInfo(id: Long): NetworkResponse<MarketPlan>

    /**
     * 我发布的规则方案。
     *
     * @param params 分页参数
     * @return 规则方案分页响应
     * @author Joker.X
     */
    suspend fun ruleMy(params: MarketPageRequest): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 规则方案正文。
     *
     * @param id 方案 ID
     * @return 规则方案 JSON5 原文
     * @author Joker.X
     */
    suspend fun ruleRaw(id: Long): String

    /**
     * 发布规则方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案响应
     * @author Joker.X
     */
    suspend fun publishRule(params: MarketPublishRequest): NetworkResponse<MarketPlan>

    /**
     * 更新已发布的规则方案。
     *
     * @param params 更新请求参数
     * @return 更新后的方案响应
     * @author Joker.X
     */
    suspend fun updateRule(params: MarketUpdateRequest): NetworkResponse<MarketPlan>

    /**
     * 录制方案市场列表。
     *
     * @param params 分页与排序参数
     * @return 录制方案分页响应
     * @author Joker.X
     */
    suspend fun recordPage(params: MarketPageRequest): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 录制方案详情。
     *
     * @param id 方案 ID
     * @return 录制方案详情响应
     * @author Joker.X
     */
    suspend fun recordInfo(id: Long): NetworkResponse<MarketPlan>

    /**
     * 我发布的录制方案。
     *
     * @param params 分页参数
     * @return 录制方案分页响应
     * @author Joker.X
     */
    suspend fun recordMy(params: MarketPageRequest): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 录制方案正文。
     *
     * @param id 方案 ID
     * @return 录制方案 JSON 原文
     * @author Joker.X
     */
    suspend fun recordRaw(id: Long): String

    /**
     * 发布录制方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案响应
     * @author Joker.X
     */
    suspend fun publishRecord(params: MarketPublishRequest): NetworkResponse<MarketPlan>

    /**
     * 更新已发布的录制方案。
     *
     * @param params 更新请求参数
     * @return 更新后的方案响应
     * @author Joker.X
     */
    suspend fun updateRecord(params: MarketUpdateRequest): NetworkResponse<MarketPlan>

    /**
     * 举报方案。
     *
     * @param params 举报请求参数
     * @return 举报结果响应
     * @author Joker.X
     */
    suspend fun report(params: MarketReportRequest): NetworkResponse<Unit>

    /**
     * 切换方案收藏状态。
     *
     * @param params 收藏切换请求参数
     * @return 切换后的收藏状态与收藏数响应
     * @author Joker.X
     */
    suspend fun favoriteToggle(params: MarketFavoriteRequest): NetworkResponse<MarketFavoriteData>

    /**
     * 我的收藏列表。
     *
     * @param params 分页与方案类型参数
     * @return 收藏方案分页响应
     * @author Joker.X
     */
    suspend fun favoritePage(
        params: MarketFavoritePageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>
}
