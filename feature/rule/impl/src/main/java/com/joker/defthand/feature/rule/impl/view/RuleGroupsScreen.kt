package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.feature.rule.api.preview.RuleSubsPreviewData
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.feature.rule.impl.component.AppFilterMenuButton
import com.joker.defthand.feature.rule.impl.component.AppSortMenuButton
import com.joker.defthand.feature.rule.api.model.RuleGroupRow
import com.joker.defthand.feature.rule.api.model.RuleGroupSection
import com.joker.defthand.feature.rule.impl.state.RuleGroupsUiState
import com.joker.defthand.feature.rule.impl.viewmodel.RuleGroupsViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组列表页面路由入口
 *
 * 承载三种进入方式：规则类别、应用、全局规则。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleGroupsRoute(
    navKey: RuleRoutes.RuleGroups,
    viewModel: RuleGroupsViewModel = hiltViewModel<
            RuleGroupsViewModel,
            RuleGroupsViewModel.Factory,
            >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
) {
    // 页面标题、说明与规则组分组，以及排序与搜索条件。
    val uiState by viewModel.uiState.collectAsState()
    // 列表缺省状态，用于加载中/空数据分支。
    val listState by viewModel.listState.collectAsState()
    // 搜索关键词。
    val query by viewModel.query.collectAsState()
    // 排序方式、应用分组标记与白名单筛选条件，与应用列表共用全局设置。
    val sortOption by viewModel.sortOption.collectAsState()
    val groupFlags by viewModel.groupFlags.collectAsState()
    val showWhiteListOnly by viewModel.showWhiteListOnly.collectAsState()

    RuleGroupsScreen(
        uiState = uiState,
        listState = listState,
        query = query,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        onGroupFlagsChange = viewModel::onGroupFlagsChange,
        onToggleWhiteList = viewModel::onToggleWhiteList,
        onRetry = viewModel::onRetry,
        onToggleGroup = viewModel::onToggleGroup,
        onOpenGroupDetail = viewModel::onOpenGroupDetail,
    )
}

/**
 * 规则组列表页面骨架
 *
 * 按类别进入时以应用为分组标题依次列出该类别下的规则组；按应用或全局进入时只有一个分组。
 *
 * @param uiState 页面状态
 * @param listState 列表缺省状态
 * @param query 搜索关键词
 * @param sortOption 排序方式
 * @param groupFlags 分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param onQueryChange 搜索关键词变更回调
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param onRetry 重试回调
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenGroupDetail 规则组详情入口回调
 * @author Joker.X
 */
@Composable
fun RuleGroupsScreen(
    uiState: RuleGroupsUiState = RuleGroupsUiState(),
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    query: String = "",
    sortOption: AppSortOption = AppSortOption.ByAppName,
    groupFlags: Int = 3,
    showWhiteListOnly: Boolean = false,
    onQueryChange: (String) -> Unit = {},
    onSortChange: (AppSortOption) -> Unit = {},
    onGroupFlagsChange: (Int) -> Unit = {},
    onToggleWhiteList: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleGroup: (RuleGroupRow, Boolean) -> Unit = { _, _ -> },
    onOpenGroupDetail: (RuleGroupRow) -> Unit = {},
) {
    // 顶栏搜索状态：搜索框从顶栏搜索图标展开，标题与其余操作随展开淡出
    val searchState = rememberAppToolbarSearchState()
    AppScaffold(
        titleText = uiState.title,
        subtitle = uiState.subtitle.orEmpty(),
        onBackClick = { navigateBack() },
        // 排序与筛选放在顶部栏右侧，与应用列表完全一致
        topBarActions = {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_search),
                contentDescription = stringResource(RuleRes.string.rule_search_group_hint),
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
        },
        toolbarSearchState = searchState,
        toolbarSearchBar = {
            AppToolbarSearchBar(
                state = searchState,
                query = query,
                onQueryChange = onQueryChange,
                searchHintResId = RuleRes.string.rule_search_group_hint,
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        // 缺省状态（加载中/空/错误）由数据库列表容器统一处理，空态保留规则组专属文案
        BaseDbListView(
            uiState = listState,
            onRetry = onRetry,
            customEmpty = {
                EmptyData(
                    message = RuleRes.string.rule_groups_empty,
                    subtitle = null,
                )
            },
        ) {
            RuleGroupsContent(
                contentPadding = paddingValues,
                uiState = uiState,
                onToggleGroup = onToggleGroup,
                onOpenGroupDetail = onOpenGroupDetail,
            )
        }
    }
}

/**
 * 规则组列表页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onToggleGroup 规则组启用切换回调
 * @param onOpenGroupDetail 规则组详情入口回调
 * @author Joker.X
 */
@Composable
private fun RuleGroupsContent(
    contentPadding: PaddingValues,
    uiState: RuleGroupsUiState,
    onToggleGroup: (RuleGroupRow, Boolean) -> Unit,
    onOpenGroupDetail: (RuleGroupRow) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        val sections = uiState.sections.filter { it.rows.isNotEmpty() }
        sections.forEach { section ->
            val hasHeading = section.title.isNotEmpty()
            val sectionKey = section.appId ?: "global"
            section.rows.forEachIndexed { index, row ->
                val card: @Composable () -> Unit = {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        RuleGroupItem(
                            row = row,
                            onToggle = { enable -> onToggleGroup(row, enable) },
                            onClick = { onOpenGroupDetail(row) },
                        )
                    }
                }
                // 每个规则组作为独立列表项，分组标题与首条规则组共用同一项，保留懒加载回收效果
                animatedPageItem(key = "group-row-$sectionKey-${row.groupKey}") {
                    AppColumn(
                        modifier = if (index == section.rows.lastIndex) {
                            Modifier.padding(bottom = SpaceVerticalXSmall)
                        } else {
                            Modifier
                        },
                    ) {
                        if (hasHeading && index == 0) {
                            AppPreferenceCategory(title = section.title)
                        }
                        card()
                    }
                }
            }
        }
    }
}

/**
 * 规则组条目
 *
 * 整行可点进入规则组详情，右侧开关控制启用状态。
 *
 * @param row 规则组数据
 * @param onToggle 启用状态切换回调
 * @param onClick 行点击回调
 * @author Joker.X
 */
@Composable
private fun RuleGroupItem(
    row: RuleGroupRow,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    // 左侧整行进入规则组详情，右侧开关独立控制启用状态，两者之间由竖分隔线隔开。
    AppSwitchWithDividerPreference(
        title = row.name,
        checked = row.checked,
        onCheckedChange = onToggle,
        containerTransform = true,
        onClick = onClick,
        summary = row.desc ?: stringResource(RuleRes.string.rule_subs_detail_group_rules, row.ruleCount),
    )
}

/**
 * 规则组列表页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleGroupsPreview() {
    AppTheme {
        RuleGroupsScreen(
            uiState = RuleGroupsUiState(
                title = "更新提示",
                subtitle = RuleSubsPreviewData.fullSubscription.name,
                sections = listOf(
                    RuleGroupSection(
                        appId = "com.example.app",
                        title = "示例应用",
                        rows = listOf(
                            RuleGroupRow(
                                appId = "com.example.app",
                                groupKey = 1,
                                name = "更新提示-关闭更新弹窗",
                                desc = "自动点击不更新",
                                ruleCount = 2,
                                checked = true,
                                global = false,
                            ),
                        ),
                    ),
                ),
            ),
        )
    }
}

/**
 * 规则组列表页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleGroupsPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleGroupsScreen(
            uiState = RuleGroupsUiState(
                title = "微信",
                subtitle = RuleSubsPreviewData.fullSubscription.name,
                sections = emptyList(),
            ),
        )
    }
}
