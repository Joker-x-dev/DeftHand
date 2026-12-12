package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 订阅标签页面板说明文本。
 *
 * @param text 说明内容
 * @author Joker.X
 */
@Composable
fun SubsPanelHint(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceContainerVariant,
        modifier = Modifier.padding(vertical = SpaceVerticalSmall),
    )
}

/**
 * 订阅标签页面板空态文本。
 *
 * @param messageResId 空态文案资源 ID
 * @author Joker.X
 */
@Composable
fun SubsPanelEmpty(messageResId: Int) {
    AppText(
        text = stringResource(messageResId),
        level = AppTextLevel.SECONDARY,
        color = AppColors.onSurfaceContainerVariant,
        modifier = Modifier.padding(vertical = SpaceVerticalSmall),
    )
}

/**
 * 订阅相关的分页骨架。
 *
 * 订阅详情与订阅编辑共用同一套「顶部栏 + 标签栏 + 横向分页」结构，只有标签集合不同，
 * 因此抽出此骨架，页面只负责为每个标签提供内容。
 *
 * @param title 顶部栏标题
 * @param subtitle 顶部栏副标题，为空时不展示
 * @param tabTitleResIds 标签标题资源 ID 列表，顺序即展示顺序
 * @param topBarActions 顶部栏右侧操作区域，参数为当前标签下标，便于按标签展示不同动作
 * @param bottomBar 页面底部栏内容，编辑模式用它承载吸底保存操作
 * @param content 每个标签的内容，参数为标签下标与页面安全区边距
 * @author Joker.X
 */
@Composable
fun RuleSubsTabbedScaffold(
    title: String,
    tabTitleResIds: List<Int>,
    subtitle: String = "",
    topBarActions: @Composable RowScope.(index: Int) -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (index: Int, contentPadding: PaddingValues) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { tabTitleResIds.size })
    val scope = rememberCoroutineScope()
    AppScaffold(
        titleText = title,
        subtitle = subtitle,
        onBackClick = { navigateBack() },
        // 操作区随当前标签切换，订阅详情的应用规则标签在此展示排序与筛选入口。
        topBarActions = { topBarActions(pagerState.currentPage) },
        // 编辑模式通过底部栏承载保存操作，避免与顶部栏动作混在一起。
        bottomBar = bottomBar,
        // 标签栏作为顶部栏底部内容，随大标题一起折叠并在滚动时吸顶。
        topBarBottomContent = {
            AppSegmentButton(
                items = tabTitleResIds.map { stringResource(it) },
                selectedIndex = pagerState.currentPage,
                onSelectedIndexChange = { index ->
                    scope.launch { pagerState.animateScrollToPage(index) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpaceHorizontalMedium)
                    .padding(bottom = SpaceVerticalSmall),
            )
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            content(page, paddingValues)
        }
    }
}

/**
 * 订阅面板提示与空态预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SubsPanelTextPreview() {
    AppTheme {
        Column(modifier = Modifier.padding(SpacePaddingMedium)) {
            SubsPanelHint(text = "提示文本")
            SubsPanelEmpty(messageResId = CoreRes.string.empty_data)
        }
    }
}
