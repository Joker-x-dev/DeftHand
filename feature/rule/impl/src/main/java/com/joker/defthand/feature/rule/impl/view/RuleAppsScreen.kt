package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.state.ToggleableState
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.model.entity.AppGroupOption
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.database.BaseDbListView
import com.joker.defthand.core.ui.component.icon.AppIcon
import com.joker.defthand.core.ui.component.icon.AppIconSize
import com.joker.defthand.core.ui.component.icon.rememberAppIconByPackage
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.appToolbarSearchItem
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.feature.rule.impl.base.AppListPermissionEffect
import com.joker.defthand.feature.rule.impl.component.AppFilterMenuButton
import com.joker.defthand.feature.rule.impl.component.AppSortMenuButton
import com.joker.defthand.feature.rule.api.preview.RuleAppPreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.feature.rule.impl.viewmodel.RuleAppsViewModel
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 应用列表页面路由入口
 *
 * 与 gkd 的应用页一致：列出全部已安装应用并展示规则规模，页面本身不提供规则开关，
 * 点击整行进入该应用跨订阅的规则组配置页。白名单编辑模式由顶栏切换。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleAppsRoute(
    viewModel: RuleAppsViewModel = hiltViewModel(),
) {
    // 应用列表被 ROM 或权限限制时引导授权，否则页面会因应用列表为空而整体失效。
    AppListPermissionEffect()

    // 列表加载状态，用于缺省页分支。
    val listState by viewModel.uiState.collectAsState()
    // 过滤排序后的应用行。
    val rows by viewModel.listData.collectAsState()
    // 搜索关键词。
    val query by viewModel.query.collectAsState()
    // 排序、分组与白名单筛选条件。
    val sortOption by viewModel.sortOption.collectAsState()
    val groupFlags by viewModel.groupFlags.collectAsState()
    val showWhiteListOnly by viewModel.showWhiteListOnly.collectAsState()
    // 白名单编辑模式。
    val editWhiteListMode by viewModel.editWhiteListMode.collectAsState()

    RuleAppsScreen(
        listState = listState,
        rows = rows,
        query = query,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        editWhiteListMode = editWhiteListMode,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        onGroupFlagsChange = viewModel::onGroupFlagsChange,
        onToggleWhiteListFilter = viewModel::onToggleWhiteListFilter,
        onToggleEditWhiteListMode = viewModel::onToggleEditWhiteListMode,
        onCloseEditWhiteListMode = viewModel::onCloseEditWhiteListMode,
        onOpenWhiteListEdit = viewModel::onOpenWhiteListEdit,
        onRetry = viewModel::retryRequest,
        onToggleWhiteList = viewModel::onToggleWhiteList,
        onOpenApp = viewModel::onOpenApp,
    )
}

/**
 * 应用列表页面骨架
 *
 * @param listState 列表加载状态
 * @param rows 过滤排序后的应用行
 * @param query 搜索关键词
 * @param sortOption 排序方式
 * @param groupFlags 分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param editWhiteListMode 是否处于白名单编辑模式
 * @param onQueryChange 搜索关键词变更回调
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteListFilter 白名单筛选切换回调
 * @param onToggleEditWhiteListMode 白名单编辑模式切换回调
 * @param onCloseEditWhiteListMode 退出白名单编辑模式回调
 * @param onOpenWhiteListEdit 白名单编辑页入口回调
 * @param onRetry 重试回调
 * @param onToggleWhiteList 应用白名单切换回调
 * @param onOpenApp 应用规则组配置页入口回调
 * @author Joker.X
 */
@Composable
fun RuleAppsScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    rows: List<RuleAppRow> = emptyList(),
    query: String = "",
    sortOption: AppSortOption = AppSortOption.ByAppName,
    groupFlags: Int = 3,
    showWhiteListOnly: Boolean = false,
    editWhiteListMode: Boolean = false,
    onQueryChange: (String) -> Unit = {},
    onSortChange: (AppSortOption) -> Unit = {},
    onGroupFlagsChange: (Int) -> Unit = {},
    onToggleWhiteListFilter: () -> Unit = {},
    onToggleEditWhiteListMode: () -> Unit = {},
    onCloseEditWhiteListMode: () -> Unit = {},
    onOpenWhiteListEdit: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleWhiteList: (String) -> Unit = {},
    onOpenApp: (String) -> Unit = {},
) {
    // 顶栏搜索状态：搜索框从顶栏搜索图标展开，标题与其余操作随展开淡出
    val searchState = rememberAppToolbarSearchState()
    AppScaffold(
        // 编辑模式下标题切换为「应用白名单」，与 gkd 一致
        titleText = if (editWhiteListMode) {
            stringResource(RuleRes.string.rule_white_list_title)
        } else {
            stringResource(RuleRes.string.rule_apps_title)
        },
        onBackClick = {
            // 编辑模式下返回键先退出编辑模式
            if (editWhiteListMode) onCloseEditWhiteListMode() else navigateBack()
        },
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
                onToggleWhiteList = onToggleWhiteListFilter,
                // 应用页只列已安装应用，与 gkd 一样不提供「未安装应用」分组
                groupOptions = AppGroupOption.normalObjects,
                modifier = Modifier.appToolbarSearchItem(searchState),
            )
            AppIconButton(
                onClick = onToggleEditWhiteListMode,
                modifier = Modifier.appToolbarSearchItem(searchState),
            ) {
                CommonIcon(
                    painter = if (editWhiteListMode) painterResource(CoreRes.drawable.ic_tabler_x) else painterResource(RuleRes.drawable.ic_tabler_ban),
                    contentDescription = stringResource(RuleRes.string.rule_white_list_edit_mode_toggle),
                )
            }
        },
        floatingActionButton = {
            // 编辑模式下提供进入白名单编辑页的入口，与 gkd 一致
            if (editWhiteListMode) {
                FloatingActionButton(onClick = onOpenWhiteListEdit) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                        contentDescription = stringResource(RuleRes.string.rule_white_list_edit),
                    )
                }
            }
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
                items(rows, key = { it.appId }) { row ->
                    RuleAppListItem(
                        row = row,
                        editWhiteListMode = editWhiteListMode,
                        onClick = {
                            if (editWhiteListMode) {
                                onToggleWhiteList(row.appId)
                            } else {
                                onOpenApp(row.appId)
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 应用列表条目
 *
 * 与 gkd 一致：图标、名称与规则规模统计；已加入白名单时行尾显示标记，
 * 编辑模式下标记替换为勾选框。整行点击在正常模式进入规则组配置页，编辑模式切换白名单。
 *
 * @param row 应用行数据
 * @param editWhiteListMode 是否处于白名单编辑模式
 * @param onClick 整行点击回调
 * @author Joker.X
 */
@Composable
private fun RuleAppListItem(
    row: RuleAppRow,
    editWhiteListMode: Boolean,
    onClick: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppBasicComponent(
            title = row.name,
            summary = appStatsText(row),
            startAction = {
                AppIcon(
                    name = row.name,
                    icon = rememberAppIconByPackage(row.appId),
                    size = AppIconSize.SMALL,
                )
            },
            containerTransform = !editWhiteListMode,
            onClick = onClick,
            endActions = {
                if (editWhiteListMode) {
                    Checkbox(
                        state = if (row.whitelisted) ToggleableState.On else ToggleableState.Off,
                        onClick = onClick,
                    )
                } else if (row.whitelisted) {
                    CommonIcon(
                        painter = painterResource(RuleRes.drawable.ic_tabler_ban),
                        contentDescription = stringResource(RuleRes.string.rule_white_list_member),
                    )
                }
            },
        )
    }
}

/**
 * 生成应用规则规模文案。
 *
 * 与 gkd 一致：全局规则组与应用规则组分别计数，两者都有时以「/」连接；
 * 都没有时回落显示包名。
 *
 * @param row 应用行数据
 * @return 规则规模文案
 * @author Joker.X
 */
@Composable
private fun appStatsText(row: RuleAppRow): String {
    val globalText = if (row.globalGroups > 0) {
        stringResource(RuleRes.string.rule_apps_stats_global, row.globalGroups)
    } else {
        ""
    }
    val appText = if (row.appGroups > 0) {
        stringResource(RuleRes.string.rule_apps_stats_app_groups, row.appGroups)
    } else {
        ""
    }
    return when {
        globalText.isNotEmpty() && appText.isNotEmpty() -> "$globalText/$appText"
        globalText.isNotEmpty() -> globalText
        appText.isNotEmpty() -> appText
        else -> row.appId
    }
}

/**
 * 应用列表页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleAppsPreview(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme {
        RuleAppsScreen(rows = rows)
    }
}

/**
 * 应用列表页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleAppsPreviewDark() {
    AppTheme(darkTheme = true) {
        RuleAppsScreen(listState = BaseDbListUiState.Empty)
    }
}
