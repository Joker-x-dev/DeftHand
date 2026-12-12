package com.joker.defthand.core.ui.component.state

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.RoundedBox
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 规则开关三态。
 *
 * @author Joker.X
 */
enum class TriState {
    /** 跟随默认。 */
    DEFAULT,

    /** 启用。 */
    ENABLED,

    /** 关闭。 */
    DISABLED,
}

/**
 * 三态开关文案。
 *
 * @return 当前状态文案资源 ID
 * @author Joker.X
 */
fun TriState.labelResId(): Int = when (this) {
    TriState.DEFAULT -> R.string.tri_state_default
    TriState.ENABLED -> R.string.tri_state_enabled
    TriState.DISABLED -> R.string.tri_state_disabled
}

/**
 * 三态开关循环顺序。
 *
 * @return 点击后的下一个状态
 * @author Joker.X
 */
fun TriState.next(): TriState = when (this) {
    TriState.DEFAULT -> TriState.ENABLED
    TriState.ENABLED -> TriState.DISABLED
    TriState.DISABLED -> TriState.DEFAULT
}

/**
 * 三态开关控件。
 *
 * 点击在默认、启用和关闭之间循环，用状态色区分当前状态。
 *
 * @param state 当前状态
 * @param onStateChange 状态变更回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun TriStateSwitch(
    state: TriState,
    onStateChange: (TriState) -> Unit,
    modifier: Modifier = Modifier,
) {
    RoundedBox(
        modifier = modifier.clickable(
            role = Role.Switch,
            onClick = { onStateChange(state.next()) },
        ),
        fillMaxWidth = false,
        cornerRadius = RadiusSmall,
        padding = 0.dp,
        backgroundColor = state.containerColor(),
        contentAlignment = Alignment.Center,
    ) {
        AppText(
            modifier = Modifier.padding(
                horizontal = SpacePaddingSmall,
                vertical = SpacePaddingXSmall,
            ),
            text = stringResource(state.labelResId()),
            level = AppTextLevel.LABEL,
            color = state.contentColor(),
        )
    }
}

/**
 * 三态开关容器颜色。
 *
 * @return 当前状态的容器色
 * @author Joker.X
 */
@Composable
private fun TriState.containerColor(): Color = when (this) {
    TriState.DEFAULT -> AppColors.surfaceContainerHighest
    TriState.ENABLED -> AppColors.successContainer
    TriState.DISABLED -> AppColors.warningContainer
}

/**
 * 三态开关文字颜色。
 *
 * @return 当前状态的文字色
 * @author Joker.X
 */
@Composable
private fun TriState.contentColor(): Color = when (this) {
    TriState.DEFAULT -> AppColors.onSurfaceContainerVariant
    TriState.ENABLED -> AppColors.onSuccessContainer
    TriState.DISABLED -> AppColors.onWarningContainer
}

/**
 * 三态开关预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun TriStateSwitchPreview() {
    AppTheme {
        Column(verticalArrangement = Arrangement.spacedBy(SpacePaddingSmall)) {
            TriStateSwitch(state = TriState.DEFAULT, onStateChange = {})
            TriStateSwitch(state = TriState.ENABLED, onStateChange = {})
            TriStateSwitch(state = TriState.DISABLED, onStateChange = {})
        }
    }
}
