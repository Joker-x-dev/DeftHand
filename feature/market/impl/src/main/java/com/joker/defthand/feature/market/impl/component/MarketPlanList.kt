package com.joker.defthand.feature.market.impl.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.base.state.BaseNetWorkListUiState
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.network.BaseNetWorkListView
import com.joker.defthand.core.ui.component.refresh.RefreshLayout

/**
 * 方案列表。
 *
 * 市场列表与我的发布列表共用本组件：统一承载分页状态、下拉刷新、加载更多与卡片排版，
 * 页面只需要提供当前页数据与回调。
 *
 * @param uiState 分页首屏状态
 * @param plans 已加载的方案
 * @param mode 方案类型
 * @param isRefreshing 是否正在下拉刷新
 * @param isLoadingMore 是否正在加载更多
 * @param hasMoreData 是否还有更多数据
 * @param contentPadding 页面 Scaffold 提供的安全区边距
 * @param pagePadding 列表统一内边距，水平方向由页面列表容器补足
 * @param onRefresh 下拉刷新回调
 * @param onLoadMore 加载更多回调
 * @param onRetry 重试回调
 * @param onPlanClick 方案点击回调
 * @param onToggleFavorite 收藏切换回调，为空时卡片心形只展示收藏状态
 * @param modifier 修饰符
 * @param showStatus 是否展示审核状态，我的发布使用
 * @param bottomSafeArea 是否在列表底部追加系统安全区高度，顶级页签页面传 false
 * @param emptyContent 空数据内容
 * @author Joker.X
 */
@Composable
fun MarketPlanList(
    uiState: BaseNetWorkListUiState,
    plans: List<MarketPlan>,
    mode: MarketMode,
    isRefreshing: Boolean,
    isLoadingMore: Boolean,
    hasMoreData: Boolean,
    contentPadding: PaddingValues,
    pagePadding: PaddingValues = PaddingValues(vertical = SpaceVerticalMedium),
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onPlanClick: (MarketPlan) -> Unit,
    onToggleFavorite: ((MarketPlan) -> Unit)? = null,
    modifier: Modifier = Modifier,
    showStatus: Boolean = false,
    bottomSafeArea: Boolean = true,
    emptyContent: @Composable () -> Unit = { EmptyData(onRetryClick = onRetry) },
) {
    BaseNetWorkListView(
        uiState = uiState,
        modifier = modifier,
        onRetry = onRetry,
        customEmpty = emptyContent,
    ) {
        RefreshLayout(
            list = plans,
            isRefreshing = isRefreshing,
            isLoadingMore = isLoadingMore,
            hasMoreData = hasMoreData,
            contentPadding = contentPadding,
            pagePadding = pagePadding,
            bottomSafeArea = bottomSafeArea,
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
        ) {
            items(items = plans, key = { it.id }) { plan ->
                MarketPlanCard(
                    modifier = Modifier.animateItem(),
                    plan = plan,
                    mode = mode,
                    showStatus = showStatus,
                    onClick = { onPlanClick(plan) },
                    onFavoriteClick = onToggleFavorite?.let { toggle -> { toggle(plan) } },
                )
            }
        }
    }
}
