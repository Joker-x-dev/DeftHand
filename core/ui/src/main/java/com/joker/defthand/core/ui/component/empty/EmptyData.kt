package com.joker.defthand.core.ui.component.empty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.R

/**
 * 暂无数据状态视图。
 *
 * 语义包装：插画固定为数据类图标，标题、副标题与操作文字按钮提供项目统一缺省文案，可逐项替换。
 * 其余绘制与尺寸自适应全部委托 [Empty]。
 *
 * @param modifier 修饰符，直接透传给 [Empty]
 * @param message 标题文本资源ID，缺省为「暂无数据」
 * @param subtitle 副标题文本资源ID，缺省为「暂时没有相关内容」，传入 null 时不显示副标题
 * @param retryButtonText 操作按钮文本资源ID，仅在 [onRetryClick] 非空时显示
 * @param onRetryClick 操作点击回调，为空时不显示操作按钮
 * @author Joker.X
 */
@Composable
fun EmptyData(
    modifier: Modifier = Modifier,
    message: Int = CoreRes.string.empty_data,
    subtitle: Int? = R.string.empty_data_subtitle,
    retryButtonText: Int = R.string.click_retry,
    onRetryClick: (() -> Unit)? = null
) {
    Empty(
        modifier = modifier,
        message = message,
        subtitle = subtitle,
        icon = CoreRes.drawable.ic_tabler_inbox,
        retryButtonText = retryButtonText,
        onRetryClick = onRetryClick
    )
}

/**
 * 暂无数据状态浅色 + 深色预览。
 *
 * 首格验证缺省文案与操作文字按钮排版；次格验证调用方替换长标题与长副标题后，
 * 标题折行到第二行、副标题折行到第三行并进入滚动的复用方式。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun EmptyDataPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // 缺省文案：暂无数据 + 暂时没有相关内容 + 重新加载。
            EmptyData(onRetryClick = {})
            // 调用方替换标题与副标题。
            EmptyData(
                message = R.string.empty_preview_long_title,
                subtitle = R.string.empty_preview_long_subtitle,
                onRetryClick = {},
            )
        }
    }
}
