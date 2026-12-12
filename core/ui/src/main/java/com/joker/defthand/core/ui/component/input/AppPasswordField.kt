package com.joker.defthand.core.ui.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldDefaults
import io.github.suqi8.coui.kmp.basic.TextFieldMode

/**
 * 应用统一密码输入框。
 *
 * 基于 COUI [TextField] 的下划线形态，密码可见性切换使用 COUI 内置的
 * `showPasswordToggle` 眼睛按钮：斜线划过 / 擦除动画、禁用态配色与掩码圆点均由 COUI 绘制，
 * 封装层不再自绘眼睛图标。初始为掩码状态，[initialPasswordVisible] 仅用于需要明文起始的调用方与预览。
 * 视觉与 [AppTextField] 保持一致：16sp 裸文本、0.33dp 静息下划线、聚焦 1dp 主题色展开线，
 * 无底色、阴影、裁剪或额外内边距包装。
 *
 * @param value 密码文本
 * @param onValueChange 文本变更回调
 * @param modifier 修饰符
 * @param label 输入框标签，默认作为占位符显示
 * @param enabled 是否可用
 * @param isError 是否处于错误状态
 * @param initialPasswordVisible 初始是否明文展示，默认掩码
 * @param keyboardOptions 键盘选项，默认密码键盘
 * @author Joker.X
 */
@Composable
fun AppPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    enabled: Boolean = true,
    isError: Boolean = false,
    initialPasswordVisible: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
) {
    // 与 AppTextField 共用下划线形态的内边距与配色，仅额外开启 COUI 密码可见性切换。
    val insideMargin = DpSize(0.dp, SpaceVerticalLarge)
    val colors = TextFieldDefaults.textFieldColors(
        labelColor = AppColors.onSurfaceContainerVariant,
        borderColor = AppColors.primary,
        unfocusedBorderColor = AppColors.dividerLine,
        errorColor = AppColors.textFieldError,
    )

    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        backgroundMode = TextFieldMode.Line,
        insideMargin = insideMargin,
        colors = colors,
        label = label,
        enabled = enabled,
        isError = isError,
        showPasswordToggle = true,
        initialPasswordVisible = initialPasswordVisible,
        textStyle = AppTextStyles.body1,
        keyboardOptions = keyboardOptions,
        singleLine = true,
    )
}

/**
 * 聚焦态密码输入框预览，通过焦点请求触发 COUI 的展开下划线。
 *
 * @author Joker.X
 */
@Composable
private fun FocusedAppPasswordFieldPreview() {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) {
        runCatching { focusRequester.requestFocus() }
    }
    AppPasswordField(
        value = "DeftHand@2026",
        onValueChange = {},
        label = "聚焦状态",
        modifier = Modifier.focusRequester(focusRequester),
    )
}

/**
 * 密码输入框浅色 + 深色预览：掩码、明文、聚焦、错误、禁用。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppPasswordFieldPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppPasswordField(value = "DeftHand@2026", onValueChange = {}, label = "密码")
            AppPasswordField(
                value = "DeftHand@2026",
                onValueChange = {},
                label = "明文密码",
                initialPasswordVisible = true,
            )
            FocusedAppPasswordFieldPreview()
            AppPasswordField(value = "错误密码", onValueChange = {}, isError = true)
            AppPasswordField(value = "禁用状态", onValueChange = {}, enabled = false)
        }
    }
}
