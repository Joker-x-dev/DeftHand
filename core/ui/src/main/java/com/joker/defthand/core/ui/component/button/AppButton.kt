package com.joker.defthand.core.ui.component.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonColors
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.theme.LocalContentColor
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 按钮形态。
 *
 * @author Joker.X
 */
enum class AppButtonStyle {
    /**
     * 填充形态：主题色实底，用于页面主操作。
     */
    FILLED,

    /**
     * 描边形态：底色取 COUI 17 次要按钮槽，描边光与内阴影由 COUI 材质层绘制；
     * 运行时材质关闭时回退为次级灰底。封装层不额外绘制边框。
     */
    OUTLINED,
}

/**
 * 应用统一主按钮。
 *
 * 尺寸、胶囊圆角、按压缩放与材质层全部由 COUI [Button] 负责：最小宽度 132dp、最小高度 44dp、
 * 内边距 12dp × 8dp 均沿用 COUI 默认值，封装层不叠加底色或外框。按钮文案取
 * [AppTextStyles.button]（COUI buttonL），颜色跟随按钮内容色，禁用态由 COUI 按钮配色控制。
 *
 * @param text 按钮文案
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否可用，默认可用
 * @param style 按钮形态，默认 [AppButtonStyle.FILLED]
 * @param icon 文案左侧图标，为空时不展示图标
 * @author Joker.X
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: AppButtonStyle = AppButtonStyle.FILLED,
    icon: Painter? = null,
) {
    AppButton(onClick = onClick, modifier = modifier, enabled = enabled, style = style) {
        if (icon != null) {
            CommonIcon(
                painter = icon,
                contentDescription = null,
                size = SizeIconAction,
                tint = LocalContentColor.current,
            )
            Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        }
        AppText(
            text = text,
            style = AppTextStyles.button,
            color = LocalContentColor.current,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 为动态标签与组合内容保留统一按钮配色、按压反馈和材质。
 * @param onClick 点击事件
 * @param modifier 按钮布局
 * @param enabled 是否可用
 * @param style 按钮形态
 * @param minWidth 最小宽度
 * @param minHeight 最小高度
 * @param insideMargin 内容内边距
 * @param content 按钮内容
 */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: AppButtonStyle = AppButtonStyle.FILLED,
    minWidth: Dp = ButtonDefaults.MinWidth,
    minHeight: Dp = ButtonDefaults.MinHeight,
    insideMargin: PaddingValues = ButtonDefaults.InsideMargin,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = style.colors(),
        minWidth = minWidth,
        minHeight = minHeight,
        insideMargin = insideMargin,
        content = content,
    )
}

/**
 * 按钮形态对应的 COUI 配色。
 *
 * @return 当前形态的按钮配色
 * @author Joker.X
 */
@Composable
private fun AppButtonStyle.colors(): ButtonColors = when (this) {
    AppButtonStyle.FILLED -> ButtonDefaults.buttonColorsPrimary()
    AppButtonStyle.OUTLINED -> ButtonDefaults.buttonColors()
}

/**
 * 按钮浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppButtonPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppButton(text = "保存规则", onClick = {})
            AppButton(text = "取消", onClick = {}, style = AppButtonStyle.OUTLINED)
            AppButton(text = "保存规则", onClick = {}, enabled = false)
            AppButton(
                text = "导出规则",
                onClick = {},
                icon = painterResource(CoreRes.drawable.ic_tabler_share),
            )
        }
    }
}
