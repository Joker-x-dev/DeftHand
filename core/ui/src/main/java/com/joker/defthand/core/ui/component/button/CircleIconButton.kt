package com.joker.defthand.core.ui.component.button

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors

/** 圆形图标按钮的图标尺寸，比 COUI 默认图标略小以贴合顶栏高度。 */
private val CircleIconButtonIconSize = 20.dp

/**
 * 圆形图标按钮。
 *
 * 顶栏、侧边抽屉与页面内的图标入口统一使用该形态：尺寸、圆角、最小尺寸与底色全部交给
 * COUI [IconButton]，由 COUI 17 材质绘制聚光、描边与按压反馈，页面不再叠加自定义底色。
 *
 * @param painter 图标图形
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @param modifier 外部修饰符
 * @param iconSize 图标尺寸
 * @param enabled 是否可点击
 * @author Joker.X
 */
@Composable
fun CircleIconButton(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = CircleIconButtonIconSize,
    enabled: Boolean = true,
) {
    AppIconButton(
        painter = painter,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        iconSize = iconSize,
        tint = AppColors.onSurface,
    )
}
