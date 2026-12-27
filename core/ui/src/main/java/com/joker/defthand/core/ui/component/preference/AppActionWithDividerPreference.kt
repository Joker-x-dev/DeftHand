package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.containerNavigationOrNull
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import io.github.suqi8.coui.kmp.basic.DividerDefaults
import io.github.suqi8.coui.kmp.basic.VerticalDivider

/**
 * 左侧可点击、右侧为独立操作控件的设置项。
 *
 * 左侧是完整的 [AppBasicComponent] 点击区，右侧是调用方传入的操作控件（文本按钮、图标按钮、下拉等），
 * 两者之间绘制与 COUI `SwitchWithDividerPreference` 同规格的竖分隔线：1dp × 22dp、
 * 距控件 16dp、尾部再留 16dp 内边距。点左侧触发 [onClick]，点右侧只触发控件自身回调。
 *
 * 右侧是开关时用 [AppSwitchWithDividerPreference]；右侧是其它操作时用本组件。
 *
 * @param title 设置项标题
 * @param trailing 右侧操作控件，自行提供点击语义
 * @param modifier 修饰符
 * @param summary 设置项摘要，为空时不展示
 * @param enabled 左侧是否可点击，默认可用
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 左侧点击回调，为空时左侧不可点击
 * @param onLongClick 左侧长按回调，为空时不监听长按
 * @param titleColor 标题颜色覆盖，为空时使用 COUI 默认标题色
 * @param summaryColor 摘要颜色覆盖，为空时使用 COUI 默认摘要色
 * @param startAction 行首内容，通常为图标
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认与列表行同源
 * @author Joker.X
 */
@Composable
fun AppActionWithDividerPreference(
    title: String,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    titleColor: Color? = null,
    summaryColor: Color? = null,
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    containerTransform: Boolean = false,
) {
    val navigation = containerNavigationOrNull(containerTransform, onClick)
    ActionWithDividerLayout(
        modifier = modifier.then(navigation?.modifier ?: Modifier),
        main = {
            AppBasicComponent(
                title = title,
                summary = summary,
                // 长按由外层 combinedClickable 接管，行内不再重复注册点击，避免手势竞争。
                modifier = if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        onClick = { (navigation?.onClick ?: onClick)?.invoke() },
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier
                },
                onClick = if (onLongClick != null) null else navigation?.onClick ?: onClick,
                enabled = enabled,
                titleColor = titleColor,
                summaryColor = summaryColor,
                startAction = startAction,
                bottomAction = bottomAction,
                insideMargin = insideMargin,
            )
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier.padding(end = ActionWithDividerDefaults.TrailingPaddingEnd),
            ) {
                VerticalDivider(
                    modifier = Modifier
                        .padding(end = ActionWithDividerDefaults.DividerMarginEnd)
                        .height(ActionWithDividerDefaults.DividerHeight),
                    thickness = ActionWithDividerDefaults.DividerWidth,
                    color = DividerDefaults.DividerColor,
                )
                trailing()
            }
        },
    )
}

/**
 * 左侧点击 + 右侧独立操作的布局。
 *
 * 复刻 COUI 带分隔线设置项的两段式测量：左侧占剩余宽度、右侧按内容宽度固定并拉伸到行高，
 * 行点击反馈只覆盖左侧，右侧控件保持独立命中区域。
 *
 * @param main 左侧点击区
 * @param trailing 右侧操作区
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun ActionWithDividerLayout(
    main: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier,
        content = {
            Box(Modifier.layoutId(MainLayoutId)) { main() }
            // 把固定尺寸向下传递，使右侧操作区与行高一致。
            Box(Modifier.layoutId(TrailingLayoutId), propagateMinConstraints = true) { trailing() }
        },
    ) { measurables, constraints ->
        val mainMeasurable = measurables.first { it.layoutId == MainLayoutId }
        val trailingMeasurable = measurables.first { it.layoutId == TrailingLayoutId }
        // 右侧是分隔线 + 单个控件，用固有宽度即可确定列宽。
        val trailingWidth = trailingMeasurable
            .maxIntrinsicWidth(Constraints.Infinity)
            .coerceAtMost(constraints.maxWidth)
        val mainMaxWidth = if (constraints.hasBoundedWidth) {
            (constraints.maxWidth - trailingWidth).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val mainPlaceable = mainMeasurable.measure(
            constraints.copy(minWidth = 0, maxWidth = mainMaxWidth),
        )
        val height = mainPlaceable.height
        val trailingPlaceable = trailingMeasurable.measure(Constraints.fixed(trailingWidth, height))
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else mainPlaceable.width + trailingWidth
        layout(width, height) {
            mainPlaceable.placeRelative(0, 0)
            trailingPlaceable.placeRelative(width - trailingWidth, 0)
        }
    }
}

/** 带分隔线操作项的尺寸令牌，与 COUI 带分隔线设置项一致。 */
private object ActionWithDividerDefaults {
    /** 分隔线宽度。 */
    val DividerWidth: Dp = 1.dp

    /** 分隔线高度。 */
    val DividerHeight: Dp = 22.dp

    /** 分隔线与右侧控件之间的距离。 */
    val DividerMarginEnd: Dp = 16.dp

    /** 右侧控件与行尾之间的距离。 */
    val TrailingPaddingEnd: Dp = 16.dp
}

private const val MainLayoutId = "main"
private const val TrailingLayoutId = "trailing"

/**
 * 左点击 + 右操作设置项浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppActionWithDividerPreferencePreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppActionWithDividerPreference(
                    title = "自动更新",
                    summary = "点击查看更新策略",
                    onClick = {},
                    trailing = {
                        AppTextButton(text = "检查", onClick = {}, tone = AppTextButtonTone.FILLED)
                    },
                )
                AppActionWithDividerPreference(
                    title = "存储位置",
                    summary = "点击选择目录",
                    onClick = {},
                    trailing = { AppTextButton(text = "更改", onClick = {}) },
                )
                AppActionWithDividerPreference(
                    title = "不可用项",
                    summary = "左侧与操作均禁用",
                    enabled = false,
                    trailing = { AppTextButton(text = "设置", onClick = {}) },
                )
            }
        }
    }
}
