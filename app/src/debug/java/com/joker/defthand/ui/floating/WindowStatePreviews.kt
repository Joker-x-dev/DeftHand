package com.joker.defthand.ui.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene

/** 不需要新增导航入口的交互中间态。 */
internal enum class WindowStatePreview {
    /** 快照服务断开。 */
    Disconnected,
    /** 无读取权限。 */
    NoAccess,
    /** 界面信息精简态。 */
    CompactActivity,
    /** 事件清空。 */
    Empty,
    /** 事件监控精简态。 */
    CompactEvents,
    /** 宏回放参数。 */
    Playback,
    /** 宏外观参数。 */
    Appearance,
}

/** 为深浅色预览提供相同的业务状态集合。 */
internal class WindowStateProvider : PreviewParameterProvider<WindowStatePreview> {
    /** 不依赖系统服务的中间态。 */
    override val values = WindowStatePreview.entries.asSequence()
}

/**
 * 直接复用交互示例，验证初始化时的边界状态。
 * @param state 示例状态
 */
@Composable
private fun WindowStateContent(state: WindowStatePreview) {
    Box(Modifier.fillMaxSize().background(AppColors.surface)) {
        when (state) {
            WindowStatePreview.Disconnected -> SnapshotSample(connected = false)
            WindowStatePreview.NoAccess -> ActivitySample(hasAccess = false)
            WindowStatePreview.CompactActivity -> ActivitySample(minimized = true)
            WindowStatePreview.Empty -> EventsSample(initialCount = 0)
            WindowStatePreview.CompactEvents -> EventsSample(minimized = true)
            WindowStatePreview.Playback -> MacroSample(WindowScene.Detail, initialTab = 1)
            WindowStatePreview.Appearance -> MacroSample(WindowScene.Detail, initialTab = 2)
        }
    }
}

/**
 * 浅色业务状态预览。
 * @param state 示例状态
 */
@ScreenPreview
@Composable
private fun StateLight(@PreviewParameter(WindowStateProvider::class) state: WindowStatePreview) {
    AppTheme { WindowStateContent(state) }
}

/**
 * 深色业务状态预览。
 * @param state 示例状态
 */
@ScreenPreviewDark
@Composable
private fun StateDark(@PreviewParameter(WindowStateProvider::class) state: WindowStatePreview) {
    AppTheme(darkTheme = true) { WindowStateContent(state) }
}
