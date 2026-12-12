package com.joker.defthand.core.ui.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.VisualTransformation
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
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldDefaults
import io.github.suqi8.coui.kmp.basic.TextFieldMode

/**
 * 应用统一输入框。
 *
 * 视觉完全由 COUI [TextField] 的下划线形态绘制：静息态为 0.33dp 细下划线，聚焦时主题色 1dp
 * 线条从起始边展开；封装层不叠加底色、阴影、裁剪或额外内边距包装。文字样式取
 * [AppTextStyles.body1]（16sp 常规），标签与下划线颜色取 [AppColors] 令牌，
 * 垂直内边距统一为 [SpaceVerticalLarge]（16dp），最小高度沿用 COUI 的 62dp。
 *
 * [label] 是 COUI 的标签参数，默认作为普通占位符显示；[placeholder] 为兼容旧输入框的空值提示，
 * 在 [label] 为空时作为占位符使用。尾部内容通过 [trailing] 放入 COUI 的尾部槽位，
 * 与输入文字共享同一行与同一条下划线。
 *
 * @param value 输入文本
 * @param onValueChange 文本变更回调
 * @param modifier 修饰符
 * @param label 输入框标签，默认为空；作为普通占位符显示
 * @param placeholder 空值提示，[label] 为空时生效
 * @param enabled 是否可用
 * @param isError 是否处于错误状态，由 COUI 负责错误色过渡与抖动动画
 * @param singleLine 是否单行输入，默认单行
 * @param keyboardOptions 键盘选项
 * @param keyboardActions 键盘动作
 * @param visualTransformation 文本视觉转换
 * @param trailing 尾部内容槽，为空时不展示
 * @author Joker.X
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    placeholder: String = "",
    enabled: Boolean = true,
    isError: Boolean = false,
    // 聚焦且有内容时显示 COUI 输入框自带的清除按钮。
    showClearButton: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    // 下划线形态沿用 COUI 的分组内边距规则：水平 0dp，垂直取项目大间距令牌。
    val insideMargin = DpSize(0.dp, SpaceVerticalLarge)
    val colors = TextFieldDefaults.textFieldColors(
        // 占位符使用次级文字色，聚焦与错误颜色由 COUI 按状态切换。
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
        label = label.ifEmpty { placeholder },
        enabled = enabled,
        isError = isError,
        textStyle = AppTextStyles.body1,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        showClearButton = showClearButton,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        trailingIcon = trailing,
    )
}

/**
 * 聚焦态输入框预览，通过焦点请求触发 COUI 的展开下划线。
 *
 * @author Joker.X
 */
@Composable
private fun FocusedAppTextFieldPreview() {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) {
        runCatching { focusRequester.requestFocus() }
    }
    AppTextField(
        value = "聚焦状态",
        onValueChange = {},
        modifier = Modifier.focusRequester(focusRequester),
    )
}

/**
 * 输入框浅色 + 深色预览：常态、聚焦、已填写、错误、禁用、尾部内容。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppTextFieldPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppTextField(value = "", onValueChange = {}, label = "邮箱地址")
            FocusedAppTextFieldPreview()
            AppTextField(value = "deft@example.com", onValueChange = {})
            AppTextField(value = "格式错误", onValueChange = {}, isError = true)
            AppTextField(value = "禁用状态", onValueChange = {}, enabled = false)
            AppTextField(
                value = "",
                onValueChange = {},
                label = "验证码",
                trailing = {
                    AppText(text = "获取验证码", color = AppColors.primary)
                },
            )
        }
    }
}
