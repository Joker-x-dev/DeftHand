package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.data.preview.TabIndexPreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.feature.ai.impl.state.ProviderConfigUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ModelViewModel
import kotlinx.coroutines.flow.collect
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 模型管理页路由入口。
 *
 * 页面只组装两个子标签页，标签页下标与切换由 [ModelViewModel] 承载；
 * 子页面状态分别由 [LocalModelTabRoute] 与 [ProviderConfigTabRoute] 各自的 Route 托管。
 *
 * @param viewModel 模型管理页 ViewModel
 * @author Joker.X
 */
@Composable
fun ModelRoute(
    viewModel: ModelViewModel = hiltViewModel(),
) {
    // 当前标签页索引。
    val selectedTab by viewModel.currentTab.collectAsState()

    ModelScreen(
        selectedTab = selectedTab,
        onTabSelected = viewModel::onTabSelected,
        onPageSettled = viewModel::onPageSettled,
    )
}

/**
 * 模型管理页骨架。
 *
 * 顶部为大标题、副标题与返回按钮，标签栏作为顶部栏底部内容随大标题折叠；
 * 成功内容为横向分页的「本地模型 / 云端模型」两个子页面。
 *
 * 子页面以内容槽注入，默认使用各自的 Route；页面级预览通过内容槽传入静态布局，
 * 避免在设计期创建 Hilt ViewModel。
 *
 * @param selectedTab ViewModel 当前标签页索引
 * @param onTabSelected 标签栏点击回调
 * @param onPageSettled Pager 手势完成后的页签同步回调
 * @param localModelsContent 本地模型子页面内容
 * @param providerConfigContent 供应商配置子页面内容
 * @author Joker.X
 */
@Composable
fun ModelScreen(
    selectedTab: Int = 0,
    onTabSelected: (Int) -> Unit = {},
    onPageSettled: (Int) -> Unit = {},
    localModelsContent: @Composable (PaddingValues) -> Unit = { paddingValues ->
        LocalModelTabRoute(contentPadding = paddingValues)
    },
    providerConfigContent: @Composable (PaddingValues) -> Unit = { paddingValues ->
        ProviderConfigTabRoute(contentPadding = paddingValues)
    },
) {
    val tabs = listOf(
        stringResource(AiRes.string.ai_model_group_local),
        stringResource(AiImplRes.string.ai_provider_tab),
    )
    // Pager 状态由骨架持有，供标签栏与内容共用。
    val pagerState = rememberPagerState(
        initialPage = selectedTab.coerceIn(0, tabs.lastIndex),
        pageCount = { tabs.size },
    )
    AppScaffold(
        titleText = stringResource(AiRes.string.ai_model_manage_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
        // 标签栏作为顶部栏底部内容，随大标题一起折叠并在滚动时吸顶。
        topBarBottomContent = {
            AppSegmentButton(
                items = tabs,
                selectedIndex = pagerState.currentPage,
                onSelectedIndexChange = onTabSelected,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpaceHorizontalMedium)
                    .padding(bottom = SpaceVerticalSmall),
            )
        },
    ) { paddingValues ->
        ModelContent(
            contentPadding = paddingValues,
            pagerState = pagerState,
            selectedTab = selectedTab,
            onPageSettled = onPageSettled,
            localModelsContent = localModelsContent,
            providerConfigContent = providerConfigContent,
        )
    }
}

/**
 * 模型管理页成功内容。
 *
 * @param contentPadding 页面安全区边距
 * @param pagerState 标签页 Pager 状态
 * @param selectedTab ViewModel 当前标签页索引
 * @param onPageSettled Pager 手势完成后的页签同步回调
 * @param localModelsContent 本地模型子页面内容
 * @param providerConfigContent 供应商配置子页面内容
 * @author Joker.X
 */
@Composable
private fun ModelContent(
    contentPadding: PaddingValues,
    pagerState: PagerState,
    selectedTab: Int,
    onPageSettled: (Int) -> Unit,
    localModelsContent: @Composable (PaddingValues) -> Unit,
    providerConfigContent: @Composable (PaddingValues) -> Unit,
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
        if (page == 0) {
            localModelsContent(contentPadding)
        } else {
            providerConfigContent(contentPadding)
        }
    }
}

/**
 * 模型管理页浅色预览。
 *
 * @param selectedTab 预览用标签页索引
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ModelScreenPreview(
    // 标签下标覆盖两个标签页，避免只预览到第一个标签。
    @PreviewParameter(TabIndexPreviewParameterProvider::class) selectedTab: Int,
) {
    AppTheme {
        ModelScreen(
            selectedTab = selectedTab,
            localModelsContent = { paddingValues ->
                LocalModelTabScreen(contentPadding = paddingValues)
            },
            providerConfigContent = { paddingValues ->
                ProviderConfigTabScreen(
                    contentPadding = paddingValues,
                    uiState = ProviderConfigUiState.Success,
                    configs = previewProviderConfigs,
                )
            },
        )
    }
}

/**
 * 模型管理页深色预览。
 *
 * @param selectedTab 预览用标签页索引
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ModelScreenPreviewDark(
    // 标签下标覆盖两个标签页，避免只预览到第一个标签。
    @PreviewParameter(TabIndexPreviewParameterProvider::class) selectedTab: Int,
) {
    AppTheme(darkTheme = true) {
        ModelScreen(
            selectedTab = selectedTab,
            localModelsContent = { paddingValues ->
                LocalModelTabScreen(contentPadding = paddingValues)
            },
            providerConfigContent = { paddingValues ->
                ProviderConfigTabScreen(
                    contentPadding = paddingValues,
                    uiState = ProviderConfigUiState.Success,
                    configs = previewProviderConfigs,
                )
            },
        )
    }
}
