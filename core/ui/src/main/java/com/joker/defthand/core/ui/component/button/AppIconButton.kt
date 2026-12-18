package com.joker.defthand.core.ui.component.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.IconButton
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用统一图标按钮。
 *
 * 最小尺寸 40dp、圆角 20dp、按压缩放与材质层全部由 COUI [IconButton] 负责，封装层不叠加底色或裁剪。
 * 图标默认取 [SizeIconPage]（24dp），与 [CommonIcon] 的默认尺寸一致；颜色默认取 [AppColors.onSurface]。
 *
 * @param painter 图标图形
 * @param contentDescription 无障碍描述
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否可点击，默认可点击
 * @param iconSize 图标尺寸，默认 [SizeIconPage]（24dp）
 * @param tint 图标颜色，默认 [AppColors.onSurface]
 * @param containerColor 按钮底色，默认 [Color.Unspecified] 不绘制底色
 * @param iconModifier 图标修饰符，用于图标自身的动画或变换
 * @param material 是否绘制 COUI 材质层；为 false 时使用无材质底的扁平图标样式
 * @author Joker.X
 */
@Composable
fun AppIconButton(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: Dp = SizeIconPage,
    tint: Color = AppColors.onSurface,
    containerColor: Color = Color.Unspecified,
    iconModifier: Modifier = Modifier,
    material: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        backgroundColor = containerColor,
        material = material,
    ) {
        CommonIcon(
            painter = painter,
            contentDescription = contentDescription,
            modifier = iconModifier,
            size = iconSize,
            tint = tint,
        )
    }
}

/**
 * 应用统一图标按钮，承载图标与文字的复合内容。
 *
 * 与图标重载共用 COUI [IconButton] 的尺寸、圆角与按压反馈，内容由调用方组合；
 * 封装层仍不绘制底色，需要底色时通过 [containerColor] 交给 COUI [IconButton] 绘制。
 *
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @param enabled 是否可点击，默认可点击
 * @param containerColor 按钮底色，默认 [Color.Unspecified] 不绘制底色
 * @param material 是否绘制 COUI 材质层；为 false 时使用无材质底的扁平图标样式
 * @param content 按钮内容
 * @author Joker.X
 */
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
    material: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        backgroundColor = containerColor,
        material = material,
        content = content,
    )
}

/**
 * 图标按钮浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppIconButtonPreview() {
    AppTheme {
        AppRow(
            padding = SpacePaddingLarge,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium),
        ) {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_share),
                contentDescription = "分享",
                onClick = {},
            )
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_share),
                contentDescription = "分享",
                onClick = {},
                enabled = false,
            )
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = "删除",
                onClick = {},
                containerColor = AppColors.secondaryContainer,
            )
            AppIconButton(
                onClick = {},
                containerColor = AppColors.tertiaryContainer,
            ) {
                AppRow(fillMaxWidth = false) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_share),
                        size = SizeIconInline,
                        tint = AppColors.onTertiaryContainer,
                    )
                    Spacer(modifier = Modifier.width(SpaceHorizontalXSmall))
                    AppText(
                        text = "更新",
                        level = AppTextLevel.LABEL,
                        color = AppColors.onTertiaryContainer,
                    )
                }
            }
        }
    }
}
