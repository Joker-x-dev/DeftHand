package com.joker.defthand.core.ui.component.dialog

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.material.rememberDialogPanelMaterial
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldDefaults
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogDefaults

/**
 * 输入对话框。
 *
 * 内部承载 COUI OverlayInputDialog：输入框、下划线、字数统计、密码可见性切换、按钮栏、
 * 遮罩与面板材质全部沿用 COUI 默认值。未限制长度时使用 COUI 的行内编辑形态，
 * 指定 [maxLength] 时切换为带字数统计的单行输入形态。
 *
 * 按钮角色由 [buildDialogBarActions] 统一映射，默认「取消在左、确认在右」。
 *
 * @param show 是否显示
 * @param value 当前输入文本
 * @param onValueChange 输入变化回调
 * @param onDismissRequest 点击遮罩或返回键时的关闭回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param label 输入框标签，为空时不展示
 * @param maxLength 最大输入长度，为空时不限制
 * @param keyboardOptions 键盘配置
 * @param showPasswordToggle 是否显示密码可见性切换
 * @param actions 操作按钮列表，为空时不展示按钮栏
 * @param destructive 确认操作是否为危险操作
 * @param modifier 修饰符
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppInputDialog(
    show: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    label: String = "",
    maxLength: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    showPasswordToggle: Boolean = false,
    actions: List<AppDialogAction> = emptyList(),
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val barActions = buildDialogBarActions(actions, destructive)
    // 使用 TextFieldValue 保留输入法选区，预填文本首次展示时将光标定位到末尾。
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(show) {
        if (show) {
            fieldValue = TextFieldValue(value, TextRange(value.length))
            focusRequester.requestFocus()
        }
    }
    val material = rememberDialogPanelMaterial(
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
    )
    AppDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        summary = summary,
        titleColor = options.titleColor ?: DialogDefaults.titleColor(),
        summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
        backgroundColor = material.backgroundColor,
        enableWindowDim = options.enableWindowDim,
        onDismissFinished = onDismissFinished ?: options.onDismissFinished,
        maxWidth = options.maxWidth,
        largeScreen = options.largeScreen,
        cornerRadius = options.cornerRadius,
        customContent = {
            TextField(
                value = fieldValue,
                onValueChange = { next ->
                    fieldValue = next
                    onValueChange(next.text)
                },
                modifier = Modifier.focusRequester(focusRequester),
                backgroundMode = TextFieldMode.Line,
                colors = TextFieldDefaults.textFieldColors(),
                label = label,
                maxCount = maxLength?.takeIf { it != Int.MAX_VALUE && it > 0 },
                showPasswordToggle = showPasswordToggle,
                keyboardOptions = keyboardOptions,
                singleLine = maxLength != null,
                maxLines = if (maxLength != null) 1 else 5,
            )
        },
        content = {
            DialogButtonBar(
                negative = barActions.negative,
                positive = barActions.positive,
                neutral = barActions.neutral,
            )
        },
    )
}

/**
 * 标准双按钮输入对话框。
 *
 * 确认与取消都先执行业务回调，再调用 [onDismissRequest] 关闭对话框；确认回调携带当前输入文本。
 *
 * @param show 是否显示
 * @param value 当前输入文本
 * @param onValueChange 输入变化回调
 * @param onDismissRequest 关闭回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param label 输入框标签
 * @param maxLength 最大输入长度，为空时不限制
 * @param keyboardOptions 键盘配置
 * @param showPasswordToggle 是否显示密码可见性切换
 * @param confirmText 确认按钮文案，默认 [AppDialogDefaults.ConfirmText]
 * @param cancelText 取消按钮文案，默认 [AppDialogDefaults.CancelText]
 * @param confirmEnabled 确认按钮是否可点击
 * @param onConfirm 确认回调，参数为当前输入文本
 * @param onCancel 取消回调，为 null 时不展示取消按钮
 * @param modifier 修饰符
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调
 * @author Joker.X
 */
@Composable
fun AppInputDialog(
    show: Boolean,
    value: String,
    onValueChange: (String) -> Unit,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    label: String = "",
    maxLength: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    showPasswordToggle: Boolean = false,
    confirmText: String = AppDialogDefaults.ConfirmText,
    cancelText: String = AppDialogDefaults.CancelText,
    confirmEnabled: Boolean = true,
    onConfirm: (String) -> Unit,
    onCancel: (() -> Unit)? = {},
    modifier: Modifier = Modifier,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val actions = buildList {
        onCancel?.let { cancel ->
            add(
                AppDialogAction(
                    text = cancelText,
                    onClick = {
                        cancel.invoke()
                        onDismissRequest()
                    },
                )
            )
        }
        add(
            AppDialogAction(
                text = confirmText,
                enabled = confirmEnabled,
                isPrimary = true,
                onClick = {
                    onConfirm.invoke(value)
                    onDismissRequest()
                },
            )
        )
    }
    AppInputDialog(
        show = show,
        value = value,
        onValueChange = onValueChange,
        onDismissRequest = onDismissRequest,
        title = title,
        summary = summary,
        label = label,
        maxLength = maxLength,
        keyboardOptions = keyboardOptions,
        showPasswordToggle = showPasswordToggle,
        actions = actions,
        modifier = modifier,
        options = options,
        onDismissFinished = onDismissFinished,
    )
}

/**
 * 输入对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppInputDialogPreview() {
    AppTheme {
        Scaffold {
            AppInputDialog(
                show = true,
                value = "输入内容",
                onValueChange = {},
                onDismissRequest = {},
                title = "重命名",
                label = "名称",
                onConfirm = {},
            )
        }
    }
}