package com.joker.defthand.feature.rule.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.tooltip.AppInfoTooltip
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.search.AppToolbarSearchBar
import com.joker.defthand.core.ui.component.search.appToolbarSearchEntry
import com.joker.defthand.core.ui.component.search.rememberAppToolbarSearchState
import com.joker.defthand.core.ui.component.state.TriStateSwitch
import com.joker.defthand.feature.rule.api.model.RuleExcludeAppRow
import com.joker.defthand.feature.rule.api.model.RuleExcludePageRow
import com.joker.defthand.feature.rule.impl.state.RuleGroupExcludeUiState
import com.joker.defthand.feature.rule.impl.preview.RuleGroupExcludeUiStatePreviewParameterProvider
import com.joker.defthand.feature.rule.impl.viewmodel.RuleGroupExcludeViewModel
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 规则组排除配置页面路由入口
 *
 * @param navKey 导航参数
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun RuleGroupExcludeRoute(
    navKey: RuleRoutes.RuleGroupExclude,
    viewModel: RuleGroupExcludeViewModel = hiltViewModel<
        RuleGroupExcludeViewModel,
        RuleGroupExcludeViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 规则组排除配置与全局规则组的应用搜索关键词。
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()

    RuleGroupExcludeScreen(
        uiState = uiState,
        query = query,
        onQueryChange = viewModel::onQueryChange,
        onToggleApp = viewModel::onToggleApp,
        onTogglePage = viewModel::onTogglePage,
    )
}

/**
 * 规则组排除配置页面骨架
 *
 * 应用维度使用三态开关控制默认、强制启用与排除；应用规则组额外提供页面级排除。
 *
 * @param uiState 页面状态
 * @param query 搜索关键词
 * @param onQueryChange 搜索关键词变更回调
 * @param onToggleApp 应用排除状态切换回调
 * @param onTogglePage 页面排除状态切换回调
 * @author Joker.X
 */
@Composable
fun RuleGroupExcludeScreen(
    uiState: RuleGroupExcludeUiState = RuleGroupExcludeUiState(),
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    onToggleApp: (String) -> Unit = {},
    onTogglePage: (String) -> Unit = {},
) {
    // 顶栏搜索状态：全局规则组支持搜索时搜索框从顶栏图标展开
    val searchState = rememberAppToolbarSearchState()
    AppScaffold(
        titleText = stringResource(RuleRes.string.rule_group_exclude_title),
        subtitle = uiState.title,
        onBackClick = { navigateBack() },
        topBarActions = {
            // 仅全局规则组的候选应用支持搜索，应用规则组不提供搜索入口
            if (uiState.isGlobal) {
                AppIconButton(
                    painter = painterResource(CoreRes.drawable.ic_tabler_search),
                    contentDescription = stringResource(RuleRes.string.rule_search_app_hint),
                    onClick = { searchState.expand() },
                    modifier = Modifier.appToolbarSearchEntry(searchState),
                )
            }
        },
        toolbarSearchState = if (uiState.isGlobal) searchState else null,
        toolbarSearchBar = if (uiState.isGlobal) {
            {
                AppToolbarSearchBar(
                    state = searchState,
                    query = query,
                    onQueryChange = onQueryChange,
                    searchHintResId = RuleRes.string.rule_search_app_hint,
                )
            }
        } else {
            null
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        RuleGroupExcludeContent(
            contentPadding = paddingValues,
            uiState = uiState,
            onToggleApp = onToggleApp,
            onTogglePage = onTogglePage,
        )
    }
}

/**
 * 规则组排除配置页面内容
 *
 * @param contentPadding 页面安全区边距
 * @param uiState 页面状态
 * @param onToggleApp 应用排除状态切换回调
 * @param onTogglePage 页面排除状态切换回调
 * @author Joker.X
 */
@Composable
private fun RuleGroupExcludeContent(
    contentPadding: PaddingValues,
    uiState: RuleGroupExcludeUiState,
    onToggleApp: (String) -> Unit,
    onTogglePage: (String) -> Unit,
) {
    // 标题气泡文案需要在组合期解析，不能放在 LazyColumn 的非组合作用域内
    val appsHint = stringResource(
        if (uiState.isGlobal) {
            RuleRes.string.rule_group_exclude_global_hint
        } else {
            RuleRes.string.rule_group_exclude_apps_hint
        }
    )
    val pagesHint = stringResource(RuleRes.string.rule_group_exclude_pages_hint)
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        // 应用与页面两个分组：分组标题与首条卡片合并为一个懒加载项，说明收进标题信息气泡
        val appsHeading: @Composable () -> Unit = {
            AppPreferenceCategory(
                title = stringResource(RuleRes.string.rule_group_exclude_section_apps),
                endWidget = {
                    AppInfoTooltip(text = appsHint, showArrow = false, compact = true)
                },
            )
        }
        if (uiState.apps.isEmpty()) {
            animatedPageItem(key = "exclude-apps-empty") {
                AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                    appsHeading()
                }
            }
        } else {
            uiState.apps.forEachIndexed { index, row ->
                animatedPageItem(key = "exclude-app-${row.appId}") {
                    AppColumn(
                        modifier = if (index == uiState.apps.lastIndex) {
                            Modifier.padding(bottom = SpaceVerticalXSmall)
                        } else {
                            Modifier
                        },
                    ) {
                        if (index == 0) {
                            appsHeading()
                        }
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            RuleExcludeAppItem(row = row, onToggle = { onToggleApp(row.appId) })
                        }
                    }
                }
            }
        }
        if (!uiState.isGlobal) {
            val pagesHeading: @Composable (Boolean) -> Unit = { showHint ->
                AppPreferenceCategory(
                    title = stringResource(RuleRes.string.rule_group_exclude_section_pages),
                    endWidget = if (showHint) {
                        {
                            AppInfoTooltip(
                                text = pagesHint,
                                showArrow = false,
                                compact = true,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            if (uiState.pages.isEmpty()) {
                animatedPageItem(key = "exclude-pages-empty") {
                    AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                        pagesHeading(false)
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            AppBasicComponent(
                                title = stringResource(RuleRes.string.rule_group_exclude_pages_empty),
                                titleColor = AppColors.onSurfaceContainerVariant,
                            )
                        }
                    }
                }
            } else {
                uiState.pages.forEachIndexed { index, row ->
                    animatedPageItem(key = "exclude-page-${row.activityId}") {
                        AppColumn(
                            modifier = if (index == uiState.pages.lastIndex) {
                                Modifier.padding(bottom = SpaceVerticalXSmall)
                            } else {
                                Modifier
                            },
                        ) {
                            if (index == 0) {
                                pagesHeading(true)
                            }
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                RuleExcludePageItem(
                                    row = row,
                                    onToggle = { onTogglePage(row.activityId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 应用排除条目
 *
 * @param row 应用数据
 * @param onToggle 三态切换回调
 * @author Joker.X
 */
@Composable
private fun RuleExcludeAppItem(row: RuleExcludeAppRow, onToggle: () -> Unit) {
    AppBasicComponent(
        title = row.appName,
        summary = row.appId,
        endActions = {
            TriStateSwitch(state = row.state, onStateChange = { onToggle() })
        },
    )
}

/**
 * 页面排除条目
 *
 * @param row 页面数据
 * @param onToggle 排除开关回调
 * @author Joker.X
 */
@Composable
private fun RuleExcludePageItem(row: RuleExcludePageRow, onToggle: () -> Unit) {
    // 行内只有开关一种操作，左侧不承载点击，整行点按只切换排除状态。
    AppSwitchPreference(
        title = row.activityId.substringAfterLast('.'),
        summary = row.activityId,
        checked = row.checked,
        onCheckedChange = { onToggle() },
    )
}

/**
 * 规则组排除配置页面浅色预览
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun RuleGroupExcludePreview(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleGroupExcludeUiStatePreviewParameterProvider::class) uiState: RuleGroupExcludeUiState,
) {
    AppTheme {
        RuleGroupExcludeScreen(uiState = uiState)
    }
}

/**
 * 规则组排除配置页面深色预览
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun RuleGroupExcludePreviewDark(
    // 页面状态注入已配置与默认两组输入，避免预览渲染成空白页。
    @PreviewParameter(RuleGroupExcludeUiStatePreviewParameterProvider::class) uiState: RuleGroupExcludeUiState,
) {
    AppTheme(darkTheme = true) {
        RuleGroupExcludeScreen(uiState = uiState)
    }
}
