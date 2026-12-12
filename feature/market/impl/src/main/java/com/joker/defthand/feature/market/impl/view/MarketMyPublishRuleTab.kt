package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.feature.market.impl.component.MarketPlanList
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import com.joker.defthand.feature.market.impl.viewmodel.MarketMyPublishRuleViewModel
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 我的发布-订阅方案标签路由入口。
 *
 * @param contentPadding 我的发布页 Scaffold 提供的内容边距
 * @param viewModel 订阅方案分页 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketMyPublishRuleTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: MarketMyPublishRuleViewModel = hiltViewModel(),
) {
    // 分页首屏状态、已加载方案与刷新/加载更多状态。
    val uiState by viewModel.uiState.collectAsState()
    val plans by viewModel.listData.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val hasMoreData by viewModel.hasMoreData.collectAsState()

    MarketMyPublishRuleTabScreen(
        uiState = uiState,
        plans = plans,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onRetry = viewModel::retryRequest,
    )
}

/**
 * 我的发布-订阅方案标签界面。
 *
 * @param uiState 分页首屏状态
 * @param plans 已加载的订阅方案
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param contentPadding 我的发布页 Scaffold 提供的内容边距
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @author Joker.X
 */
@Composable
fun MarketMyPublishRuleTabScreen(
    uiState: BaseNetWorkListUiState = BaseNetWorkListUiState.Loading,
    plans: List<MarketPlan> = emptyList(),
    isRefreshing: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMoreData: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    MarketPlanList(
        uiState = uiState,
        plans = plans,
        mode = MarketMode.RULE,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        // 我的发布需要展示审核状态与审核意见。
        showStatus = true,
        onRefresh = onRefresh,
        onLoadMore = onLoadMore,
        onRetry = onRetry,
        onPlanClick = { plan -> MarketNavigator.toDetail(MarketMode.RULE, plan.id) },
        emptyContent = {
            EmptyData(
                message = MarketRes.string.market_empty_my_publish,
                subtitle = MarketRes.string.market_empty_my_publish_summary,
            )
        },
    )
}

/**
 * 我的发布订阅方案标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketMyPublishRuleTabPreview() {
    AppTheme {
        MarketMyPublishRuleTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.myPlans,
        )
    }
}

/**
 * 我的发布订阅方案标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketMyPublishRuleTabPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketMyPublishRuleTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.myPlans,
        )
    }
}
