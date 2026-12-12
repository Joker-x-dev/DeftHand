package com.joker.defthand.core.ui.component.fab

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 服务启停悬浮按钮。
 *
 * 规则模式与录制模式共用同一形态：Miuix 默认圆形悬浮按钮，只用图标表达状态，不显示文字。
 * 服务未运行时显示播放图标，运行时显示暂停图标；由于没有可见文案，操作语义由无障碍描述承担。
 *
 * @param running 服务当前是否运行
 * @param startLabelResId 服务未运行时的无障碍描述资源 ID
 * @param stopLabelResId 服务运行时的无障碍描述资源 ID
 * @param onClick 按钮点击回调
 * @param modifier 修饰符，页面用于避让安全区
 * @author Joker.X
 */
@Composable
fun ServiceToggleFab(
    running: Boolean,
    @StringRes startLabelResId: Int,
    @StringRes stopLabelResId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = AppColors.primary,
    ) {
        CommonIcon(
            painter = if (running) {
                painterResource(CoreRes.drawable.ic_tabler_player_pause)
            } else {
                painterResource(CoreRes.drawable.ic_tabler_player_play)
            },
            contentDescription = stringResource(if (running) stopLabelResId else startLabelResId),
            tint = AppColors.onPrimary,
        )
    }
}

/**
 * 服务启停悬浮按钮预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ServiceToggleFabPreview() {
    AppTheme {
        AppRow(fillMaxWidth = false) {
            ServiceToggleFab(
                running = false,
                startLabelResId = CoreRes.string.rule_home_service_start,
                stopLabelResId = CoreRes.string.rule_home_service_stop,
                onClick = {},
            )
            SpaceHorizontalSmall()
            ServiceToggleFab(
                running = true,
                startLabelResId = CoreRes.string.rule_home_service_start,
                stopLabelResId = CoreRes.string.rule_home_service_stop,
                onClick = {},
            )
        }
    }
}
