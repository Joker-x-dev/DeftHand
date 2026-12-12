package com.joker.defthand.feature.system.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.system.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.data.preview.TabIndexPreviewParameterProvider
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.feature.system.impl.viewmodel.PrivilegeServiceViewModel
import kotlinx.coroutines.launch
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 开启高级权限页路由入口。
 *
 * 页面只组装「无线调试 / 电脑 ADB / Root」三个子标签，标签下标与切换由
 * [PrivilegeServiceViewModel] 承载；子标签状态分别由对应的子标签 ViewModel 托管。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun PrivilegeServiceRoute(
    viewModel: PrivilegeServiceViewModel = hiltViewModel(),
) {
    // 当前选中的子标签索引。
    val selectedTab by viewModel.currentTab.collectAsState()
    PrivilegeServiceScreen(
        selectedTab = selectedTab,
        onTabSelected = viewModel::onTabSelected,
        onPageSettled = viewModel::onPageSettled,
    )
}

/**
 * 开启高级权限页骨架。
 *
 * 顶部为大标题与「无线调试 / 电脑 ADB / Root」标签栏，成功内容为横向分页的三个子标签。
 *
 * @param selectedTab ViewModel 当前子标签索引
 * @param onTabSelected 标签栏点击回调
 * @param onPageSettled Pager 手势完成后的标签同步回调
 * @author Joker.X
 */
@Composable
fun PrivilegeServiceScreen(
    selectedTab: Int = 0,
    onTabSelected: (Int) -> Unit = {},
    onPageSettled: (Int) -> Unit = {},
) {
    val tabs = listOf(
        stringResource(SystemRes.string.privilege_tab_wireless),
        stringResource(SystemRes.string.privilege_tab_adb),
        stringResource(SystemRes.string.privilege_tab_root),
    )
    // Pager 状态由骨架持有，供标签栏与内容共用。
    val pagerState = rememberPagerState(
        initialPage = selectedTab.coerceIn(0, tabs.lastIndex),
        pageCount = { tabs.size },
    )
    val scope = rememberCoroutineScope()
    AppScaffold(
        titleText = stringResource(SystemRes.string.privilege_page_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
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
    ) { paddingValues ->
        PrivilegeServiceContent(
            contentPadding = paddingValues,
            pagerState = pagerState,
            selectedTab = selectedTab,
            onPageSettled = onPageSettled,
        )
    }
}

/**
 * 开启高级权限页成功内容。
 *
 * @param contentPadding 页面安全区边距
 * @param pagerState 标签页 Pager 状态
 * @param selectedTab ViewModel 当前子标签索引
 * @param onPageSettled Pager 手势完成后的标签同步回调
 * @author Joker.X
 */
@Composable
private fun PrivilegeServiceContent(
    contentPadding: PaddingValues,
    pagerState: PagerState,
    selectedTab: Int,
    onPageSettled: (Int) -> Unit,
) {
    // ViewModel 目标页变化驱动 Pager 动画。
    LaunchedEffect(selectedTab) {
        pagerState.animateScrollToPage(selectedTab)
    }
    // Pager 稳定页回写 ViewModel；用 settledPage 规避动画中间页抖动。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onPageSettled(it) }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        when (page) {
            0 -> PrivilegeWirelessTabRoute(contentPadding = contentPadding)
            1 -> PrivilegeAdbTabRoute(contentPadding = contentPadding)
            else -> PrivilegeRootTabRoute(contentPadding = contentPadding)
        }
    }
}

/**
 * 开启高级权限页浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun PrivilegeServicePreview(
    // 标签下标覆盖两个标签页，避免只预览到第一个标签。
    @PreviewParameter(TabIndexPreviewParameterProvider::class) selectedTab: Int,
) {
    AppTheme {
        PrivilegeServiceScreen(selectedTab = selectedTab)
    }
}

/**
 * 开启高级权限页深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun PrivilegeServicePreviewDark(
    // 标签下标覆盖两个标签页，避免只预览到第一个标签。
    @PreviewParameter(TabIndexPreviewParameterProvider::class) selectedTab: Int,
) {
    AppTheme(darkTheme = true) {
        PrivilegeServiceScreen(selectedTab = selectedTab)
    }
}
