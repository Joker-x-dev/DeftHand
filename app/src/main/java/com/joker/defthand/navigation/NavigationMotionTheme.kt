package com.joker.defthand.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.joker.defthand.core.designsystem.theme.isInDarkTheme
import ui.feice.mochi.anim.LocalMochiReduceMotion
import ui.feice.mochi.material3.MochiMaterialTheme

/**
 * 使用麻薯的宿主桥接层提供明暗模式，避免默认调色器依赖的 MaterialKolor 版本冲突。
 * @param content 导航宿主，业务控件继续使用应用主题
 */
@Composable
internal fun NavigationMotionTheme(content: @Composable () -> Unit) {
    // 桥接层会为外部控件强制减弱动效，页面动画应遵循上层和系统的动效偏好。
    val reduceMotion = LocalMochiReduceMotion.current
    MochiMaterialTheme(dark = isInDarkTheme(), useMochiControls = false) {
        CompositionLocalProvider(LocalMochiReduceMotion provides reduceMotion, content = content)
    }
}
