package com.joker.defthand.core.ui.component.state

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 运行状态语义。
 *
 * @author Joker.X
 */
enum class StatusTone {
    /** 正常、已开启或已授权。 */
    SUCCESS,

    /** 需要用户处理，但不阻断流程。 */
    WARNING,

    /** 未启用或未配置。 */
    MUTED,

    /** 中性强调信息。 */
    ACCENT,
}

/**
 * 运行状态文字。
 *
 * @param text 状态文本
 * @param tone 状态语义
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun StatusText(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    AppText(
        text = text,
        modifier = modifier,
        level = AppTextLevel.CAPTION,
        color = tone.color(),
    )
}

/**
 * 状态语义对应的文字颜色。
 *
 * @return 状态文字颜色
 * @author Joker.X
 */
@Composable
private fun StatusTone.color(): Color = when (this) {
    StatusTone.SUCCESS -> AppColors.onSuccessContainer
    StatusTone.WARNING -> AppColors.onWarningContainer
    StatusTone.MUTED -> AppColors.onSurfaceContainerVariant
    StatusTone.ACCENT -> AppColors.primary
}

/**
 * 运行状态文字预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun StatusTextPreview() {
    AppTheme {
        Column(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            StatusText(text = stringResource(R.string.engine_state_enabled), tone = StatusTone.SUCCESS)
            StatusText(text = stringResource(R.string.engine_state_disconnected), tone = StatusTone.WARNING)
            StatusText(text = stringResource(R.string.engine_state_unauthorized), tone = StatusTone.MUTED)
            StatusText(text = stringResource(R.string.tri_state_default), tone = StatusTone.ACCENT)
        }
    }
}
