package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.DictRepository
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketSort
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.feature.market.impl.state.MarketTab
import com.joker.defthand.feature.market.impl.state.MarketTabState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 方案市场页 ViewModel。
 *
 * 承载「录制 / 订阅」子标签、排序方式与页面级跳转；
 * 两个子标签的分页数据由各自标签的 ViewModel 独立管理。
 *
 * @author Joker.X
 */
@HiltViewModel
class MarketHomeViewModel @Inject constructor(
    private val dictRepository: DictRepository,
) : BaseViewModel() {

    /** 当前选中的市场子标签。 */
    val selectedTab: StateFlow<MarketTab> = MarketTabState.selectedTab

    private val _sort = MutableStateFlow(MarketSort.LATEST)

    /** 当前排序方式，两个子标签共用同一份选择。 */
    val sort: StateFlow<MarketSort> = _sort.asStateFlow()

    private val _categories = MutableStateFlow<List<DictItem>>(emptyList())

    /** 分类筛选项，来自服务端 marketCategory 字典。 */
    val categories: StateFlow<List<DictItem>> = _categories.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)

    /** 当前分类筛选，为空表示不限分类。 */
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")

    /** 搜索框输入内容，两个子标签共用同一关键词。 */
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    init {
        loadCategories()
    }

    /**
     * 读取市场分类字典。
     *
     * 分类只影响列表筛选，加载失败不打断浏览，用户仍可按「全部」查看。
     *
     * @author Joker.X
     */
    private fun loadCategories() {
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = dictRepository.getDictItems(DICT_MARKET_CATEGORY).asResult(),
            showToast = false,
            onData = { items -> _categories.value = items },
        )
    }

    /**
     * 切换分类筛选。
     *
     * @param category 分类文本，为空表示不限分类
     * @author Joker.X
     */
    fun onCategorySelected(category: String?) {
        _selectedCategory.value = category
    }

    /**
     * 处理标签栏点击。
     *
     * @param tab 目标子标签
     * @author Joker.X
     */
    fun onTabSelected(tab: MarketTab) {
        MarketTabState.select(tab)
    }

    /**
     * 处理 Pager 手势完成后的标签同步。
     *
     * @param index Pager 当前页索引
     * @author Joker.X
     */
    fun onPageSettled(index: Int) {
        MarketTabState.select(
            if (index == MarketTab.RULE.ordinal) MarketTab.RULE else MarketTab.RECORD,
        )
    }

    /**
     * 切换排序方式。
     *
     * @param sort 目标排序方式
     */
    fun onSortSelected(sort: MarketSort) {
        _sort.value = sort
    }

    /**
     * 更新搜索关键词。
     *
     * 关键词由各子标签自行防抖后用于列表筛选。
     *
     * @param query 搜索框输入内容
     */
    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    private companion object {

        /** 市场分类字典类型键。 */
        const val DICT_MARKET_CATEGORY = "marketCategory"
    }
}
