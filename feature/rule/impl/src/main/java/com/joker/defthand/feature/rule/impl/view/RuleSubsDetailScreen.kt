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
import com.joker.defthand.core.model.entity.AppGroupOption
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.impl.component.AppFilterMenuButton
import com.joker.defthand.feature.rule.impl.component.AppSortMenuButton
import com.joker.defthand.feature.rule.impl.component.RuleSubsTabbedScaffold
import com.joker.defthand.feature.rule.impl.state.RuleSubsAppTabUiState
import com.joker.defthand.feature.rule.api.preview.SubsDetailPreviewState
import com.joker.defthand.feature.rule.api.preview.SubsDetailPreviewStateParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSubsAppTabViewModel
import com.joker.defthand.feature.rule.impl.viewmodel.RuleSubsDetailViewModel
import com.joker.defthand.feature.rule.api.R as RuleRes

/** 订阅详情标签顺序：规则类别、应用规则、全局规则。 */
private val DetailTabTitles = listOf(
    RuleRes.string.rule_subs_detail_tab_category,
    RuleRes.string.rule_subs_detail_tab_app,
    RuleRes.string.rule_subs_detail_tab_global,
)

/** 应用规则标签在订阅详情中的下标，用于决定顶部栏是否展示排序与筛选。 */
private const val APP_TAB_INDEX = 1

/**
 * 订阅详情页面路由入口
 *
 * 本页面只用于查看与启用规则：订阅名称、作者与版本等元信息在独立的订阅编辑页面修改。
 * 应用规则标签页的排序与筛选入口位于顶部栏，因此该标签页的 ViewModel 在本层托管。
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @param appTabViewModel 应用规则标签页 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleSubsDetailRoute(
    navKey: RuleRoutes.RuleSubsDetail,
    viewModel: RuleSubsDetailViewModel = hiltViewModel<
        RuleSubsDetailViewModel,
        RuleSubsDetailViewModel.Factory,
        >(
        creationCallback = { factory ->
            factory.create(navKey)
        },
    ),
    appTabViewModel: RuleSubsAppTabViewModel = hiltViewModel<
        RuleSubsAppTabViewModel,
        RuleSubsAppTabViewModel.Factory,
        >(
        key = "subs-app-tab",
        creationCallback = { factory ->
            factory.create(navKey.subscriptionId)
        },
    ),
) {
    // 订阅数据，加载完成前标题使用兜底文案。
    val subscription by viewModel.subscription.collectAsState()
    // 应用规则标签页状态，包含按当前条件加工后的应用行。
    val appTabUiState by appTabViewModel.uiState.collectAsState()
    // 应用规则标签页缺省状态，由 ViewModel 常驻，避免返回页面时重复加载
    val appTabListState by appTabViewModel.listState.collectAsState()
    // 应用排序、分组与白名单筛选条件。
    val sortOption by appTabViewModel.sortOption.collectAsState()
    val groupFlags by appTabViewModel.groupFlags.collectAsState()
    val showWhiteListOnly by appTabViewModel.showWhiteListOnly.collectAsState()

    RuleSubsDetailScreen(
        subscriptionId = navKey.subscriptionId,
        subscription = subscription,
        appTabUiState = appTabUiState,
        appTabListState = appTabListState,
        sortOption = sortOption,
        groupFlags = groupFlags,
        showWhiteListOnly = showWhiteListOnly,
        onSortChange = appTabViewModel::onSortChange,
        onGroupFlagsChange = appTabViewModel::onGroupFlagsChange,
        onToggleWhiteList = appTabViewModel::onToggleWhiteList,
        onToggleApp = appTabViewModel::onToggleApp,
        onOpenApp = appTabViewModel::onOpenApp,
    )
}

/**
 * 订阅详情页面骨架
 *
 * @param subscriptionId 订阅 ID，来自路由参数；不能使用异步加载的订阅数据里的 ID，避免首次为空
 * @param subscription 订阅数据，为空表示尚未加载完成
 * @param appTabUiState 应用规则标签页状态
 * @param appTabListState 应用规则标签页缺省状态，由标签页 ViewModel 常驻
 * @param sortOption 应用排序方式
 * @param groupFlags 应用分组标记
 * @param showWhiteListOnly 是否仅展示白名单应用
 * @param onSortChange 排序方式变更回调
 * @param onGroupFlagsChange 分组标记变更回调
 * @param onToggleWhiteList 白名单筛选切换回调
 * @param onToggleApp 应用启用切换回调
 * @param onOpenApp 打开应用规则组列表回调
 * @author Joker.X
 */
@Composable
fun RuleSubsDetailScreen(
    subscriptionId: Long? = null,
    subscription: RawSubscription? = null,
    appTabUiState: RuleSubsAppTabUiState = RuleSubsAppTabUiState(),
    appTabListState: BaseDbListUiState = BaseDbListUiState.Success,
    sortOption: AppSortOption = AppSortOption.ByAppName,
    groupFlags: Int = AppGroupOption.SystemApp.flag,
    showWhiteListOnly: Boolean = false,
    onSortChange: (AppSortOption) -> Unit = {},
    onGroupFlagsChange: (Int) -> Unit = {},
    onToggleWhiteList: () -> Unit = {},
    onToggleApp: (String, Boolean) -> Unit = { _, _ -> },
    onOpenApp: (String) -> Unit = {},
) {
    RuleSubsTabbedScaffold(
        title = subscription?.name ?: stringResource(RuleRes.string.rule_subs_detail_title),
        tabTitleResIds = DetailTabTitles,
        // 应用规则标签在顶部栏右侧展示与应用列表一致的排序、筛选两个入口。
        topBarActions = { index ->
            if (index == APP_TAB_INDEX) {
                AppSortMenuButton(sort = sortOption, onSort = onSortChange)
                AppFilterMenuButton(
                    groupFlags = groupFlags,
                    showWhiteListOnly = showWhiteListOnly,
                    onGroupFlags = onGroupFlagsChange,
                    onToggleWhiteList = onToggleWhiteList,
                )
            }
        },
    ) { index, contentPadding ->
        when (index) {
            0 -> RuleSubsCategoryTabRoute(
                subscriptionId = subscriptionId,
                subscription = subscription,
                contentPadding = contentPadding,
            )

            APP_TAB_INDEX -> RuleSubsAppTabScreen(
                uiState = appTabUiState,
                listState = appTabListState,
                contentPadding = contentPadding,
                onToggleApp = onToggleApp,
                onOpenApp = onOpenApp,
            )

            else -> RuleSubsGlobalTabRoute(
                subscriptionId = subscriptionId,
                subscription = subscription,
                contentPadding = contentPadding,
            )
        }
    }
}

/**
 * 订阅详情页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleSubsDetailPreview(
    // 订阅与「应用规则」标签页合并为一组输入，覆盖完整订阅与空订阅两种形态。
    @PreviewParameter(SubsDetailPreviewStateParameterProvider::class) preview: SubsDetailPreviewState,
) {
    AppTheme {
        RuleSubsDetailScreen(
            subscription = preview.subscription,
            appTabUiState = RuleSubsAppTabUiState(rows = preview.appRows),
            sortOption = AppSortOption.ByUsedTime,
        )
    }
}

/**
 * 订阅详情页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleSubsDetailPreviewDark(
    // 订阅与「应用规则」标签页合并为一组输入，覆盖完整订阅与空订阅两种形态。
    @PreviewParameter(SubsDetailPreviewStateParameterProvider::class) preview: SubsDetailPreviewState,
) {
    AppTheme(darkTheme = true) {
        RuleSubsDetailScreen(
            subscription = preview.subscription,
            appTabUiState = RuleSubsAppTabUiState(rows = preview.appRows),
        )
    }
}
