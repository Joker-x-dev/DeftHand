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
import com.joker.defthand.core.network.annotation.RequireLogin
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * 方案市场接口。
 *
 * 规则方案与录制方案在后端分属两套控制器与两张表，因此每个动作都按方案类型分开声明，
 * 不做合并入口。
 *
 * @author Joker.X
 */
interface MarketService {

    /**
     * 规则方案市场列表。
     *
     * @param params 分页与排序参数
     * @return 已上架的规则方案分页数据
     * @author Joker.X
     */
    @POST("market/rule/page")
    suspend fun rulePage(
        @Body params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 规则方案详情。
     *
     * @param id 方案 ID
     * @return 方案详情，不含正文
     * @author Joker.X
     */
    @GET("market/rule/info")
    suspend fun ruleInfo(@Query("id") id: Long): NetworkResponse<MarketPlan>

    /**
     * 我发布的规则方案。
     *
     * @param params 分页参数
     * @return 当前用户发布的规则方案分页数据，包含全部状态
     * @author Joker.X
     */
    @POST("market/rule/my")
    suspend fun ruleMy(
        @Body params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 规则方案正文。
     *
     * @param id 方案 ID
     * @param download 1 表示计入下载数
     * @return 规则方案 JSON5 原文
     * @author Joker.X
     */
    @Streaming
    @GET("market/rule/raw")
    suspend fun ruleRaw(
        @Query("id") id: Long,
        @Query("download") download: Int = 1,
    ): ResponseBody

    /**
     * 发布规则方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案，不含正文
     * @author Joker.X
     */
    @POST("market/rule/add")
    suspend fun publishRule(@Body params: MarketPublishRequest): NetworkResponse<MarketPlan>

    /**
     * 更新已发布的规则方案。
     *
     * @param params 更新请求参数
     * @return 更新后的方案
     * @author Joker.X
     */
    @POST("market/rule/update")
    suspend fun updateRule(@Body params: MarketUpdateRequest): NetworkResponse<MarketPlan>

    /**
     * 录制方案市场列表。
     *
     * @param params 分页与排序参数
     * @return 已上架的录制方案分页数据
     * @author Joker.X
     */
    @POST("market/record/page")
    suspend fun recordPage(
        @Body params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 录制方案详情。
     *
     * @param id 方案 ID
     * @return 方案详情，不含正文
     * @author Joker.X
     */
    @GET("market/record/info")
    suspend fun recordInfo(@Query("id") id: Long): NetworkResponse<MarketPlan>

    /**
     * 我发布的录制方案。
     *
     * @param params 分页参数
     * @return 当前用户发布的录制方案分页数据，包含全部状态
     * @author Joker.X
     */
    @POST("market/record/my")
    suspend fun recordMy(
        @Body params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>

    /**
     * 录制方案正文。
     *
     * @param id 方案 ID
     * @param download 1 表示计入下载数
     * @return 录制方案 JSON 原文
     * @author Joker.X
     */
    @Streaming
    @GET("market/record/raw")
    suspend fun recordRaw(
        @Query("id") id: Long,
        @Query("download") download: Int = 1,
    ): ResponseBody

    /**
     * 发布录制方案。
     *
     * @param params 发布请求参数
     * @return 保存后的方案，不含正文
     * @author Joker.X
     */
    @POST("market/record/add")
    suspend fun publishRecord(@Body params: MarketPublishRequest): NetworkResponse<MarketPlan>

    /**
     * 更新已发布的录制方案。
     *
     * @param params 更新请求参数
     * @return 更新后的方案
     * @author Joker.X
     */
    @POST("market/record/update")
    suspend fun updateRecord(@Body params: MarketUpdateRequest): NetworkResponse<MarketPlan>

    /**
     * 举报方案。
     *
     * @param params 举报请求参数
     * @return 举报结果
     * @author Joker.X
     */
    @POST("market/report/add")
    suspend fun report(@Body params: MarketReportRequest): NetworkResponse<Unit>

    /**
     * 切换方案收藏状态。
     *
     * 收藏以当前用户为维度记录，已收藏时取消收藏，未收藏时新增收藏。
     *
     * @param params 收藏切换请求参数
     * @return 切换后的收藏状态与收藏数
     * @author Joker.X
     */
    @RequireLogin
    @POST("market/favorite/toggle")
    suspend fun favoriteToggle(
        @Body params: MarketFavoriteRequest,
    ): NetworkResponse<MarketFavoriteData>

    /**
     * 我的收藏列表。
     *
     * @param params 分页与方案类型参数
     * @return 当前用户收藏的方案分页数据
     * @author Joker.X
     */
    @RequireLogin
    @POST("market/favorite/page")
    suspend fun favoritePage(
        @Body params: MarketFavoritePageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>>
}
