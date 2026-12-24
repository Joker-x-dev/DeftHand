package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketSort
import com.joker.defthand.feature.market.api.navigation.MarketNavigator
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.AppToolbarSearchState
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.feature.market.impl.state.MarketTab
import com.joker.defthand.feature.market.impl.viewmodel.MarketHomeViewModel
import com.joker.defthand.feature.market.impl.component.MarketCategoryChips
import com.joker.defthand.core.ui.component.menu.AppMenuIcon
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppIconDropdownMenu
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**

 * 市场页面路由入口。
 *
 * 初始子标签由导航入参决定：规则模式进入默认选集规则，录制模式进入默认选录制。
 *
 * @param initialTab 初始子标签序号
 * @param bottomInnerPadding 主页面底部占用高度
 * @param viewModel 市场页 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketRoute(
    initialTab: Int = MarketTab.RECORD.ordinal,
    bottomInnerPadding: Dp = 0.dp,
    viewModel: MarketHomeViewModel = hiltViewModel(),
) {
    // 首次进入按导航入参初始化子标签，后续由 ViewModel 接管。
    LaunchedEffect(initialTab) {
        viewModel.onTabSelected(MarketTab.entries.getOrElse(initialTab) { MarketTab.RULE })
    }
    // 当前选中的市场子标签。
    val selectedTab by viewModel.selectedTab.collectAsState()
    // 当前排序方式，两个子标签共用。
    val sort by viewModel.sort.collectAsState()
    // 分类筛选项与当前选中项，两个子标签共用。
    val categories by viewModel.categories.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    // 搜索框中的输入内容，两个子标签共用。
    val searchQuery by viewModel.searchQuery.collectAsState()

    MarketScreen(
        initialTab = initialTab,
        selectedTab = selectedTab,
        sort = sort,
        categories = categories,
        selectedCategory = selectedCategory,
        bottomInnerPadding = bottomInnerPadding,
        onTabSelected = viewModel::onTabSelected,
        onPageSettled = viewModel::onPageSettled,
        onSortSelected = viewModel::onSortSelected,
        onCategorySelected = viewModel::onCategorySelected,
        // 页面跳转由 View 直接调用模块 Navigator，不经过 ViewModel 转发
        onOpenPlan = { mode, id -> MarketNavigator.toDetail(mode = mode, id = id) },
        searchQuery = searchQuery,
        onSearchQueryChange = viewModel::onSearchQueryChange,
    )
}

/**
 * 方案市场页面骨架。
 *
 * 顶部为大标题、副标题、右上角入口与「规则 / 录制」标签栏，成功内容为横向分页的两个方案列表；
 * 搜索通过顶部栏工具栏搜索框展开，展开期间列表按当前子标签展示按名称筛选后的结果。
 *
 * @param initialTab 首帧展示的子标签序号
 * @param selectedTab 当前选中的子标签
 * @param sort 当前排序方式
 * @param categories 分类筛选项
 * @param selectedCategory 当前分类筛选，为空表示不限分类
 * @param bottomInnerPadding 主页面底部导航栏占用高度
 * @param onTabSelected 标签栏点击回调
 * @param onPageSettled Pager 手势完成后的标签同步回调
 * @param onSortSelected 排序选择回调
 * @param onCategorySelected 分类选择回调
 * @param onOpenPlan 方案点击回调
 * @param searchQuery 搜索框输入内容
 * @param onSearchQueryChange 搜索框输入变更回调
 * @param searchState 工具栏搜索状态
 * @author Joker.X
 */
@Composable
fun MarketScreen(
    initialTab: Int = MarketTab.RULE.ordinal,
    selectedTab: MarketTab = MarketTab.RULE,
    sort: MarketSort = MarketSort.LATEST,
    categories: List<DictItem> = emptyList(),
    selectedCategory: String? = null,
    bottomInnerPadding: Dp = 0.dp,
    onTabSelected: (MarketTab) -> Unit = {},
    onPageSettled: (Int) -> Unit = {},
    onSortSelected: (MarketSort) -> Unit = {},
    onCategorySelected: (String?) -> Unit = {},
    onOpenPlan: (MarketMode, Long) -> Unit = { _, _ -> },
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    searchState: AppToolbarSearchState = rememberAppToolbarSearchState(),
) {
    // 标签顺序与 MarketTab 枚举一致：规则在前，录制在后。
    val tabs = MarketTab.entries.map { stringResource(it.titleResId) }
    // Pager 初始页取导航入参：ViewModel 状态由 Effect 异步写入，
    // 若直接依赖它会让首帧停在默认标签。
    val pagerState = rememberPagerState(
        initialPage = initialTab.coerceIn(0, tabs.lastIndex),
        pageCount = { tabs.size },
    )
    // 搜索框收起后清空关键词，恢复当前子标签的完整列表。
    LaunchedEffect(searchState.expanded) {
        if (!searchState.expanded) {
            onSearchQueryChange("")
        }
    }
    // 搜索展开时隐藏标签栏与分类筛选，收起后恢复。
    val topBarBottomContent: @Composable () -> Unit = {
        if (!searchState.expanded) {
            Column {
                AppSegmentButton(
                    items = tabs,
                    selectedIndex = pagerState.currentPage,
                    onSelectedIndexChange = { index ->
                        onTabSelected(MarketTab.entries.getOrElse(index) { MarketTab.RULE })
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpaceHorizontalMedium)
                        .padding(bottom = SpaceVerticalSmall),
                )
                MarketCategoryChips(
                    categories = categories,
                    selected = selectedCategory,
                    onSelected = onCategorySelected,
                    modifier = Modifier.padding(bottom = SpaceVerticalSmall),
                )
            }
        }
    }
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_title),
//        subtitle = stringResource(MarketRes.string.market_subtitle),
        // 方案市场是二级页面，左上角提供返回入口。
        showBackIcon = true,
        onBackClick = { navigateBack() },
        topBarActions = {
            MarketTopActions(
                sort = sort,
                searchState = searchState,
                onSortSelected = onSortSelected,
            )
        },
        // 标签栏与分类筛选作为顶部栏底部内容，随大标题一起折叠并在滚动时吸顶。
        topBarBottomContent = topBarBottomContent,
        toolbarSearchState = searchState,
        toolbarSearchBar = {
            AppToolbarSearchBar(
                state = searchState,
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                searchHintResId = MarketRes.string.market_search_hint,
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        MarketContent(
            contentPadding = paddingValues,
            selectedTab = selectedTab,
            sort = sort,
            selectedCategory = selectedCategory,
            keyword = searchQuery,
            bottomInnerPadding = bottomInnerPadding,
            pagerState = pagerState,
            onPageSettled = onPageSettled,
            onOpenPlan = onOpenPlan,
        )
    }
}

/**
 * 方案市场右上角入口。
 *
 * 依次为搜索与排序；排序以图标菜单展示并标出当前选项。
 *
 * @param sort 当前排序方式
 * @param searchState 工具栏搜索状态
 * @param onSortSelected 排序选择回调
 * @author Joker.X
 */
@Composable
private fun MarketTopActions(
    sort: MarketSort,
    searchState: AppToolbarSearchState,
    onSortSelected: (MarketSort) -> Unit,
) {
    AppIconButton(
        painter = painterResource(CoreRes.drawable.ic_tabler_search),
        contentDescription = stringResource(MarketRes.string.market_action_search),
        onClick = { searchState.expand() },
        modifier = Modifier.appToolbarSearchEntry(searchState),
    )
    val entry = AppDropdownGroup(
        items = listOf(
            AppDropdownItem(
                text = stringResource(MarketRes.string.market_sort_latest),
                selected = sort == MarketSort.LATEST,
                icon = { iconModifier ->
                    AppMenuIcon(CoreRes.drawable.ic_tabler_clock, iconModifier, sort == MarketSort.LATEST)
                },
                onClick = { onSortSelected(MarketSort.LATEST) },
            ),
            AppDropdownItem(
                text = stringResource(MarketRes.string.market_sort_hot),
                selected = sort == MarketSort.HOT,
                icon = { iconModifier ->
                    AppMenuIcon(CoreRes.drawable.ic_tabler_flame, iconModifier, sort == MarketSort.HOT)
                },
                onClick = { onSortSelected(MarketSort.HOT) },
            ),
            AppDropdownItem(
                text = stringResource(MarketRes.string.market_sort_download),
                selected = sort == MarketSort.DOWNLOAD,
                icon = { iconModifier ->
                    AppMenuIcon(CoreRes.drawable.ic_tabler_download, iconModifier, sort == MarketSort.DOWNLOAD)
                },
                onClick = { onSortSelected(MarketSort.DOWNLOAD) },
            ),
        ),
    )
    AppIconDropdownMenu(
        group = entry,
        modifier = Modifier.appToolbarSearchItem(searchState),
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_arrows_sort),
            contentDescription = stringResource(MarketRes.string.market_action_sort),
        )
    }
}

/**
 * 方案市场成功内容。
 *
 * @param contentPadding 页面安全区边距
 * @param selectedTab 当前选中的子标签
 * @param sort 当前排序方式
 * @param selectedCategory 当前分类筛选
 * @param keyword 搜索关键词，为空表示不按名称筛选
 * @param bottomInnerPadding 主页面底部导航栏占用高度
 * @param pagerState 标签页 Pager 状态
 * @param onPageSettled Pager 手势完成后的标签同步回调
 * @param onOpenPlan 方案点击回调
 * @author Joker.X
 */
@Composable
private fun MarketContent(
    contentPadding: PaddingValues,
    selectedTab: MarketTab,
    sort: MarketSort,
    selectedCategory: String?,
    keyword: String,
    bottomInnerPadding: Dp,
    pagerState: PagerState,
    onPageSettled: (Int) -> Unit,
    onOpenPlan: (MarketMode, Long) -> Unit,
) {
    // 目标标签变化驱动 Pager 动画。
    LaunchedEffect(selectedTab) {
        pagerState.animateScrollToPage(selectedTab.ordinal)
    }
    // Pager 稳定页回写 ViewModel，规避动画中间页抖动。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onPageSettled(it) }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        if (MarketTab.entries.getOrElse(page) { MarketTab.RULE } == MarketTab.RULE) {
            MarketRuleTabRoute(
                contentPadding = contentPadding,
                sort = sort,
                category = selectedCategory,
                keyword = keyword,
                bottomInnerPadding = bottomInnerPadding,
                onOpenPlan = onOpenPlan,
            )
        } else {
            MarketRecordTabRoute(
                contentPadding = contentPadding,
                sort = sort,
                category = selectedCategory,
                keyword = keyword,
                bottomInnerPadding = bottomInnerPadding,
                onOpenPlan = onOpenPlan,
            )
        }
    }
}

/**
 * 方案市场浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun MarketPreview() {
    AppTheme {
        MarketScreen(selectedTab = MarketTab.RECORD)
    }
}

/**
 * 方案市场深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun MarketPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketScreen(selectedTab = MarketTab.RULE)
    }
}

/**
 * 搜索发现态浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun MarketSearchPreview() {
    AppTheme {
        MarketScreen(
            searchState = rememberAppToolbarSearchState(initiallyExpanded = true),
            searchQuery = "签到",
        )
    }
}

/**
 * 搜索结果态深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun MarketSearchPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketScreen(
            searchState = rememberAppToolbarSearchState(initiallyExpanded = true),
            searchQuery = "签到",
        )
    }
}
