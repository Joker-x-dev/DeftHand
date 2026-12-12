package com.joker.defthand.core.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.material.rememberDialogPanelMaterial
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayLoadingDialog
import io.github.suqi8.coui.kmp.overlay.OverlayProgressDialog

/**
 * 加载 / 进度对话框。
 *
 * [progress] 为空时承载 COUI OverlayLoadingDialog（旋转指示器与可选提示），非空时承载
 * COUI OverlayProgressDialog（200 × 4dp 横向进度条与可选取消按钮）。两种形态的标题、提示、
 * 遮罩、面板材质与取消按钮位置全部沿用 COUI 默认值，封装层只统一参数入口。
 *
 * 加载形态使用 [summary] 作为提示文案；进度形态使用 [summary] 作为进度说明。
 *
 * @param show 是否显示
 * @param progress 进度值，取值限制在 0f..1f；为空时展示加载形态
 * @param title 标题，为空时不展示
 * @param summary 加载提示或进度说明，为空时不展示
 * @param cancelAction 取消按钮配置，为空时不展示取消按钮
 * @param onDismissRequest 点击遮罩或返回键时的关闭回调，为空时不可取消
 * @param modifier 修饰符
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppProgressDialog(
    show: Boolean,
    progress: Float?,
    title: String? = null,
    summary: String? = null,
    cancelAction: AppDialogAction? = null,
    onDismissRequest: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val material = rememberDialogPanelMaterial(
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
    )
    val cancelBarAction = cancelAction?.toBarAction(recommended = false)
    if (progress == null) {
        OverlayLoadingDialog(
            show = show,
            modifier = modifier,
            backgroundModifier = material.backgroundModifier,
            text = summary,
            backgroundColor = material.backgroundColor,
            enableWindowDim = options.enableWindowDim,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished ?: options.onDismissFinished,
            materialStroke = material.materialStroke,
            title = title,
            titleColor = options.titleColor ?: DialogDefaults.titleColor(),
            cancelAction = cancelBarAction,
        )
    } else {
        OverlayProgressDialog(
            show = show,
            progress = progress.coerceIn(0f, 1f),
            modifier = modifier,
            backgroundModifier = material.backgroundModifier,
            title = title,
            titleColor = options.titleColor ?: DialogDefaults.titleColor(),
            summary = summary,
            summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
            cancelAction = cancelBarAction,
            backgroundColor = material.backgroundColor,
            enableWindowDim = options.enableWindowDim,
            onDismissRequest = onDismissRequest,
            onDismissFinished = onDismissFinished ?: options.onDismissFinished,
            materialStroke = material.materialStroke,
        )
    }
}

/**
 * 加载 / 进度对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppProgressDialogPreview() {
    AppTheme {
        Scaffold {
            AppProgressDialog(
                show = true,
                progress = 0.42f,
                title = "正在导入",
                summary = "已处理 42%",
            )
        }
    }
}
