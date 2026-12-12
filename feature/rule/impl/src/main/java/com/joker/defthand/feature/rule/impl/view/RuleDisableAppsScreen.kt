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
import com.joker.defthand.feature.rule.impl.viewmodel.RuleDisableAppsViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 按应用禁用页面路由入口
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleDisableAppsRoute(
    viewModel: RuleDisableAppsViewModel = hiltViewModel(),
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
    // 已禁用规则的应用数量。
    val disabledCount by viewModel.disabledCount.collectAsState()

    RuleDisableAppsScreen(
        listState = listState,
        rows = rows,
        query = query,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        disabledCount = disabledCount,
        onQueryChange = viewModel::onQueryChange,
        onSortChange = viewModel::onSortChange,
        onGroupFlagsChange = viewModel::onGroupFlagsChange,
        onToggleWhiteList = viewModel::onToggleWhiteList,
        onRetry = viewModel::retryRequest,
        onToggleApp = { row, enable -> viewModel.onToggleApp(row.appId) },
    )
}

/**
 * 按应用禁用页面骨架
 *
 * 复用规则模块统一的应用列表脚手架，开关关闭时该应用不执行任何规则。
 *
 * @param listState 列表加载状态
 * @param rows 过滤排序后的应用行
 * @param query 搜索关键词
 * @param sortOption 排序方式
 * @param groupFlags 分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param disabledCount 已禁用规则的应用数量
 * @param onQueryChange 搜索关键词变更回调
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param onRetry 重试回调
 * @param onToggleApp 应用禁用切换回调
 * @author Joker.X
 */
@Composable
fun RuleDisableAppsScreen(
    listState: BaseDbListUiState =
        BaseDbListUiState.Success,
    rows: List<RuleAppRow> = emptyList(),
    query: String = "",
    sortOption: AppSortOption =
        AppSortOption.ByAppName,
    groupFlags: Int = 3,
    showWhiteListOnly: Boolean = false,
    disabledCount: Int = 0,
    onQueryChange: (String) -> Unit = {},
    onSortChange: (AppSortOption) -> Unit = {},
    onGroupFlagsChange: (Int) -> Unit = {},
    onToggleWhiteList: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleApp: (RuleAppRow, Boolean) -> Unit = { _, _ -> },
) {
    RuleAppListScaffold(
        title = stringResource(RuleRes.string.rule_settings_disable_apps),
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
        header = {
            SubsPanelHint(
                text = stringResource(RuleRes.string.rule_disable_apps_hint, disabledCount),
            )
        },
    )
}

/**
 * 按应用禁用页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleDisableAppsPreview(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme {
        RuleDisableAppsScreen(rows = rows, disabledCount = 1)
    }
}

/**
 * 按应用禁用页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleDisableAppsPreviewDark(
    // 应用行输入覆盖正常列表、单条数据与空列表三组稳定状态。
    @PreviewParameter(RuleAppPreviewParameterProvider::class) rows: List<RuleAppRow>,
) {
    AppTheme(darkTheme = true) {
        RuleDisableAppsScreen(rows = rows, showWhiteListOnly = true)
    }
}
