package com.joker.defthand.core.ui.component.preference

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 设置项行首图标。
 *
 * 设置页、规则设置页与设置类下拉菜单统一使用同一规格：默认 20dp，取 [AppColors.onSurface] 着色。
 * 尺寸与颜色固定在封装层，调用方只提供图标资源，避免各页面自定大小与取色。
 *
 * @param iconRes 图标资源 ID
 * @param contentDescription 图标的内容描述；设置项标题已表达语义时传空
 * @author Joker.X
 */
@Composable
fun AppPreferenceIcon(
    @DrawableRes iconRes: Int,
    contentDescription: String? = null,
) {
    CommonIcon(
        resId = iconRes,
        contentDescription = contentDescription,
        size = SizeIconEntry,
        tint = AppColors.onSurface,
    )
}

/**
 * 设置项行首图标浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppPreferenceIconPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge)) {
                AppPreferenceIcon(iconRes = CoreRes.drawable.ic_tabler_palette)
                AppPreferenceIcon(iconRes = CoreRes.drawable.ic_tabler_gauge)
                AppPreferenceIcon(iconRes = CoreRes.drawable.ic_tabler_info_circle)
            }
        }
    }
}
