package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import kotlinx.coroutines.launch
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 我的收藏页面路由入口。
 *
 * @author Joker.X
 */
@Composable
fun MarketFavoriteRoute() {
    MarketFavoriteScreen(onBack = { navigateBack() })
}

/**
 * 我的收藏页面骨架。
 *
 * 顶部为「录制 / 订阅」标签栏，外层使用横向分页承载两个标签，
 * 每个标签是独立页面（各自持有分页状态、刷新与收藏切换），支持左右滑动切换。
 *
 * @param onBack 返回回调
 * @author Joker.X
 */
@Composable
fun MarketFavoriteScreen(
    onBack: () -> Unit = {},
) {
    val tabs = listOf(
        stringResource(MarketRes.string.market_tab_record),
        stringResource(MarketRes.string.market_tab_rule),
    )
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_fav_title),
        subtitle = stringResource(MarketRes.string.market_fav_subtitle),
        onBackClick = onBack,
        // 标签栏作为顶部栏底部内容，随大标题一起折叠并在滚动时吸顶。
        topBarBottomContent = {
            AppSegmentButton(
                items = tabs,
                selectedIndex = pagerState.currentPage,
                onSelectedIndexChange = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpaceHorizontalMedium)
                    .padding(bottom = SpaceVerticalSmall),
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == FavoriteTab.RULE.ordinal) {
                MarketFavoriteRuleTabRoute(contentPadding = paddingValues)
            } else {
                MarketFavoriteRecordTabRoute(contentPadding = paddingValues)
            }
        }
    }
}

/**
 * 我的收藏子标签。
 *
 * 录制标签在前，与市场页标签顺序保持一致。
 *
 * @author Joker.X
 */
private enum class FavoriteTab {
    /** 录制方案标签。 */
    RECORD,

    /** 订阅方案标签。 */
    RULE,
}

/**
 * 我的收藏浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketFavoritePreview() {
    AppTheme {
        MarketFavoriteScreen()
    }
}

/**
 * 我的收藏深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketFavoritePreviewDark() {
    AppTheme(darkTheme = true) {
        MarketFavoriteScreen()
    }
}
