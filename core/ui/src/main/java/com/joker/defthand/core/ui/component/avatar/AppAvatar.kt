package com.joker.defthand.core.ui.component.avatar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/**
 * 应用标记头像的尺寸层级。
 *
 * @param size 头像边长
 * @author Joker.X
 */
enum class AppAvatarSize(val size: Dp) {
    /** 列表行内头像，用于规则、录制、模型等条目。 */
    SMALL(34.dp),

    /** 卡片头部头像，用于应用详情与方案头部。 */
    MEDIUM(44.dp),
}

/**
 * 应用标记头像。
 *
 * 应用与模型在列表和卡片中统一使用「首字标记 + 圆角容器」表达身份，
 * 容器尺寸、圆角、字重与颜色由本组件统一，避免各页面重复拼装。
 *
 * @param mark 头像标记文本，通常为应用或模型名称首字
 * @param modifier 修饰符
 * @param size 头像尺寸层级
 * @param containerColor 容器背景色
 * @param contentColor 标记文字颜色
 * @author Joker.X
 */
@Composable
fun AppAvatar(
    mark: String,
    modifier: Modifier = Modifier,
    size: AppAvatarSize = AppAvatarSize.SMALL,
    containerColor: Color = AppColors.surfaceContainerHighest,
    contentColor: Color = AppColors.onSurfaceContainer,
) {
    Box(
        modifier = modifier
            .size(size.size)
            // 平滑圆角填充：关闭平滑圆角时自动回退为圆弧圆角。
            .squircleSurface(color = containerColor, cornerRadius = RadiusMedium),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            text = mark,
            level = if (size == AppAvatarSize.MEDIUM) {
                AppTextLevel.BODY
            } else {
                AppTextLevel.CAPTION
            },
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 应用标记头像预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppAvatarPreview() {
    AppTheme {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(mark = "小", size = AppAvatarSize.SMALL)
            Spacer(modifier = Modifier.width(SpaceHorizontalMedium))
            AppAvatar(mark = "微", size = AppAvatarSize.MEDIUM)
        }
    }
}
