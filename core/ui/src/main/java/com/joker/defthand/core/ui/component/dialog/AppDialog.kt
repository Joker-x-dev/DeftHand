package com.joker.defthand.core.ui.component.dialog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.material.rememberPanelMaterial
import com.joker.defthand.core.ui.component.text.AppText
import io.github.suqi8.coui.kmp.blur.MaterialBlurDefaults
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayDialog

/**
 * 应用浮层对话框。
 *
 * 直接承载 COUI [OverlayDialog]，渲染在根 Scaffold 的弹层宿主中：
 * 覆盖整个窗口、不被页面容器裁剪，并且可以采样页面录制层绘制 COUI 17 材质模糊。
 * 面板模糊源自 [io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur]，
 * 可用时底色置透明并补齐材质描边，不可用时保留不透明底色。
 *
 * [customContent] 承载主体内容（说明文字、输入框、列表等），左右按 [insideMargin] 留白；
 * [content] 承载底部操作区，保持面板全宽，用于放置 [DialogButtonBar]。
 *
 * @param show 是否显示
 * @param onDismissRequest 点击遮罩或返回键时的关闭回调
 * @param modifier 对话框修饰符
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param titleColor 标题颜色
 * @param summaryColor 摘要颜色
 * @param backgroundColor 无材质模糊时的面板底色
 * @param enableWindowDim 是否启用遮罩
 * @param onDismissFinished 关闭动画完成回调
 * @param outsideMargin 对话框外部边距
 * @param insideMargin 标题与摘要的内边距，宽度同样作为主体内容的左右留白
 * @param defaultWindowInsetsPadding 是否应用默认窗口插入内边距
 * @param renderInRootScaffold 是否渲染在最外层 Scaffold，true 时覆盖全屏
 * @param maxWidth 最大宽度
 * @param largeScreen 是否覆盖大屏呈现样式，为空时按窗口尺寸自动判定
 * @param cornerRadius 圆角，为空时使用 COUI 默认值
 * @param customContent 主体内容槽，为空时不展示
 * @param content 底部操作区，通常为 [DialogButtonBar]
 */
@Composable
fun AppDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    titleColor: Color = DialogDefaults.titleColor(),
    summaryColor: Color = DialogDefaults.summaryColor(),
    backgroundColor: Color = DialogDefaults.backgroundColor(),
    enableWindowDim: Boolean = true,
    onDismissFinished: (() -> Unit)? = null,
    outsideMargin: DpSize = DialogDefaults.outsideMargin,
    insideMargin: DpSize = DialogDefaults.insideMargin,
    defaultWindowInsetsPadding: Boolean = true,
    renderInRootScaffold: Boolean = true,
    maxWidth: Dp = DialogDefaults.MaxWidth,
    largeScreen: Boolean? = null,
    cornerRadius: Dp? = null,
    customContent: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
    val material = rememberPanelMaterial(
        backgroundColor = backgroundColor,
        style = { isDark -> MaterialBlurDefaults.dialog(isDark) },
    )
    OverlayDialog(
        show = show,
        modifier = modifier,
        backgroundModifier = material.backgroundModifier,
        title = title,
        titleColor = titleColor,
        summary = summary,
        summaryColor = summaryColor,
        backgroundColor = material.backgroundColor,
        enableWindowDim = enableWindowDim,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        outsideMargin = outsideMargin,
        insideMargin = insideMargin,
        defaultWindowInsetsPadding = defaultWindowInsetsPadding,
        renderInRootScaffold = renderInRootScaffold,
        materialStroke = material.materialStroke,
        maxWidth = maxWidth,
        largeScreen = largeScreen,
        cornerRadius = cornerRadius,
        customContent = customContent?.let { slot ->
            {
                // COUI 只为标题与摘要留内边距，主体内容沿用同一水平留白。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = insideMargin.width),
                ) {
                    slot()
                }
            }
        },
        content = content,
    )
}

/**
 * 应用浮层对话框预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppDialogPreview() {
    AppTheme {
        AppDialog(
            show = true,
            onDismissRequest = {},
            title = "对话框标题",
            summary = "对话框摘要",
            customContent = { AppText(text = "对话框内容") },
            content = {
                DialogButtonBar(
                    negative = DialogButtonBarAction(text = "取消", onClick = {}),
                    positive = DialogButtonBarAction(text = "确定", onClick = {}, recommended = true),
                )
            },
        )
    }
}
