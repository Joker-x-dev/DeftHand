package com.joker.defthand.core.ui.component.tooltip

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.ui.component.button.AppIconButton
import io.github.suqi8.coui.kmp.basic.Tooltip
import io.github.suqi8.coui.kmp.basic.TooltipAnchorPosition
import io.github.suqi8.coui.kmp.basic.TooltipBox
import io.github.suqi8.coui.kmp.basic.TooltipMode
import io.github.suqi8.coui.kmp.basic.rememberTooltipState
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 列表项与表单字段的补充说明入口。
 *
 * 使用 COUI [TooltipBox] 承载 [TooltipMode.Tooltips] 说明气泡，点击信息图标切换显示状态；
 * 气泡默认显示在锚点上方，点击外部或返回键关闭。图标固定为 [SizeIconEntry]，颜色固定为
 * [AppColors.onSurfaceSecondary]，不额外绘制底色。
 *
 * 列表项内通过 [showArrow] 关闭气泡箭头；分组标题使用 [compact] 的紧凑触发图标，避免
 * [AppIconButton] 的 40dp 触控区撑高标题行。紧凑触发使用 28dp 圆形按压区，点击区通过
 * [ShapeCircle] 裁剪，避免方形水波纹；尾部保留 [SpacePaddingMedium] 外边距，与图标内边距
 * 合计 16dp，和 COUI 分组标题右侧控件的内容右缘对齐。
 *
 * @param text 说明文案
 * @param modifier 修饰符
 * @param contentDescription 无障碍描述；为空时使用默认说明入口文案
 * @param showArrow 是否显示气泡箭头，默认显示；列表项内不显示
 * @param compact 是否使用紧凑图标触发，默认使用 [AppIconButton]
 * @author Joker.X
 */
@Composable
fun AppInfoTooltip(
    text: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    showArrow: Boolean = true,
    compact: Boolean = false,
) {
    val state = rememberTooltipState()
    val scope = rememberCoroutineScope()
    val description = contentDescription ?: stringResource(CoreRes.string.app_info_tooltip_content_description)
    val toggle: () -> Unit = {
        if (state.isVisible) {
            state.dismiss()
        } else {
            scope.launch { state.show() }
        }
    }
    TooltipBox(
        state = state,
        tooltip = {
            Tooltip(
                text = text,
                mode = TooltipMode.Tooltips,
            )
        },
        modifier = modifier,
        placement = TooltipAnchorPosition.Above,
        showArrow = showArrow,
        dismissOnTouchOutside = true,
    ) {
        if (compact) {
            Box(
                modifier = Modifier
                    .padding(end = SpacePaddingMedium)
                    .clip(ShapeCircle)
                    .clickable(role = Role.Button, onClick = toggle)
                    .padding(SpacePaddingXSmall),
                contentAlignment = Alignment.Center,
            ) {
                CommonIcon(
                    resId = CoreRes.drawable.ic_tabler_info_circle,
                    contentDescription = description,
                    size = SizeIconEntry,
                    tint = AppColors.onSurfaceSecondary,
                )
            }
        } else {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_info_circle),
                contentDescription = description,
                onClick = toggle,
                material = false,
                iconSize = SizeIconEntry,
                tint = AppColors.onSurfaceSecondary,
            )
        }
    }
}

/**
 * 说明入口浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppInfoTooltipPreview() {
    AppTheme {
        AppRow(padding = SpacePaddingLarge) {
            AppInfoTooltip(text = "补充说明文案")
        }
    }
}
