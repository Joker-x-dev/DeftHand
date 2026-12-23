package com.joker.defthand.core.ui.component.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 卡片内的图标动作按钮。
 *
 * 订阅卡片与编辑模式里的各类卡片共用同一种动作外观：圆形 + 容器底色。
 * 圆角取 COUI 图标按钮默认半径（20dp），正好是圆形，不引入额外的圆角数值。
 *
 * @param icon 图标
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param containerColor 容器底色，默认次级容器
 * @param contentColor 图标颜色，默认主文字色，保证浅色容器上仍有足够对比
 * @author Joker.X
 */
@Composable
fun CardActionButton(
    icon: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = AppColors.secondaryContainer,
    contentColor: Color = AppColors.onSurface,
) {
    AppIconButton(
        painter = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = containerColor,
        tint = contentColor,
    )
}

/**
 * 卡片外的图标动作按钮。
 *
 * 只有白色卡片内的动作才需要容器底色；页面分组标题等直接铺在页面底色上的动作保持无底色，
 * 避免整屏都是圆形色块。
 *
 * @param icon 图标
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun RulePlainActionButton(
    icon: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppIconButton(
        painter = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 卡片内的「图标 + 文字」胶囊动作按钮。
 *
 * 用于卡片里需要被识别为主要动作的按钮（例如订阅卡片的更新），
 * 与纯图标按钮保持同一种圆形外观，只是容器色与内容换成第三级容器语义。
 *
 * @param icon 图标
 * @param text 按钮文字
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param containerColor 容器底色，默认第三级容器
 * @param contentColor 文字与图标颜色，默认第三级容器上的前景色
 * @author Joker.X
 */
@Composable
fun CardPillActionButton(
    icon: Painter,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AppColors.tertiaryContainer,
    contentColor: Color = AppColors.onTertiaryContainer,
) {
    AppIconButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = containerColor,
    ) {
        AppRow(
            fillMaxWidth = false,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
            padding = SpacePaddingSmall,
        ) {
            CommonIcon(
                painter = icon,
                contentDescription = null,
                tint = contentColor,
            )
            AppText(
                text = text,
                style = AppTextStyles.button,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 卡片动作按钮浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun CardActionButtonPreview() {
    AppTheme {
        AppRow(
            padding = SpacePaddingMedium,
            horizontalArrangement = Arrangement.spacedBy(SpacePaddingSmall),
        ) {
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_share),
                contentDescription = null,
                onClick = {},
            )
            CardActionButton(
                icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = null,
                onClick = {},
            )
        }
    }
}
