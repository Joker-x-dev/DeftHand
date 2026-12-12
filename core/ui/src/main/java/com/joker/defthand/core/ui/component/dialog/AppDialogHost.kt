package com.joker.defthand.core.ui.component.dialog

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.joker.defthand.core.state.AppDialogState
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogDefaults

/**
 * 全局对话框宿主。
 *
 * 消费 [AppDialogState.config]，按语义分派到 core/ui 的六个对话框封装：
 * 普通确认走 [AppConfirmDialog]，输入、列表、加载 / 进度、安全声明分别走
 * [AppInputDialog]、[AppListDialog]、[AppProgressDialog]、[AppSecurityDialog]；
 * 自定义内容不是六类语义对话框，继续使用 [AppDialog] 承载。
 *
 * 由 MainActivity 统一挂载在根 Scaffold 内，任意业务层只需调用 [AppDialogState] 的入口方法。
 * 关闭时保留上一份配置直到退场动画结束，保证对话框具备完整的退出动画。
 */
@Composable
fun AppDialogHost() {
    val config = AppDialogState.config.collectAsState().value
    // 输入框当前文本，由状态对象统一持有
    val inputValue by AppDialogState.inputValue.collectAsState()
    // 保留最近一次配置，使关闭动画期间仍能渲染内容。
    var lastConfig by remember { mutableStateOf<AppDialogState.Config?>(null) }
    if (config != null) {
        lastConfig = config
    }
    // 配置与历史配置都为空时无需渲染对话框。
    val activeConfig = config ?: lastConfig ?: return
    val visible = config != null
    val options = activeConfig.options

    val onDismissRequest: () -> Unit = {
        // 点击遮罩或返回键时仅在允许关闭的场景下收起对话框。
        if (activeConfig.dismissOnClickOutside && visible) {
            AppDialogState.hide()
            activeConfig.onDismissRequest?.invoke()
        }
    }
    val onDismissFinished: () -> Unit = {
        // 退场动画结束后释放历史配置，避免残留内容。
        options.onDismissFinished?.invoke()
        if (config == null) {
            lastConfig = null
        }
    }

    val input = activeConfig.input
    val list = activeConfig.list
    val loading = activeConfig.loading
    val progress = activeConfig.progress
    val security = activeConfig.security
    when {
        input != null -> AppInputDialog(
            show = visible,
            value = inputValue,
            onValueChange = { AppDialogState.updateInputValue(it) },
            onDismissRequest = onDismissRequest,
            title = activeConfig.title,
            summary = activeConfig.summary,
            label = input.label,
            // 未限制长度时使用 COUI 的行内编辑形态，限制长度时展示配套字数统计。
            maxLength = input.maxLength.takeIf { it != Int.MAX_VALUE },
            keyboardOptions = KeyboardOptions(keyboardType = input.keyboardType),
            actions = activeConfig.actions,
            destructive = activeConfig.destructive,
            options = options,
            onDismissFinished = onDismissFinished,
        )

        list != null -> AppListDialog(
            show = visible,
            items = list.items,
            onItemClick = list.onItemClick,
            onDismissRequest = onDismissRequest,
            title = activeConfig.title,
            summary = activeConfig.summary,
            actions = activeConfig.actions,
            destructive = activeConfig.destructive,
            options = options,
            onDismissFinished = onDismissFinished,
        )

        loading != null -> AppProgressDialog(
            show = visible,
            progress = null,
            title = activeConfig.title,
            summary = loading.text,
            cancelAction = loading.cancel,
            onDismissRequest = onDismissRequest.takeIf { activeConfig.dismissOnClickOutside },
            options = options,
            onDismissFinished = onDismissFinished,
        )

        progress != null -> AppProgressDialog(
            show = visible,
            progress = progress.progress,
            title = activeConfig.title,
            summary = activeConfig.summary,
            cancelAction = progress.cancel,
            onDismissRequest = onDismissRequest,
            options = options,
            onDismissFinished = onDismissFinished,
        )

        security != null -> AppSecurityDialog(
            show = visible,
            onConfirm = { dontRemind ->
                AppDialogState.hide()
                security.onConfirm(dontRemind)
            },
            onCancel = {
                AppDialogState.hide()
                security.onCancel()
            },
            title = activeConfig.title,
            summary = activeConfig.summary,
            statement = security.statement,
            statementLinkText = security.statementLinkText,
            onLinkClick = security.onLinkClick,
            checkboxText = security.checkboxText,
            initialChecked = security.initialChecked,
            onCheckedChange = security.onCheckedChange,
            confirmText = security.confirmText,
            cancelText = security.cancelText,
            options = options,
            onDismissFinished = onDismissFinished,
        )

        activeConfig.content != null -> AppDialog(
            show = visible,
            onDismissRequest = onDismissRequest,
            title = activeConfig.title,
            summary = activeConfig.summary,
            titleColor = options.titleColor ?: DialogDefaults.titleColor(),
            summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
            backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
            enableWindowDim = options.enableWindowDim,
            onDismissFinished = onDismissFinished,
            outsideMargin = options.outsideMargin ?: DialogDefaults.outsideMargin,
            insideMargin = options.insideMargin ?: DialogDefaults.insideMargin,
            defaultWindowInsetsPadding = options.defaultWindowInsetsPadding,
            maxWidth = options.maxWidth,
            largeScreen = options.largeScreen,
            cornerRadius = options.cornerRadius,
            customContent = activeConfig.content,
            content = {
                if (activeConfig.actions.isNotEmpty()) {
                    val barActions = buildDialogBarActions(activeConfig.actions, activeConfig.destructive)
                    DialogButtonBar(
                        negative = barActions.negative,
                        positive = barActions.positive,
                        neutral = barActions.neutral,
                    )
                }
            },
        )

        else -> AppConfirmDialog(
            show = visible,
            onDismissRequest = onDismissRequest,
            title = activeConfig.title,
            summary = activeConfig.summary,
            actions = activeConfig.actions,
            destructive = activeConfig.destructive,
            wide = activeConfig.wide,
            options = options,
            onDismissFinished = onDismissFinished,
        )
    }
}
