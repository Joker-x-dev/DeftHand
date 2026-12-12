package com.joker.defthand.core.ui.component.menu

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon

/**
 * 菜单项行首图标。
 *
 * 菜单项只声明图标资源，尺寸沿用 COUI 菜单行固定的 20dp 图标槽位；选中项取主题色，
 * 其余取次要文本色，与菜单标题的选中态保持一致。
 *
 * @param iconRes 图标资源 ID
 * @param modifier 图标修饰符，由菜单行传入并携带固定尺寸
 * @param selected 是否为选中项
 * @author Joker.X
 */
@Composable
fun AppMenuIcon(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    CommonIcon(
        resId = iconRes,
        contentDescription = null,
        modifier = modifier,
        size = null,
        tint = if (selected) AppColors.primary else AppColors.onSurfaceVariantSummary,
    )
}
