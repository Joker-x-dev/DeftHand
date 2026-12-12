package com.joker.defthand.core.ui.component.empty

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.R
import io.github.suqi8.coui.kmp.basic.EmptyState
import io.github.suqi8.coui.kmp.basic.EmptyStateSizeType

/**
 * 页面缺省态视图。
 *
 * 插画、标题、副标题与操作文字按钮由 COUI [EmptyState] 绘制：整组水平居中，高度有界时位于剩余高度的
 * 45% 处，标题最多两行、副标题最多三行，文字区超过 92dp 后可滚动。尺寸类型固定为
 * [EmptyStateSizeType.Auto]，由 COUI 按可用空间解析：高度低于 200dp 取 Small 并隐藏插画；否则
 * 宽度低于 320dp 或高度低于 480dp 取 Medium，其余取 Large。字号、文字颜色与间距全部沿用
 * [EmptyState] 的 COUI 默认值，封装层不叠加背景、内边距或文字样式。
 *
 * 业务页面按状态选择语义包装 [EmptyData]、[EmptyError]、[EmptyNetwork]，仅在需要自定义插画时直接使用本组件。
 *
 * [modifier] 直接透传给 [EmptyState]；有界约束下它会同成功内容一样占满可用空间。
 *
 * @param modifier 修饰符
 * @param message 标题文本资源ID
 * @param subtitle 副标题文本资源ID，为空时不显示副标题
 * @param retryButtonText 操作按钮文本资源ID，仅在 [onRetryClick] 非空时显示
 * @param icon 插画图标资源ID，按主题前景色 20% 透明度着色并铺满 COUI 插画区域
 * @param onRetryClick 操作点击回调，为空时不显示操作按钮
 * @author Joker.X
 */
@Composable
fun Empty(
    modifier: Modifier = Modifier,
    message: Int = R.string.empty_error,
    subtitle: Int? = null,
    retryButtonText: Int = R.string.click_retry,
    icon: Int = CoreRes.drawable.ic_tabler_alert_triangle,
    onRetryClick: (() -> Unit)? = null
) {
    // 标题直接取资源文案；副标题与操作按钮按可空参数决定是否组合。
    val title = stringResource(id = message)
    val subtitleText = subtitle?.let { stringResource(id = it) }
    val actionText = if (onRetryClick != null) stringResource(id = retryButtonText) else null

    EmptyState(
        title = title,
        modifier = modifier,
        subtitle = subtitleText,
        actionText = actionText,
        onActionClick = onRetryClick,
        sizeType = EmptyStateSizeType.Auto,
        illustration = {
            // 图形资源为单色矢量，按主题前景色着色，深色下不会与背景同色而不可见。
            // 填满 COUI 计算的插画槽位：矢量自身声明 32dp，不铺满时会在 120×100 的槽里显得过小。
            Image(
                painter = painterResource(id = icon),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                colorFilter = ColorFilter.tint(AppColors.onSurface.copy(alpha = 0.2f)),
            )
        },
    )
}

/**
 * 缺省态四种形态预览。
 *
 * 每个格子限定 200dp 高度，COUI 按 Auto 解析为 Medium：绘制插画、标题、可选的副标题与操作按钮。
 * 第四格使用长标题与长副标题，文字区超过 92dp 上限，用于验证标题两行、副标题三行与文字区滚动。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun EmptyPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            // 仅标题：无副标题、无操作按钮。
            Empty(
                modifier = Modifier.height(PreviewSlotHeight),
                message = R.string.empty_error,
            )
            // 标题 + 副标题 + 操作按钮。
            Empty(
                modifier = Modifier.height(PreviewSlotHeight),
                subtitle = R.string.empty_error_subtitle,
                onRetryClick = {},
            )
            // 无操作的纯信息：只有标题与副标题。
            Empty(
                modifier = Modifier.height(PreviewSlotHeight),
                message = CoreRes.string.empty_data,
                subtitle = R.string.empty_data_subtitle,
            )
            // 长文案：标题两行 + 副标题三行，超过文字区最大高度后滚动。
            Empty(
                modifier = Modifier.height(PreviewSlotHeight),
                message = R.string.empty_preview_long_title,
                subtitle = R.string.empty_preview_long_subtitle,
                onRetryClick = {},
            )
        }
    }
}

/**
 * 预览格子高度。
 *
 * 200dp 等于 COUI 的 Small 尺寸阈值，Auto 在此高度下解析为 Medium，可同时看到插画与文字组。
 */
private val PreviewSlotHeight = 200.dp

/**
 * 卡片内缺省态的高度。
 *
 * [EmptyState] 只有在高度有界时才按剩余高度的 45% 居中，并为操作按钮下方留出空白；
 * 放进自适应高度的卡片或列表项时高度无界，内容会紧贴上下边缘，按钮按压缩放会顶到卡片边界。
 * COUI 官方示例同样给 [EmptyState] 一个固定高度（360dp）。
 */
val EmptyCardHeight = 280.dp
