package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.PaddingValues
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
 * 我的发布页面路由入口。
 *
 * @author Joker.X
 */
@Composable
fun MarketMyPublishRoute() {
    MarketMyPublishScreen(onBack = { navigateBack() })
}

/**
 * 我的发布页面骨架。
 *
 * 顶部为「录制 / 订阅」标签栏，两个标签各自分页读取本人发布的方案，
 * 卡片额外展示审核状态与审核意见。
 *
 * @param onBack 返回回调
 * @author Joker.X
 */
@Composable
fun MarketMyPublishScreen(
    onBack: () -> Unit = {},
) {
    val tabs = listOf(
        stringResource(MarketRes.string.market_tab_record),
        stringResource(MarketRes.string.market_tab_rule),
    )
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_my_publish_title),
        subtitle = stringResource(MarketRes.string.market_my_publish_subtitle),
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
            if (page == MyPublishTab.RULE.ordinal) {
                MarketMyPublishRuleTabRoute(contentPadding = paddingValues)
            } else {
                MarketMyPublishRecordTabRoute(contentPadding = paddingValues)
            }
        }
    }
}

/**
 * 我的发布子标签。
 *
 * 录制标签在前，与市场页标签顺序保持一致。
 *
 * @author Joker.X
 */
private enum class MyPublishTab {
    /** 录制方案标签。 */
    RECORD,

    /** 订阅方案标签。 */
    RULE,
}

/**
 * 我的发布浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketMyPublishPreview() {
    AppTheme {
        MarketMyPublishScreen()
    }
}

/**
 * 我的发布深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketMyPublishPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketMyPublishScreen()
    }
}
