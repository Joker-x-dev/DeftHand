package com.joker.defthand.core.ui.component.input

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.squircle.squircleBackground
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
 * 初始遮蔽形态组合同一套 COUI [TextField] 与默认令牌，保留最大长度截断及错误文字淡出。
 *
 * @param value 输入文本
 * @param onValueChange 文本变更回调；[maxCount] 大于 0 时超出部分在回调前截断
 * @param modifier 修饰符
 * @param required 标题是否显示必填星号
 * @param title 卡片内的标题，为空时不显示标题行；默认空字符串，与 COUI 一致
 * @param label 输入为空时的占位提示；默认空字符串，与 COUI 一致
 * @param enabled 是否可用；默认 true，与 COUI 一致
 * @param readOnly 是否只读；默认 false，与 COUI 一致
 * @param showCount 是否显示字数统计，仅在 [maxCount] 大于 0 时生效；默认 false，与 COUI 一致
 * @param maxCount 最大字符数，0 表示不限制；默认 0，与 COUI 一致
 * @param showClearButton 聚焦且非空时是否显示清除按钮；默认 false，与 COUI 一致
 * @param showPasswordToggle 是否显示密码显隐按钮，密码初始为明文；默认 false，与 COUI 一致
 * @param initialPasswordVisible 密码初始是否明文。默认 true 与 COUI InputView 行为一致；
 * false 时使用 COUI [TextField] 内置密码按钮，初始为掩码，要求 [showPasswordToggle] 为 true 且仅支持单行输入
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
    initialPasswordVisible: Boolean = true,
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
    required: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    if (showPasswordToggle && !initialPasswordVisible) {
        require(singleLine) { "AppInputView password masking requires singleLine input" }
        MaskedInputView(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            title = formFieldTitle(title, required),
            label = label,
            enabled = enabled,
            readOnly = readOnly,
            showCount = showCount,
            maxCount = maxCount,
            showClearButton = showClearButton,
            errorMessage = errorMessage,
            cornerRadius = cornerRadius,
            colors = colors,
            textFieldColors = textFieldColors,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
        return
    }
    InputView(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        title = formFieldTitle(title, required),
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
 * 默认遮蔽的单行密码卡片。
 *
 * COUI 2.1.0 的 InputView 将 initialPasswordVisible 固定为 true，因此此形态直接复用其底层
 * COUI [TextField] 的 showPasswordToggle 与 initialPasswordVisible，保留同一套内置眼睛图标、
 * 清除按钮及显隐动画；卡片外壳复用 InputView 的默认令牌与布局，并沿用其最大长度截断与
 * 错误文字淡出保留最后一次非空内容的行为。
 *
 * @param value 输入文本
 * @param onValueChange 文本变更回调
 * @param modifier 修饰符
 * @param title 卡片内标题
 * @param label 输入为空时的占位提示
 * @param enabled 是否可用
 * @param readOnly 是否只读
 * @param showCount 是否显示字数统计
 * @param maxCount 最大字符数，0 表示不限制
 * @param showClearButton 聚焦且非空时是否显示清除按钮
 * @param errorMessage 卡片下方的错误提示
 * @param cornerRadius 卡片圆角
 * @param colors 卡片、标题与错误行配色
 * @param textFieldColors 输入框配色
 * @param textStyle 输入文字样式
 * @param keyboardOptions 键盘选项
 * @param keyboardActions 键盘动作
 * @param visualTransformation 明文状态下的文本视觉转换
 * @param leadingIcon 输入行首部图标
 * @param trailingIcon 输入行尾部图标
 * @author Joker.X
 */
@Composable
private fun MaskedInputView(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    title: String,
    label: String,
    enabled: Boolean,
    readOnly: Boolean,
    showCount: Boolean,
    maxCount: Int,
    showClearButton: Boolean,
    errorMessage: String,
    cornerRadius: Dp,
    colors: InputViewColors,
    textFieldColors: TextFieldColors,
    textStyle: TextStyle,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val hasTitle = title.isNotEmpty()
    val isError = errorMessage.isNotEmpty()
    val countVisible = showCount && maxCount > 0
    // 错误文字在淡出动画结束前保留最后一次非空内容。
    var displayedError by remember { mutableStateOf(errorMessage) }
    if (isError && displayedError != errorMessage) displayedError = errorMessage
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .squircleBackground(
                    color = colors.cardColor,
                    cornerRadius = cornerRadius,
                    weight = COUIRoundCorner.Normal.Weight,
                )
                .padding(horizontal = InputViewDefaults.ContentPadding),
        ) {
            if (hasTitle) {
                AppText(
                    text = title,
                    style = InputViewDefaults.titleTextStyle(),
                    color = if (enabled) colors.titleColor else colors.disabledTitleColor,
                    modifier = Modifier
                        .padding(
                            top = InputViewDefaults.TitlePaddingTop,
                            bottom = InputViewDefaults.TitlePaddingBottom,
                        )
                        .defaultMinSize(minHeight = InputViewDefaults.TitleMinHeight),
                )
            }
            TextField(
                value = value,
                onValueChange = { input ->
                    // 与 COUI InputView 一致：maxCount > 0 时在回调前截断，字数统计不控制上限。
                    val bounded = if (maxCount > 0) input.take(maxCount) else input
                    currentOnValueChange(bounded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = if (hasTitle) 0.dp else InputViewDefaults.FieldPaddingVertical,
                        bottom = if (hasTitle) {
                            InputViewDefaults.FieldPaddingBottomWithTitle
                        } else {
                            InputViewDefaults.FieldPaddingVertical
                        },
                    ),
                backgroundMode = TextFieldMode.None,
                insideMargin = DpSize(0.dp, 0.dp),
                colors = textFieldColors,
                label = label,
                enabled = enabled,
                readOnly = readOnly,
                isError = isError,
                maxCount = if (countVisible) maxCount else null,
                showClearButton = showClearButton,
                showPasswordToggle = true,
                initialPasswordVisible = false,
                textStyle = textStyle,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                singleLine = true,
                maxLines = 1,
                visualTransformation = visualTransformation,
            )
        }
        AnimatedVisibility(
            visible = isError,
            enter = fadeIn(tween(durationMillis = MaskedErrorAppearDuration, easing = MaskedErrorEasing)),
            exit = fadeOut(tween(durationMillis = MaskedErrorDisappearDuration, easing = MaskedErrorEasing)),
        ) {
            AppText(
                text = displayedError,
                style = TextStyle(fontSize = InputViewDefaults.ErrorFontSize),
                color = colors.errorColor,
                modifier = Modifier.padding(
                    top = InputViewDefaults.ErrorPaddingTop,
                    start = InputViewDefaults.ContentPadding,
                    end = InputViewDefaults.ContentPadding,
                ),
            )
        }
    }
}

/** 错误提示淡入时长，沿用 COUI InputView 的出现节奏。 */
private const val MaskedErrorAppearDuration = 217

/** 错误提示淡出时长，沿用 COUI InputView 的消失节奏。 */
private const val MaskedErrorDisappearDuration = 283

/** COUI InputView 的错误提示缓动曲线。 */
private val MaskedErrorEasing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)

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
                value = "deft@example.com",
                onValueChange = {},
                title = "密钥",
                showPasswordToggle = true,
                initialPasswordVisible = false,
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
