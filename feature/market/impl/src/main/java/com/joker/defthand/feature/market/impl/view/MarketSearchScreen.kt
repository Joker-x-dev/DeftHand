package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.network.BaseNetWorkListView
import com.joker.defthand.core.ui.component.refresh.RefreshLayout
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.search.AppSearchBar
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.market.impl.component.MarketPlanCard
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import com.joker.defthand.feature.market.api.model.MarketSearchItem
import com.joker.defthand.feature.market.impl.viewmodel.MarketSearchViewModel
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案市场搜索页面路由入口。
 *
 * @param viewModel 搜索页 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketSearchRoute(
    viewModel: MarketSearchViewModel = hiltViewModel(),
) {
    // 搜索框中的输入内容。
    val query by viewModel.query.collectAsState()
    // 已提交并生效的搜索关键词，为空时页面展示搜索历史与热词。
    val keyword by viewModel.submittedKeyword.collectAsState()
    // 本地搜索历史。
    val history by viewModel.history.collectAsState()
    // 服务端下发的热门搜索词。
    val hotWords by viewModel.hotWords.collectAsState()
    // 搜索结果分页首屏状态、已加载结果与刷新/加载更多状态。
    val uiState by viewModel.uiState.collectAsState()
    val results by viewModel.listData.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val hasMoreData by viewModel.hasMoreData.collectAsState()

    MarketSearchScreen(
        query = query,
        keyword = keyword,
        history = history,
        hotWords = hotWords,
        uiState = uiState,
        results = results,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        onQueryChange = viewModel::onQueryChange,
        onSearch = viewModel::onSearch,
        onKeywordClick = viewModel::onSearch,
        onClearHistory = viewModel::onClearHistory,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onRetry = viewModel::retryRequest,
        // 搜索结果同时包含规则与录制方案，跳转与卡片渲染都以条目携带的类型为准
        onOpenPlan = { item -> MarketNavigator.toDetail(mode = item.mode, id = item.plan.id) },
        onToggleFavorite = viewModel::onToggleFavorite,
    )
}

/**
 * 方案市场搜索页面骨架。
 *
 * 顶部为搜索栏，成功内容按关键词分为两种形态：尚未搜索时展示搜索历史与热门搜索，
 * 提交关键词后展示合并了规则与录制方案的结果列表。
 *
 * @param query 搜索框输入内容
 * @param keyword 已提交并生效的搜索关键词
 * @param history 搜索历史
 * @param hotWords 热门搜索词
 * @param uiState 搜索结果分页首屏状态
 * @param results 搜索结果
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param onQueryChange 搜索框输入变更回调
 * @param onSearch 提交搜索回调
 * @param onKeywordClick 历史或热词点击回调
 * @param onClearHistory 清空搜索历史回调
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @param onOpenPlan 方案点击回调
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
fun MarketSearchScreen(
    query: String = "",
    keyword: String = "",
    history: List<String> = emptyList(),
    hotWords: List<String> = emptyList(),
    uiState: BaseNetWorkListUiState = BaseNetWorkListUiState.Loading,
    results: List<MarketSearchItem> = emptyList(),
    isRefreshing: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMoreData: Boolean = false,
    onQueryChange: (String) -> Unit = {},
    onSearch: (String) -> Unit = {},
    onKeywordClick: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
    onOpenPlan: (MarketSearchItem) -> Unit = {},
    onToggleFavorite: (MarketSearchItem) -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_search_title),
        onBackClick = { navigateBack() },
        // 搜索栏作为顶部栏底部内容，任何缺省状态都不会让它消失，滚动时随大标题折叠并吸顶
        topBarBottomContent = {
            AppSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                searchHintResId = MarketRes.string.market_search_hint,
                onSearch = onSearch,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpaceHorizontalMedium)
                    .padding(bottom = SpaceVerticalSmall),
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        if (keyword.isBlank()) {
            MarketSearchDiscoveryContent(
                contentPadding = paddingValues,
                history = history,
                hotWords = hotWords,
                onKeywordClick = onKeywordClick,
                onClearHistory = onClearHistory,
            )
        } else {
            MarketSearchResultContent(
                contentPadding = paddingValues,
                uiState = uiState,
                results = results,
                isRefreshing = isRefreshing,
                isLoadingMore = isLoadingMore,
                hasMoreData = hasMoreData,
                onRefresh = onRefresh,
                onLoadMore = onLoadMore,
                onRetry = onRetry,
                onOpenPlan = onOpenPlan,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

/**
 * 搜索发现内容。
 *
 * 展示搜索历史与热门搜索，两组关键词都被点击后直接发起搜索。
 *
 * @param contentPadding 页面安全区边距
 * @param history 搜索历史
 * @param hotWords 热门搜索词
 * @param onKeywordClick 关键词点击回调
 * @param onClearHistory 清空搜索历史回调
 * @author Joker.X
 */
@Composable
private fun MarketSearchDiscoveryContent(
    contentPadding: PaddingValues,
    history: List<String>,
    hotWords: List<String>,
    onKeywordClick: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (history.isNotEmpty()) {
            item(key = "market-search-history-heading") {
                SectionHeading(
                    titleResId = MarketRes.string.market_search_history,
                    // 页面首项不叠加区块间距。
                    topSpacing = 0.dp,
                    actionResId = MarketRes.string.market_search_history_clear,
                    onActionClick = onClearHistory,
                )
            }
            item(key = "market-search-history") {
                MarketSearchKeywordFlow(keywords = history, onKeywordClick = onKeywordClick)
            }
        }
        if (hotWords.isNotEmpty()) {
            item(key = "market-search-hot-heading") {
                SectionHeading(
                    titleResId = MarketRes.string.market_search_hot,
                    // 没有历史区块时热词标题成为页面首项。
                    topSpacing = if (history.isEmpty()) 0.dp else SpaceVerticalMedium,
                )
            }
            item(key = "market-search-hot") {
                MarketSearchKeywordFlow(keywords = hotWords, onKeywordClick = onKeywordClick)
            }
        }
    }
}

/**
 * 搜索关键词标签组。
 *
 * 关键词按内容宽度排列，超出屏幕宽度时自动换行。
 *
 * @param keywords 关键词列表
 * @param onKeywordClick 关键词点击回调
 * @author Joker.X
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketSearchKeywordFlow(
    keywords: List<String>,
    onKeywordClick: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        keywords.forEach { keyword ->
            AppText(
                text = keyword,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(ShapeSmall)
                    .background(AppColors.surfaceContainerHigh)
                    .clickable { onKeywordClick(keyword) }
                    .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
            )
        }
    }
}

/**
 * 搜索结果内容。
 *
 * 结果列表复用市场方案卡片，加载中、空结果与失败状态由网络列表容器统一承载。
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 搜索结果分页首屏状态
 * @param results 搜索结果
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @param onOpenPlan 方案点击回调
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
private fun MarketSearchResultContent(
    contentPadding: PaddingValues,
    uiState: BaseNetWorkListUiState,
    results: List<MarketSearchItem>,
    isRefreshing: Boolean,
    isLoadingMore: Boolean,
    hasMoreData: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenPlan: (MarketSearchItem) -> Unit,
    onToggleFavorite: (MarketSearchItem) -> Unit,
) {
    BaseNetWorkListView(
        uiState = uiState,
        onRetry = onRetry,
        customEmpty = {
            EmptyData(
                message = MarketRes.string.market_search_empty,
                subtitle = MarketRes.string.market_search_empty_summary,
            )
        },
    ) {
        RefreshLayout(
            list = results,
            isRefreshing = isRefreshing,
            isLoadingMore = isLoadingMore,
            hasMoreData = hasMoreData,
            contentPadding = contentPadding,
            pagePadding = PaddingValues(bottom = SpaceVerticalMedium),
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
        ) {
            // 规则与录制方案可能使用相同 ID，列表键需要同时包含方案类型
            items(items = results, key = { item -> "${item.mode.value}-${item.plan.id}" }) { item ->
                MarketPlanCard(
                    plan = item.plan,
                    mode = item.mode,
                    onClick = { onOpenPlan(item) },
                    onFavoriteClick = { onToggleFavorite(item) },
                )
            }
        }
    }
}

/**
 * 搜索发现态浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketSearchPreview() {
    AppTheme {
        MarketSearchScreen(
            history = listOf("每日签到", "开屏广告", "自动跳过"),
            hotWords = listOf("签到", "免广告", "弹窗清理", "自动点击"),
        )
    }
}

/**
 * 搜索结果态深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketSearchPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketSearchScreen(
            query = "签到",
            keyword = "签到",
            uiState = BaseNetWorkListUiState.Success,
            results = MarketPreviewData.plans.mapIndexed { index, plan ->
                MarketSearchItem(
                    plan = plan,
                    mode = if (index % 2 == 0) MarketMode.RULE else MarketMode.RECORD,
                )
            },
        )
    }
}
