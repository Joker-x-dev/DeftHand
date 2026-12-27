package com.joker.defthand.core.ui.component.appbar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 回退按钮组件
 *
 * @param modifier 修饰符，用于自定义组件样式
 * @param tint 图标颜色，默认使用Unspecified颜色
 * @param onClick 点击回调函数
 * @author Joker.X
 */
@Composable
fun BackButton(
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit = {}
) {
    AppIconButton(
        painter = painterResource(CoreRes.drawable.ic_tabler_chevron_left),
        contentDescription = null,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 回退按钮预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun BackButtonPreview() {
    AppTheme {
        BackButton()
    }
}