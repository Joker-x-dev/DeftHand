package com.joker.defthand.feature.auth.api.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.component.CenterRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 认证页底部导航行
 * 以纯文本配合点击事件呈现登录、注册等页面的底部辅助入口
 *
 * @param modifier 外部修饰符
 * @param messageText 提示文本
 * @param actionText 操作文本
 * @param onCancelClick 左侧文本点击回调，仅 [divider] 为 true 时生效
 * @param onActionClick 右侧文本点击回调
 * @param divider 是否展示分隔符并让左侧文本可点击
 * @author Joker.X
 */
@Composable
fun BottomNavigationRow(
    modifier: Modifier = Modifier,
    messageText: String,
    actionText: String,
    onCancelClick: () -> Unit = {},
    onActionClick: () -> Unit,
    divider: Boolean = false,
) {
    CenterRow(modifier = modifier.padding(top = 32.dp)) {
        AppText(
            text = messageText,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceContainerVariant,
            modifier = if (divider) Modifier.clickable(onClick = onCancelClick) else Modifier,
        )

        if (divider) {
            AppText(
                text = "|",
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceContainerVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        AppText(
            text = actionText,
            level = AppTextLevel.CAPTION,
            color = AppColors.primary,
            modifier = Modifier.clickable(onClick = onActionClick),
        )
    }
}
