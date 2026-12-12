package com.joker.defthand.core.ui.component.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.material.rememberPanelMaterial
import io.github.suqi8.coui.kmp.blur.MaterialBlurDefaults
import io.github.suqi8.coui.kmp.layout.BottomSheetDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet

/**
 * 全局底部弹出层宿主。
 *
 * 消费 [AppBottomSheetState.config]，使用 COUI 浮层 [OverlayBottomSheet] 在根 Scaffold 中渲染：
 * 与页面内容处于同一窗口，可以采样页面录制层绘制 COUI 17 材质模糊，内容滚动也能正常滚动。
 * 由 MainActivity 统一挂载一次，任意业务层只需调用 [AppBottomSheetState.showContent]。
 *
 * 关闭时保留上一份配置直到退场动画结束，保证弹出层具备完整的退出动画。
 *
 * @author Joker.X
 */
@Composable
fun AppBottomSheetHost() {
    val config = AppBottomSheetState.config.collectAsState().value
    // 保留最近一次配置，使关闭动画期间仍能渲染内容。
    var lastConfig by remember { mutableStateOf<AppBottomSheetState.Config?>(null) }
    if (config != null) {
        lastConfig = config
    }
    // 无有效配置时不渲染弹出层。
    val activeConfig = config ?: lastConfig ?: return
    val options = activeConfig.options

    // 面板底色与材质模糊由同一份配置解析，模糊生效时底色置透明。
    val material = rememberPanelMaterial(
        backgroundColor = options.backgroundColor ?: BottomSheetDefaults.backgroundColor(),
        style = { isDark -> MaterialBlurDefaults.bottomSheet(isDark) },
    )

    OverlayBottomSheet(
        show = config != null,
        backgroundModifier = material.backgroundModifier,
        title = activeConfig.title,
        startAction = options.startAction,
        endAction = options.endAction,
        backgroundColor = material.backgroundColor,
        enableWindowDim = options.enableWindowDim,
        cornerRadius = options.cornerRadius,
        sheetMaxWidth = options.sheetMaxWidth,
        outsideMargin = options.outsideMargin,
        insideMargin = options.insideMargin,
        defaultWindowInsetsPadding = options.defaultWindowInsetsPadding,
        dragHandleColor = options.dragHandleColor ?: BottomSheetDefaults.dragHandleColor(),
        showDragHandle = options.showDragHandle,
        allowDismiss = options.allowDismiss,
        enableNestedScroll = options.enableNestedScroll,
        renderInRootScaffold = true,
        materialStroke = material.materialStroke,
        onDismissRequest = {
            AppBottomSheetState.hide()
            activeConfig.onDismissRequest?.invoke()
        },
        onDismissFinished = {
            // 退场动画结束后释放历史配置，避免残留内容。
            options.onDismissFinished?.invoke()
            if (config == null) {
                lastConfig = null
            }
        },
    ) {
        activeConfig.content()
    }
}
