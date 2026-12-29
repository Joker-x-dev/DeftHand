package com.joker.defthand.core.service.window

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** 独立窗口使用系统背景调暗能力，避免全屏触摸层遮挡下层应用。 */
internal val LocalWindowDim = staticCompositionLocalOf<((Float, (() -> Unit)?) -> Unit)?> { null }

/**
 * 悬浮面板的背景蒙版。全屏舞台在内容下方绘制，独立窗口将蒙版点击交给宿主。
 * @param visible 是否展开
 * @param inspecting 需要同时观察下层应用时降低遮罩强度
 * @param onDismiss 点击蒙版时收起当前面板
 */
@Composable
fun WindowScrim(visible: Boolean, inspecting: Boolean = false, onDismiss: () -> Unit) {
    val color = WindowPalette.scrim
    val target = if (!visible) 0f else if (inspecting) color.alpha / 2 else color.alpha
    val dimWindow = LocalWindowDim.current
    if (dimWindow != null) {
        // 系统负责调暗动画，避免逐帧更新窗口参数引发重新布局。
        SideEffect { dimWindow(target, if (visible) onDismiss else null) }
        DisposableEffect(dimWindow) { onDispose { dimWindow(0f, null) } }
        return
    }
    val opacity by animateFloatAsState(target, tween(280), label = "windowScrim")
    if (opacity > 0f || visible) {
        val dismiss = if (visible) {
            Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
        } else Modifier
        Box(Modifier.fillMaxSize().background(color.copy(alpha = opacity)).then(dismiss))
    }
}
