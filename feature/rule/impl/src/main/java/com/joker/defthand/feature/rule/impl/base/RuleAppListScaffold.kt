package com.joker.defthand.feature.rule.impl.base

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.feature.rule.impl.component.AppFilterMenuButton
import com.joker.defthand.feature.rule.impl.component.AppSortMenuButton
import com.joker.defthand.feature.rule.impl.component.RuleAppCard
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 规则模块统一的应用列表页面骨架
 *
 * 规则模块多个应用列表页共用同一套页面结构：统一的搜索栏、排序与筛选入口、应用行卡片与缺省状态。
 * 搜索栏与列表项一样由 `MiuixPageLazyColumn` 承载、并接收 Scaffold 的 `PaddingValues` 作为滚动
 * 内边距，使内容可以滚动到顶部栏下方，从而触发大标题折叠与顶部栏模糊效果。
 *
 * @param title 顶部栏标题
 * @param listState 列表加载状态
 * @param rows 过滤排序后的应用行
 * @param query 搜索关键词
 * @param onQueryChange 搜索关键词变更回调
 * @param sortOption 排序方式
 * @param groupFlags 分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param onRetry 重试回调
 * @param onToggle 应用开关切换回调
 * @param subtitle 顶部栏副标题
 * @param enabled 是否允许切换开关
 * @param onOpenApp 整行点击回调，为空时整行不可点
 * @param topBarActions 顶部栏额外动作，追加在排序与筛选之后
 * @param header 搜索栏下方的页面级说明内容
 * @author Joker.X
 */
@Composable
fun RuleAppListScaffold(
    title: String,
    listState: BaseDbListUiState,
    rows: List<RuleAppRow>,
    query: String,
    onQueryChange: (String) -> Unit,
    sortOption: AppSortOption,
    groupFlags: Int,
    showWhiteListOnly: Boolean,
    onSortChange: (AppSortOption) -> Unit,
    onGroupFlagsChange: (Int) -> Unit,
    onToggleWhiteList: () -> Unit,
    onRetry: () -> Unit,
    onToggle: (RuleAppRow, Boolean) -> Unit,
    subtitle: String = "",
    enabled: Boolean = true,
    onOpenApp: ((RuleAppRow) -> Unit)? = null,
    topBarActions: @Composable RowScope.() -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    // 顶栏搜索状态：搜索框从顶栏搜索图标展开，标题与其余操作随展开淡出
    val searchState = rememberAppToolbarSearchState()
    AppScaffold(
        titleText = title,
        subtitle = subtitle,
        onBackClick = { navigateBack() },
        // 排序与筛选对规则模块所有应用列表一致，额外动作追加在其后
        topBarActions = {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_search),
                contentDescription = stringResource(RuleRes.string.rule_search_app_hint),
                onClick = { searchState.expand() },
                modifier = Modifier.appToolbarSearchEntry(searchState),
            )
            AppSortMenuButton(
                sort = sortOption,
                onSort = onSortChange,
                modifier = Modifier.appToolbarSearchItem(searchState),
            )
            AppFilterMenuButton(
                groupFlags = groupFlags,
                showWhiteListOnly = showWhiteListOnly,
                onGroupFlags = onGroupFlagsChange,
                onToggleWhiteList = onToggleWhiteList,
                modifier = Modifier.appToolbarSearchItem(searchState),
            )
            topBarActions()
        },
        toolbarSearchState = searchState,
        toolbarSearchBar = {
            AppToolbarSearchBar(
                state = searchState,
                query = query,
                onQueryChange = onQueryChange,
                searchHintResId = RuleRes.string.rule_search_app_hint,
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理，成功分支交给列表
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
        ) {
            MiuixPageLazyColumn(
                // Scaffold 的内边距交给列表作为滚动内边距，内容可滚动到顶部栏下方
                contentPadding = paddingValues,
            ) {
                header?.let { content ->
                    item(key = "app-list-header") { content() }
                }
                items(rows, key = { it.appId }) { row ->
                    RuleAppCard(
                        row = row,
                        enabled = enabled,
                        onToggle = { enable -> onToggle(row, enable) },
                        onClick = onOpenApp?.let { open -> { open(row) } },
                    )
                }
            }
        }
    }
}
