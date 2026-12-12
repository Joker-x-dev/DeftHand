package com.joker.defthand.feature.rule.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.impl.base.AppListPermissionEffect
import com.joker.defthand.feature.rule.impl.base.RuleAppListScaffold
import com.joker.defthand.feature.rule.impl.component.SubsPanelHint
import com.joker.defthand.feature.rule.api.preview.RuleAppPreviewParameterProvider
import com.joker.defthand.feature.rule.api.model.RuleAppRow
import com.joker.defthand.feature.rule.impl.viewmodel.RuleBlockA11yAppsViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 屏蔽无障碍页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleBlockA11yAppsRoute(
    viewModel: RuleBlockA11yAppsViewModel = hiltViewModel(),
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
    // 已屏蔽无障碍的应用数量与跟随状态。
    val blockedCount by viewModel.blockedCount.collectAsState()
    val followMatch by viewModel.followMatch.collectAsState()

    RuleBlockA11yAppsScreen(
        listState = listState,
        rows = rows,
        query = query,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        blockedCount = blockedCount,
        followMatch = followMatch,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        onGroupFlagsChange = viewModel::onGroupFlagsChange,
        onToggleWhiteList = viewModel::onToggleWhiteList,
        onRetry = viewModel::retryRequest,
        onToggleApp = { row, _ -> viewModel.onToggleApp(row.appId) },
    )
}

/**
 * 屏蔽无障碍页面骨架
 *
 * 复用规则模块统一的应用列表脚手架；跟随按应用禁用列表时开关只展示状态不可操作。
 *
 * @param listState 列表加载状态
 * @param rows 过滤排序后的应用行
 * @param query 搜索关键词
 * @param sortOption 排序方式
 * @param groupFlags 分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param blockedCount 已屏蔽无障碍的应用数量
 * @param followMatch 是否跟随按应用禁用列表
 * @param onQueryChange 搜索关键词变更回调
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param onRetry 重试回调
 * @param onToggleApp 应用屏蔽切换回调
 * @author Joker.X
 */
@Composable
fun RuleBlockA11yAppsScreen(
    listState: BaseDbListUiState = BaseDbListUiState.Success,
    rows: List<RuleAppRow> = emptyList(),
    query: String = "",
    sortOption: AppSortOption = AppSortOption.ByAppName,
    groupFlags: Int = 3,
    showWhiteListOnly: Boolean = false,
    blockedCount: Int = 0,
    followMatch: Boolean = true,
    onQueryChange: (String) -> Unit = {},
    onSortChange: (AppSortOption) -> Unit = {},
    onGroupFlagsChange: (Int) -> Unit = {},
    onToggleWhiteList: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleApp: (RuleAppRow, Boolean) -> Unit = { _, _ -> },
) {
    RuleAppListScaffold(
        title = stringResource(RuleRes.string.rule_block_a11y_apps_title),
        subtitle = stringResource(RuleRes.string.rule_block_a11y_apps_subtitle),
        listState = listState,
        rows = rows,
        query = query,
        onQueryChange = onQueryChange,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        onSortChange = onSortChange,
        onGroupFlagsChange = onGroupFlagsChange,
        onToggleWhiteList = onToggleWhiteList,
        onRetry = onRetry,
        onToggle = onToggleApp,
        // 跟随按应用禁用列表时独立列表不参与判定，开关只展示状态
        enabled = !followMatch,
        header = {
            SubsPanelHint(
                text = if (followMatch) {
                    stringResource(RuleRes.string.rule_block_a11y_apps_follow_hint)
                } else {
                    stringResource(RuleRes.string.rule_block_a11y_apps_hint, blockedCount)
                },
            )
        },
    )
}

/**
 * 屏蔽无障碍页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleBlockA11yAppsPreview(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme {
        RuleBlockA11yAppsScreen(rows = rows, blockedCount = 1, followMatch = false)
    }
}

/**
 * 屏蔽无障碍页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleBlockA11yAppsPreviewDark(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme(darkTheme = true) {
        RuleBlockA11yAppsScreen(rows = rows, followMatch = true)
    }
}
