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
import com.joker.defthand.core.network.base.BaseNetworkDataSource
import com.joker.defthand.feature.market.api.network.MarketService
import javax.inject.Inject

/**
 * 方案市场数据源实现。
 *
 * @param marketService 方案市场服务接口
 * @author Joker.X
 */
internal class MarketNetworkDataSourceImpl @Inject constructor(
    private val marketService: MarketService,
) : BaseNetworkDataSource(), MarketNetworkDataSource {

    override suspend fun rulePage(
        params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>> = marketService.rulePage(params)

    override suspend fun ruleInfo(id: Long): NetworkResponse<MarketPlan> =
        marketService.ruleInfo(id)

    override suspend fun ruleMy(
        params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>> = marketService.ruleMy(params)

    override suspend fun ruleRaw(id: Long): String = marketService.ruleRaw(id).string()

    override suspend fun publishRule(params: MarketPublishRequest): NetworkResponse<MarketPlan> =
        marketService.publishRule(params)

    override suspend fun updateRule(params: MarketUpdateRequest): NetworkResponse<MarketPlan> =
        marketService.updateRule(params)

    override suspend fun recordPage(
        params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>> = marketService.recordPage(params)

    override suspend fun recordInfo(id: Long): NetworkResponse<MarketPlan> =
        marketService.recordInfo(id)

    override suspend fun recordMy(
        params: MarketPageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>> = marketService.recordMy(params)

    override suspend fun recordRaw(id: Long): String = marketService.recordRaw(id).string()

    override suspend fun publishRecord(params: MarketPublishRequest): NetworkResponse<MarketPlan> =
        marketService.publishRecord(params)

    override suspend fun updateRecord(params: MarketUpdateRequest): NetworkResponse<MarketPlan> =
        marketService.updateRecord(params)

    override suspend fun report(params: MarketReportRequest): NetworkResponse<Unit> =
        marketService.report(params)

    override suspend fun favoriteToggle(
        params: MarketFavoriteRequest,
    ): NetworkResponse<MarketFavoriteData> = marketService.favoriteToggle(params)

    override suspend fun favoritePage(
        params: MarketFavoritePageRequest,
    ): NetworkResponse<NetworkPageData<MarketPlan>> = marketService.favoritePage(params)
}
