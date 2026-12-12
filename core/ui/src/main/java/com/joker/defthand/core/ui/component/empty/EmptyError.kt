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
 * 加载失败状态视图。
 *
 * 语义包装：插画固定为失败类图标，标题、副标题与操作文字按钮提供项目统一缺省文案，可逐项替换。
 * 其余绘制与尺寸自适应全部委托 [Empty]。
 *
 * @param modifier 修饰符，直接透传给 [Empty]
 * @param message 标题文本资源ID，缺省为「加载失败」
 * @param subtitle 副标题文本资源ID，缺省为「页面加载出现了问题」，传入 null 时不显示副标题
 * @param retryButtonText 操作按钮文本资源ID，仅在 [onRetryClick] 非空时显示
 * @param onRetryClick 操作点击回调，为空时不显示操作按钮
 * @author Joker.X
 */
@Composable
fun EmptyError(
    modifier: Modifier = Modifier,
    message: Int = R.string.empty_error,
    subtitle: Int? = R.string.empty_error_subtitle,
    retryButtonText: Int = R.string.click_retry,
    onRetryClick: (() -> Unit)? = null
) {
    Empty(
        modifier = modifier,
        message = message,
        subtitle = subtitle,
        icon = CoreRes.drawable.ic_tabler_alert_triangle,
        retryButtonText = retryButtonText,
        onRetryClick = onRetryClick
    )
}

/**
 * 加载失败状态浅色 + 深色预览。
 *
 * 首格验证缺省文案与操作文字按钮排版；次格验证调用方隐藏副标题后只剩标题与操作的复用方式。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun EmptyErrorPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // 缺省文案：加载失败 + 页面加载出现了问题 + 重新加载。
            EmptyError(onRetryClick = {})
            // 调用方隐藏副标题。
            EmptyError(subtitle = null, onRetryClick = {})
        }
    }
}
