package com.joker.defthand.core.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.ui.component.material.rememberDialogPanelMaterial
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.layout.GuideDialogDefaults
import io.github.suqi8.coui.kmp.layout.GuideDialogPage
import io.github.suqi8.coui.kmp.overlay.OverlayGuideDialog

/**
 * 引导页内容。
 *
 * @param title 页面标题，为空时不展示
 * @param description 页面说明，为空时不展示
 * @param image 页面插画，为空时不展示
 * @param imageContentDescription 插画无障碍描述
 * @author Joker.X
 */
@Immutable
data class AppGuidePage(
    val title: String? = null,
    val description: String? = null,
    val image: Painter? = null,
    val imageContentDescription: String? = null,
)

/**
 * 引导对话框。
 *
 * 内部承载 COUI OverlayGuideDialog：可滑动分页、整宽插画、页码指示器、跳过 / 下一步按钮，
 * 以及最后一页合并为「开始使用」的动效全部沿用 COUI 默认值。单页时只显示开始按钮且不显示页码。
 * 点击面板外不关闭，返回键走 [onDismissRequest]。
 *
 * @param show 是否显示
 * @param pages 引导页列表
 * @param onStart 最后一页「开始使用」回调
 * @param modifier 修饰符
 * @param onSkip 跳过回调，为空时回落到 [onStart]
 * @param onNext 下一页回调，参数为目标页下标
 * @param onDismissRequest 返回键关闭回调
 * @param skipText 跳过按钮文案，默认取 COUI [GuideDialogDefaults.SkipText]
 * @param nextText 下一步按钮文案，默认取 COUI [GuideDialogDefaults.NextText]
 * @param startText 开始按钮文案，默认取 COUI [GuideDialogDefaults.StartText]
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppGuideDialog(
    show: Boolean,
    pages: List<AppGuidePage>,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: (() -> Unit)? = null,
    onNext: ((page: Int) -> Unit)? = null,
    onDismissRequest: (() -> Unit)? = null,
    skipText: String = GuideDialogDefaults.SkipText,
    nextText: String = GuideDialogDefaults.NextText,
    startText: String = GuideDialogDefaults.StartText,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val material = rememberDialogPanelMaterial(
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
    )
    OverlayGuideDialog(
        show = show,
        pages = pages.map { page ->
            GuideDialogPage(
                title = page.title,
                description = page.description,
                image = page.image,
                imageContentDescription = page.imageContentDescription,
            )
        },
        onStart = onStart,
        modifier = modifier,
        backgroundModifier = material.backgroundModifier,
        onSkip = onSkip,
        onNext = onNext,
        onDismissRequest = onDismissRequest,
        skipText = skipText,
        nextText = nextText,
        startText = startText,
        backgroundColor = material.backgroundColor,
        enableWindowDim = options.enableWindowDim,
        materialStroke = material.materialStroke,
        onDismissFinished = onDismissFinished ?: options.onDismissFinished,
    )
}

/**
 * 引导对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppGuideDialogPreview() {
    AppTheme {
        Scaffold {
            AppGuideDialog(
                show = true,
                pages = listOf(
                    AppGuidePage(title = "欢迎使用", description = "这里介绍第一条功能。"),
                    AppGuidePage(title = "开始配置", description = "这里介绍第二条功能。"),
                ),
                onStart = {},
            )
        }
    }
}
