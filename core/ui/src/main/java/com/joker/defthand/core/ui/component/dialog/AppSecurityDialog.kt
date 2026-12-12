package com.joker.defthand.core.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.material.rememberDialogPanelMaterial
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlaySecurityDialog

/**
 * 安全声明对话框。
 *
 * 内部承载 COUI OverlaySecurityDialog：声明段落、可点击链接、「不再提醒」复选框、
 * 取消 / 确认按钮栏、遮罩与面板材质全部沿用 COUI 默认值。确认按钮固定在 positive 位、
 * 取消固定在 negative 位，确认回调携带当前复选框状态；点击遮罩不关闭，返回键走取消回调，
 * 与 COUI 安全弹窗的交互一致。
 *
 * @param show 是否显示
 * @param onConfirm 确认回调，参数为「不再提醒」的勾选状态
 * @param onCancel 取消回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param statement 声明段落，为空时不展示
 * @param statementLinkText 声明中可点击的链接文案，为空时不展示链接
 * @param onLinkClick 声明链接点击回调
 * @param checkboxText 「不再提醒」复选框文案，为空时不展示复选框
 * @param initialChecked 复选框初始状态
 * @param onCheckedChange 复选框状态变化回调
 * @param confirmText 确认按钮文案，默认 [AppDialogDefaults.ConfirmText]
 * @param cancelText 取消按钮文案，默认 [AppDialogDefaults.CancelText]
 * @param modifier 修饰符
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppSecurityDialog(
    show: Boolean,
    onConfirm: (dontRemind: Boolean) -> Unit,
    onCancel: () -> Unit,
    title: String? = null,
    summary: String? = null,
    statement: String? = null,
    statementLinkText: String? = null,
    onLinkClick: (() -> Unit)? = null,
    checkboxText: String? = null,
    initialChecked: Boolean = false,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    confirmText: String = AppDialogDefaults.ConfirmText,
    cancelText: String = AppDialogDefaults.CancelText,
    modifier: Modifier = Modifier,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val material = rememberDialogPanelMaterial(
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
    )
    OverlaySecurityDialog(
        show = show,
        onConfirm = onConfirm,
        onCancel = onCancel,
        modifier = modifier,
        backgroundModifier = material.backgroundModifier,
        title = title,
        summary = summary,
        statement = statement,
        statementLinkText = statementLinkText,
        onLinkClick = onLinkClick,
        checkboxText = checkboxText,
        initialChecked = initialChecked,
        onCheckedChange = onCheckedChange,
        confirmText = confirmText,
        cancelText = cancelText,
        titleColor = options.titleColor ?: DialogDefaults.titleColor(),
        summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
        backgroundColor = material.backgroundColor,
        enableWindowDim = options.enableWindowDim,
        onDismissFinished = onDismissFinished ?: options.onDismissFinished,
        materialStroke = material.materialStroke,
    )
}

/**
 * 安全声明对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSecurityDialogPreview() {
    AppTheme {
        Scaffold {
            AppSecurityDialog(
                show = true,
                onConfirm = {},
                onCancel = {},
                title = "安全提示",
                summary = "继续操作前请确认以下声明。",
                statement = "本操作会读取屏幕内容，请确保已了解相关风险。",
                checkboxText = "不再提醒",
            )
        }
    }
}
