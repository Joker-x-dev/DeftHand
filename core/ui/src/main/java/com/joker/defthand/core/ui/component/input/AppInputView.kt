package com.joker.defthand.core.ui.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import io.github.suqi8.coui.kmp.basic.InputView
import io.github.suqi8.coui.kmp.basic.InputViewColors
import io.github.suqi8.coui.kmp.basic.InputViewDefaults
import io.github.suqi8.coui.kmp.basic.TextFieldColors

/**
 * 应用统一卡片式输入框。
 *
 * 承载 COUI [InputView]：标题位于卡片内部，输入区无下划线、无描边，字数统计、清除按钮与密码显隐
 * 按钮叠放在输入行尾部，错误提示显示在卡片下方。卡片底色、平滑圆角、内容内边距、按压反馈与错误
 * 动画全部由 COUI 绘制，封装层只做参数透传，不叠加底色、阴影、裁剪、额外内边距或自定义圆角。
 *
 * 默认值全部取 COUI [InputViewDefaults] 与 Compose 标准默认值，不传参时的视觉与直接使用 COUI
 * [InputView] 一致；需要差异化外观时由调用方显式传参，封装层不改写任何默认值。
 *
 * @param value 输入文本
 * @param onValueChange 文本变更回调；[maxCount] 大于 0 时超出部分在回调前截断
 * @param modifier 修饰符
 * @param title 卡片内的标题，为空时不显示标题行；默认空字符串，与 COUI 一致
 * @param label 输入为空时的占位提示；默认空字符串，与 COUI 一致
 * @param enabled 是否可用；默认 true，与 COUI 一致
 * @param readOnly 是否只读；默认 false，与 COUI 一致
 * @param showCount 是否显示字数统计，仅在 [maxCount] 大于 0 时生效；默认 false，与 COUI 一致
 * @param maxCount 最大字符数，0 表示不限制；默认 0，与 COUI 一致
 * @param showClearButton 聚焦且非空时是否显示清除按钮；默认 false，与 COUI 一致
 * @param showPasswordToggle 是否显示密码显隐按钮，密码初始为明文；默认 false，与 COUI 一致
 * @param errorMessage 卡片下方的错误提示，为空时不显示错误行；默认空字符串，与 COUI 一致
 * @param cornerRadius 卡片圆角；默认 [InputViewDefaults.CornerRadius]（COUI 卡片列表 XL 圆角）
 * @param colors 卡片、标题、字数统计与错误行配色；默认 [InputViewDefaults.inputViewColors]，
 * 各槽位取当前 COUI 主题的 cardBackground、labelPrimary、disabledNeutral、labelTertiary、error
 * @param textFieldColors 内部输入框配色；默认 [InputViewDefaults.textFieldColors]，
 * 占位提示取当前 COUI 主题的 labelTertiary
 * @param textStyle 输入文字样式；默认 [InputViewDefaults.textStyle]（COUI bodyL，15sp）
 * @param keyboardOptions 键盘选项；默认 [KeyboardOptions.Default]
 * @param keyboardActions 键盘动作；默认 [KeyboardActions.Default]
 * @param singleLine 是否单行输入；默认 true，与 COUI 一致。false 切换为固定 152dp 高度的多行卡片形态
 * @param maxLines 最大显示行数；默认单行时为 1，多行时为 [InputViewDefaults.MaxLines]（5），与 COUI 一致
 * @param visualTransformation 文本视觉转换；默认 [VisualTransformation.None]
 * @param leadingIcon 输入行首部图标；默认不显示
 * @param trailingIcon 输入行尾部图标，位于内置尾部按钮之后；默认不显示
 * @author Joker.X
 */
@Composable
fun AppInputView(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    label: String = "",
    enabled: Boolean = true,
    readOnly: Boolean = false,
    showCount: Boolean = false,
    maxCount: Int = 0,
    showClearButton: Boolean = false,
    showPasswordToggle: Boolean = false,
    errorMessage: String = "",
    cornerRadius: Dp = InputViewDefaults.CornerRadius,
    colors: InputViewColors = InputViewDefaults.inputViewColors(),
    textFieldColors: TextFieldColors = InputViewDefaults.textFieldColors(),
    textStyle: TextStyle = InputViewDefaults.textStyle(),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else InputViewDefaults.MaxLines,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    InputView(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        title = title,
        label = label,
        enabled = enabled,
        readOnly = readOnly,
        showCount = showCount,
        maxCount = maxCount,
        showClearButton = showClearButton,
        showPasswordToggle = showPasswordToggle,
        errorMessage = errorMessage,
        cornerRadius = cornerRadius,
        colors = colors,
        textFieldColors = textFieldColors,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * 卡片式输入框浅色 + 深色预览。
 *
 * 覆盖单行、密码显隐、多行带字数统计与错误提示四种形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppInputViewPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
        ) {
            AppInputView(
                value = "DeftHand",
                onValueChange = {},
                title = "名称",
                label = "请输入名称",
            )
            AppInputView(
                value = "deft@example.com",
                onValueChange = {},
                title = "密码",
                label = "请输入密码",
                showPasswordToggle = true,
            )
            AppInputView(
                value = "规则执行前先校验无障碍服务状态",
                onValueChange = {},
                title = "备注",
                label = "补充说明",
                singleLine = false,
                showCount = true,
                maxCount = 200,
            )
            AppInputView(
                value = "",
                onValueChange = {},
                title = "名称",
                label = "请输入名称",
                errorMessage = "名称不能为空",
            )
        }
    }
}
