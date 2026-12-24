package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.model.MarketSort
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.feature.market.impl.viewmodel.MarketRuleTabViewModel
import com.joker.defthand.feature.market.impl.component.MarketPlanList
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案市场-订阅方案标签路由入口。
 *
 * 排序与分类由市场页统一持有，标签只负责在它们变化时重新读取第一页。
 *
 * @param contentPadding 市场页 Scaffold 提供的内容边距
 * @param sort 当前排序方式
 * @param category 当前分类筛选，为空表示不限分类
 * @param keyword 搜索关键词，为空表示不按名称筛选
 * @param bottomInnerPadding 主页面底部导航栏占用高度
 * @param onOpenPlan 方案点击回调
 * @param viewModel 订阅方案标签 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketRuleTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    sort: MarketSort = MarketSort.LATEST,
    category: String? = null,
    keyword: String = "",
    bottomInnerPadding: Dp = 0.dp,
    onOpenPlan: (MarketMode, Long) -> Unit = { _, _ -> },
    viewModel: MarketRuleTabViewModel = hiltViewModel(),
) {
    // 排序或分类变化后重新从第一页读取。
    LaunchedEffect(sort, category) {
        viewModel.onSortChanged(sort)
        viewModel.onCategoryChanged(category)
    }
    // 关键词防抖后触发列表筛选，清空关键词时立即恢复完整列表。
    LaunchedEffect(keyword) {
        if (keyword.isNotBlank()) delay(300)
        viewModel.onKeywordChanged(keyword)
    }
    // 分页首屏状态、已加载方案与刷新/加载更多状态。
    val uiState by viewModel.uiState.collectAsState()
    val plans by viewModel.listData.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val hasMoreData by viewModel.hasMoreData.collectAsState()

    MarketRuleTabScreen(
        uiState = uiState,
        plans = plans,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        keyword = keyword,
        bottomInnerPadding = bottomInnerPadding,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onRetry = viewModel::retryRequest,
        onOpenPlan = onOpenPlan,
        onToggleFavorite = viewModel::onToggleFavorite,
    )
}

/**
 * 方案市场-订阅方案标签界面。
 *
 * @param uiState 分页首屏状态
 * @param plans 已加载的订阅方案
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param keyword 搜索关键词，为空表示展示全部方案
 * @param contentPadding 市场页 Scaffold 提供的内容边距
 * @param bottomInnerPadding 主页面底部导航栏占用高度
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @param onOpenPlan 方案点击回调
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
fun MarketRuleTabScreen(
    uiState: BaseNetWorkListUiState = BaseNetWorkListUiState.Loading,
    plans: List<MarketPlan> = emptyList(),
    isRefreshing: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMoreData: Boolean = false,
    keyword: String = "",
    contentPadding: PaddingValues = PaddingValues(),
    bottomInnerPadding: Dp = 0.dp,
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
    onOpenPlan: (MarketMode, Long) -> Unit = { _, _ -> },
    onToggleFavorite: (MarketPlan) -> Unit = {},
) {
    MarketPlanList(
        uiState = uiState,
        plans = plans,
        mode = MarketMode.RULE,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        // 列表容器首项自带一条 SpaceVerticalMedium，顶部不再叠加；底部保留同等间距。
        pagePadding = PaddingValues(bottom = SpaceVerticalMedium),
        // 顶部页签的底部安全区由底部导航栏承担，列表不再叠加。
        bottomSafeArea = false,
        onRefresh = onRefresh,
        onLoadMore = onLoadMore,
        onRetry = onRetry,
        onPlanClick = { plan -> onOpenPlan(MarketMode.RULE, plan.id) },
        onToggleFavorite = onToggleFavorite,
        emptyContent = {
            if (keyword.isNotBlank()) {
                EmptyData(
                    message = MarketRes.string.market_search_empty,
                    subtitle = MarketRes.string.market_search_empty_summary,
                )
            } else {
                EmptyData(
                    message = MarketRes.string.market_empty_plans,
                    subtitle = MarketRes.string.market_empty_plans_summary,
                )
            }
        },
    )
}

/**
 * 订阅方案标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketRuleTabPreview() {
    AppTheme {
        MarketRuleTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.plans,
        )
    }
}

/**
 * 订阅方案标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketRuleTabPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketRuleTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.plans,
        )
    }
}
