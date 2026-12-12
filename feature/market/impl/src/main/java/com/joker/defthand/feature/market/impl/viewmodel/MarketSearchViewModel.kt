package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.core.data.repository.DictRepository
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.repository.MarketSearchHistoryRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkPageMeta
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.feature.market.api.model.MarketSearchItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * 方案市场搜索 ViewModel。
 *
 * 搜索同时命中规则与录制方案，两类结果合并为一页参与分页；关键词为空时页面展示搜索历史
 * 与热门搜索，不发起列表请求。
 *
 * @param marketRepository 方案市场仓库
 * @param dictRepository 字典仓库
 * @param searchHistoryRepository 搜索历史仓库
 * @param favoriteToggler 方案收藏切换器
 * @author Joker.X
 */
@HiltViewModel
class MarketSearchViewModel @Inject constructor(
    private val marketRepository: MarketRepository,
    private val dictRepository: DictRepository,
    private val searchHistoryRepository: MarketSearchHistoryRepository,
    private val favoriteToggler: MarketFavoriteToggler,
) : BaseNetWorkListViewModel<MarketSearchItem>() {

    private val _query = MutableStateFlow("")

    /** 搜索框中的输入内容。 */
    val query: StateFlow<String> = _query.asStateFlow()

    private val _submittedKeyword = MutableStateFlow("")

    /** 已提交并生效的搜索关键词，为空表示尚未搜索。 */
    val submittedKeyword: StateFlow<String> = _submittedKeyword.asStateFlow()

    private val _history = MutableStateFlow<List<String>>(emptyList())

    /** 搜索历史，最近使用的关键词在最前。 */
    val history: StateFlow<List<String>> = _history.asStateFlow()

    private val _hotWords = MutableStateFlow<List<String>>(emptyList())

    /** 热门搜索词，取自服务端 marketSearch 字典。 */
    val hotWords: StateFlow<List<String>> = _hotWords.asStateFlow()

    /** 搜索列表每页条数。 */
    override val pageSize: Int get() = SEARCH_PAGE_SIZE

    /** 搜索列表首屏是否保留最短加载时间。 */
    override val enableMinLoadingTime: Boolean get() = true

    init {
        loadHistory()
        loadHotWords()
    }

    /**
     * 提交搜索。
     *
     * @param text 搜索关键词，去除首尾空白后为空时保持当前结果不变
     * @author Joker.X
     */
    fun onSearch(text: String = _query.value) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _query.value = trimmed
        submitKeyword(trimmed)
    }

    /**
     * 更新搜索框输入。
     *
     * 清空输入时回到搜索历史与热词，避免收起后仍渲染上一次的结果。
     *
     * @param text 输入内容
     * @author Joker.X
     */
    fun onQueryChange(text: String) {
        _query.value = text
        if (text.isBlank()) resetKeyword()
    }

    /**
     * 清空搜索历史。
     *
     * @author Joker.X
     */
    fun onClearHistory() {
        viewModelScope.launch {
            searchHistoryRepository.clearHistory()
            _history.value = emptyList()
        }
    }

    /**
     * 切换搜索结果中某个方案的收藏状态。
     *
     * @param item 搜索结果条目
     * @author Joker.X
     */
    fun onToggleFavorite(item: MarketSearchItem) {
        viewModelScope.launch {
            favoriteToggler.toggle(item.mode, item.plan) { favorited, favoriteCount ->
                _listData.value = _listData.value.map { current ->
                    if (current.plan.id == item.plan.id && current.mode == item.mode) {
                        current.copy(
                            plan = current.plan.copy(
                                favorited = favorited,
                                favoriteCount = favoriteCount,
                            ),
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<MarketSearchItem>>> =
        flow {
            // 关键词在请求时读取，保证翻页沿用提交搜索时的关键词。
            val keyword = _submittedKeyword.value
            val ruleResponse =
                marketRepository.rulePage(currentPage, pageSize, keyword = keyword).first()
            val recordResponse =
                marketRepository.recordPage(currentPage, pageSize, keyword = keyword).first()
            emit(mergeResults(ruleResponse, recordResponse))
        }

    /**
     * 记录关键词并重新读取第一页。
     *
     * @param keyword 搜索关键词
     * @author Joker.X
     */
    private fun submitKeyword(keyword: String) {
        _submittedKeyword.value = keyword
        viewModelScope.launch {
            _history.value = searchHistoryRepository.addKeyword(keyword)
        }
        retryRequest()
    }

    /**
     * 清空生效关键词并回到搜索发现态。
     *
     * @author Joker.X
     */
    private fun resetKeyword() {
        if (_submittedKeyword.value.isEmpty()) return
        _submittedKeyword.value = ""
        _listData.value = emptyList()
    }

    /**
     * 读取本地搜索历史。
     *
     * @author Joker.X
     */
    private fun loadHistory() {
        viewModelScope.launch {
            _history.value = searchHistoryRepository.getHistory()
        }
    }

    /**
     * 读取热门搜索词。
     *
     * 热词仅用于引导搜索，加载失败不影响关键词搜索。
     *
     * @author Joker.X
     */
    private fun loadHotWords() {
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = dictRepository.getDictItems(DICT_MARKET_SEARCH).asResult(),
            showToast = false,
            onData = { items ->
                _hotWords.value = items.map { it.text }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(HOT_WORD_LIMIT)
            },
        )
    }

    /**
     * 合并规则与录制两路搜索结果。
     *
     * 单一类型失败时仍展示另一类型的结果，两路都失败才向页面返回失败状态。
     *
     * @param ruleResponse 规则方案搜索结果
     * @param recordResponse 录制方案搜索结果
     * @return 合并后的搜索结果分页
     * @author Joker.X
     */
    private fun mergeResults(
        ruleResponse: NetworkResponse<NetworkPageData<MarketPlan>>,
        recordResponse: NetworkResponse<NetworkPageData<MarketPlan>>,
    ): NetworkResponse<NetworkPageData<MarketSearchItem>> {
        if (!ruleResponse.isSucceeded && !recordResponse.isSucceeded) {
            return NetworkResponse(
                data = null,
                code = ruleResponse.code,
                message = ruleResponse.message ?: recordResponse.message,
            )
        }
        val ruleItems = ruleResponse.data?.list.orEmpty()
            .map { plan -> MarketSearchItem(plan = plan, mode = MarketMode.RULE) }
        val recordItems = recordResponse.data?.list.orEmpty()
            .map { plan -> MarketSearchItem(plan = plan, mode = MarketMode.RECORD) }
        val total = (ruleResponse.data?.pagination?.total ?: 0) +
            (recordResponse.data?.pagination?.total ?: 0)
        return NetworkResponse(
            data = NetworkPageData(
                list = recordItems + ruleItems,
                pagination = NetworkPageMeta(
                    total = total,
                    size = pageSize,
                    page = currentPage,
                ),
            ),
        )
    }

    private companion object {

        /** 搜索列表每页条数。 */
        const val SEARCH_PAGE_SIZE = 10

        /** 热门搜索最多展示的条数。 */
        const val HOT_WORD_LIMIT = 8

        /** 热门搜索字典类型键。 */
        const val DICT_MARKET_SEARCH = "marketSearch"
    }
}
