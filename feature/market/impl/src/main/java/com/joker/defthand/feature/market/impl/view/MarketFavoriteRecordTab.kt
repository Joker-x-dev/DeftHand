package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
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
import com.joker.defthand.feature.market.impl.viewmodel.MarketFavoriteRecordViewModel
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 我的收藏-录制方案标签路由入口。
 *
 * @param contentPadding 我的收藏页 Scaffold 提供的内容边距
 * @param viewModel 录制方案收藏分页 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketFavoriteRecordTabRoute(
    contentPadding: PaddingValues = PaddingValues(),
    viewModel: MarketFavoriteRecordViewModel = hiltViewModel(),
) {
    // 分页首屏状态、已加载方案与刷新/加载更多状态。
    val uiState by viewModel.uiState.collectAsState()
    val plans by viewModel.listData.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val hasMoreData by viewModel.hasMoreData.collectAsState()

    MarketFavoriteRecordTabScreen(
        uiState = uiState,
        plans = plans,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        onRefresh = viewModel::onRefresh,
        onLoadMore = viewModel::onLoadMore,
        onRetry = viewModel::retryRequest,
        onToggleFavorite = viewModel::onToggleFavorite,
    )
}

/**
 * 我的收藏-录制方案标签界面。
 *
 * @param uiState 分页首屏状态
 * @param plans 已加载的收藏方案
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param contentPadding 我的收藏页 Scaffold 提供的内容边距
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
fun MarketFavoriteRecordTabScreen(
    uiState: BaseNetWorkListUiState = BaseNetWorkListUiState.Loading,
    plans: List<MarketPlan> = emptyList(),
    isRefreshing: Boolean = false,
    isLoadingMore: Boolean = false,
    hasMoreData: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(),
    onRefresh: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleFavorite: (MarketPlan) -> Unit = {},
) {
    MarketPlanList(
        uiState = uiState,
        plans = plans,
        mode = MarketMode.RECORD,
        isRefreshing = isRefreshing,
        isLoadingMore = isLoadingMore,
        hasMoreData = hasMoreData,
        contentPadding = contentPadding,
        onRefresh = onRefresh,
        onLoadMore = onLoadMore,
        onRetry = onRetry,
        // 收藏页点击卡片进入当前标签对应类型的方案详情
        onPlanClick = { plan -> MarketNavigator.toDetail(MarketMode.RECORD, plan.id) },
        onToggleFavorite = onToggleFavorite,
        emptyContent = {
            EmptyData(
                message = MarketRes.string.market_fav_empty,
                subtitle = MarketRes.string.market_fav_empty_summary,
            )
        },
    )
}

/**
 * 我的收藏-录制方案标签浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketFavoriteRecordTabPreview() {
    AppTheme {
        MarketFavoriteRecordTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.plans,
        )
    }
}

/**
 * 我的收藏-录制方案标签深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketFavoriteRecordTabDarkPreview() {
    AppTheme(darkTheme = true) {
        MarketFavoriteRecordTabScreen(
            uiState = BaseNetWorkListUiState.Success,
            plans = MarketPreviewData.plans,
        )
    }
}
