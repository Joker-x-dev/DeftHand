package com.joker.defthand.ui.floating

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene

/**
 * 按场景装配真实业务组件，预览和应用共用同一入口。
 * @param scene 悬浮窗演示场景
 */
@Composable
internal fun BoxScope.FloatingSample(scene: WindowScene) {
    when (scene) {
        WindowScene.Snapshot -> SnapshotSample()
        WindowScene.Activity -> ActivitySample()
        WindowScene.Events -> EventsSample()
        WindowScene.Macros, WindowScene.Detail, WindowScene.Recording -> MacroSample(scene)
        WindowScene.Shortcut -> ShortcutSample()
        WindowScene.Pip -> PipSample()
        WindowScene.Motion -> Unit
        WindowScene.Ball, WindowScene.Voice, WindowScene.Chat, WindowScene.Task, WindowScene.Confirm -> AssistantSample(scene)
    }
}
