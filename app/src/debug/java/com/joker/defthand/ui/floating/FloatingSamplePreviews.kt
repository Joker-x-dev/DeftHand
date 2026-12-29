package com.joker.defthand.ui.floating

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene
import com.joker.defthand.feature.demo.impl.view.floating.WindowSampleScreen

/** 每个业务入口独立生成预览，基础动效页使用原有三种预览。 */
internal class SampleProvider : PreviewParameterProvider<WindowScene> {
    /** 不读取运行中的任务和服务。 */
    override val values = WindowScene.entries.asSequence().filterNot { it == WindowScene.Motion }
}

/**
 * 业务场景浅色预览。
 * @param scene 入口场景
 */
@ScreenPreview
@Composable
private fun SamplePreview(@PreviewParameter(SampleProvider::class) scene: WindowScene) {
    AppTheme { WindowSampleScreen(scene) { FloatingSample(it) } }
}

/**
 * 业务场景深色预览。
 * @param scene 入口场景
 */
@ScreenPreviewDark
@Composable
private fun SampleDarkPreview(@PreviewParameter(SampleProvider::class) scene: WindowScene) {
    AppTheme(darkTheme = true) { WindowSampleScreen(scene) { FloatingSample(it) } }
}

/** 画中画自检页只渲染静态界面。 */
@ScreenPreview
@Composable
private fun PipTestPreview() {
    AppTheme { WindowSampleScreen(WindowScene.Pip, initialPage = 1) { FloatingSample(it) } }
}

/** 深色画中画自检页。 */
@ScreenPreviewDark
@Composable
private fun PipTestDarkPreview() {
    AppTheme(darkTheme = true) { WindowSampleScreen(WindowScene.Pip, initialPage = 1) { FloatingSample(it) } }
}
