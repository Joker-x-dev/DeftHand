package com.joker.defthand.core.ui.component.indicator

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import io.github.suqi8.coui.kmp.basic.PageIndicator

/**
 * 使用 COUI 跟随分页进度绘制指示点，默认允许点按跳页。
 * @param state 与分页容器共享的滚动状态
 * @param modifier 指示器布局
 * @param onDotClick 自定义跳页事件，空值使用组件默认滚动
 */
@Composable
fun AppPageIndicator(
    state: PagerState,
    modifier: Modifier = Modifier,
    onDotClick: ((Int) -> Unit)? = null,
) {
    PageIndicator(pagerState = state, modifier = modifier, onDotClick = onDotClick)
}

/** 分页指示器明暗预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun PageIndicatorPreview() {
    AppTheme { AppPageIndicator(rememberPagerState(initialPage = 1) { 5 }) }
}
