package com.joker.defthand.core.ui.component.chip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.resource.R as CoreRes
import io.github.suqi8.coui.kmp.basic.Chip
import io.github.suqi8.coui.kmp.basic.ChipDefaults

/**
 * 圆形图标标签。
 *
 * 与 [AppChip] 同高（[ChipDefaults.MinHeight]）的圆形纯图标入口，用于标签组前面的搜索 / 编辑动作。
 * 通过 [Chip] 的圆角与固定尺寸参数把胶囊收成正圆，点按反馈、按压缩放与禁用态仍由 COUI 绘制。
 *
 * @param onClick 点按回调
 * @param icon 图标内容，通常为 [CommonIcon]
 * @param modifier 修饰符
 * @param enabled 是否响应触摸与键盘操作
 * @author Joker.X
 */
@Composable
fun AppIconChip(
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // 与普通标签同高，圆角取一半即正圆。
    val size = ChipDefaults.MinHeight
    Chip(
        selected = false,
        onClick = onClick,
        label = "",
        modifier = modifier.size(size),
        enabled = enabled,
        icon = icon,
        cornerRadius = size / 2,
        minWidth = size,
        minHeight = size,
        maxWidth = size,
        insideMargin = PaddingValues(0.dp),
    )
}

/**
 * 圆形图标标签浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppIconChipPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppIconChip(
                onClick = {},
                icon = {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_pencil),
                        contentDescription = null,
                        size = SizeIconCompact,
                    )
                },
            )
        }
    }
}
