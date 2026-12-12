package com.joker.defthand.core.ui.component.database

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.base.state.BaseDbListUiState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.text.AppText

/**
 * 数据库列表视图组件
 *
 * 用于处理数据库列表页的四种状态：加载中、错误、空数据和成功。
 * 与网络列表不同，数据库列表由 Room 的 `Flow` 自动更新，只保留成功分支的内容槽。
 *
 * @param uiState 数据库列表 UI 状态
 * @param modifier 修饰符
 * @param padding 内边距
 * @param onRetry 重试回调
 * @param customLoading 自定义加载组件
 * @param customError 自定义错误组件
 * @param customEmpty 自定义空数据组件
 * @param content 成功状态下显示的内容
 * @author Joker.X
 */
@Composable
fun BaseDbListView(
    uiState: BaseDbListUiState,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    onRetry: () -> Unit = {},
    customLoading: @Composable (() -> Unit)? = null,
    customError: @Composable (() -> Unit)? = null,
    customEmpty: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.padding(padding),
    ) {
        AnimatedContent(
            targetState = uiState,
            transitionSpec = {
                fadeIn(animationSpec = tween(300)) togetherWith
                    fadeOut(animationSpec = tween(300))
            },
            label = "DbListStateAnimation",
        ) { state ->
            when (state) {
                BaseDbListUiState.Loading -> {
                    if (customLoading != null) customLoading() else PageLoading()
                }

                BaseDbListUiState.Error -> {
                    if (customError != null) customError() else EmptyError(onRetryClick = onRetry)
                }

                BaseDbListUiState.Empty -> {
                    if (customEmpty != null) customEmpty() else EmptyData(onRetryClick = onRetry)
                }

                BaseDbListUiState.Success -> content()
            }
        }
    }
}

/**
 * 数据库列表状态容器预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun BaseDbListViewPreview() {
    AppTheme {
        BaseDbListView(
            uiState = BaseDbListUiState.Success,
            content = { AppText(text = "列表内容") },
        )
    }
}
