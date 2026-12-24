package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.model.MarketSort
import com.joker.defthand.feature.market.api.model.withFavoriteState
import com.joker.defthand.feature.market.impl.viewmodel.MarketFavoriteToggler
import kotlinx.coroutines.launch

/**
 * 方案市场子标签 ViewModel 公共基类。
 *
 * 承载「录制 / 订阅」两个标签共有的排序与分类切换逻辑、分页参数与请求触发；
 * 具体标签只需实现 [BaseNetWorkListViewModel.requestListData] 区分数据来源。
 *
 * @param marketRepository 方案市场仓库
 * @param favoriteToggler 方案收藏切换器
 */
abstract class BaseMarketTabViewModel(
    protected val marketRepository: MarketRepository,
    private val favoriteToggler: MarketFavoriteToggler,
) : BaseNetWorkListViewModel<MarketPlan>() {

    /** 当前标签展示的方案类型，用于构造请求参数与收藏切换。 */
    protected abstract val marketMode: MarketMode

    /** 当前排序方式，切换后重新从第一页读取。 */
    private var sort = MarketSort.LATEST

    /** 当前分类筛选，为空表示不限分类。 */
    private var category: String? = null

    /** 当前搜索关键词，为空表示不按名称筛选。 */
    private var keyword: String? = null

    /** 市场列表每页条数。 */
    override val pageSize: Int get() = MARKET_PAGE_SIZE

    /** 列表首屏是否保留最短加载时间。 */
    override val enableMinLoadingTime: Boolean get() = true

    init {
        initLoad()
    }

    /**
     * 切换排序方式。
     *
     * 排序未变化时不重复请求，避免标签重复组合触发多余刷新。
     *
     * @param newSort 目标排序方式
     */
    fun onSortChanged(newSort: MarketSort) {
        if (newSort == sort) return
        sort = newSort
        retryRequest()
    }

    /**
     * 切换分类筛选。
     *
     * 分类未变化时不重复请求。
     *
     * @param newCategory 目标分类文本，为空表示不限分类
     */
    fun onCategoryChanged(newCategory: String?) {
        if (newCategory == category) return
        category = newCategory
        retryRequest()
    }

    /**
     * 更新搜索关键词。
     *
     * 去除首尾空白后为空视为不筛选；关键词未变化时不重复请求。
     *
     * @param newKeyword 搜索框输入内容
     */
    fun onKeywordChanged(newKeyword: String) {
        val normalized = newKeyword.trim().ifEmpty { null }
        if (normalized == keyword) return
        keyword = normalized
        retryRequest()
    }

    /**
     * 切换方案收藏状态。
     *
     * 列表项先按点击结果就地更新，服务端返回后以服务端结果为准，失败时回滚到切换前的状态。
     *
     * @param plan 被点击的方案
     * @author Joker.X
     */
    fun onToggleFavorite(plan: MarketPlan) {
        viewModelScope.launch {
            favoriteToggler.toggle(marketMode, plan) { favorited, favoriteCount ->
                _listData.value =
                    _listData.value.withFavoriteState(plan.id, favorited, favoriteCount)
            }
        }
    }

    /** 当前排序方式，供子类读取构造请求参数。 */
    protected val currentSort: MarketSort get() = sort

    /** 当前分类筛选，供子类读取构造请求参数。 */
    protected val currentCategory: String? get() = category

    /** 当前搜索关键词，供子类读取构造请求参数。 */
    protected val currentKeyword: String? get() = keyword

    private companion object {

        /** 市场列表每页条数。 */
        const val MARKET_PAGE_SIZE = 10
    }
}
