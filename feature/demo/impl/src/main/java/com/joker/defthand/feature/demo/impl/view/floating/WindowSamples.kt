package com.joker.defthand.feature.demo.impl.view.floating

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeExtraLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.demo.api.navigation.DemoNavigator
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene
import com.joker.defthand.feature.demo.impl.view.FloatingMotionRoute
import com.joker.defthand.feature.demo.impl.view.SmallWindowDebugContent
import com.joker.defthand.feature.main.api.model.WorkspaceMode

/** 各场景独立入口，避免在示例页启动真实窗口服务。 */
@Composable
internal fun FloatingRoute() {
    WindowMenu()
}

/**
 * 悬浮窗入口与小窗内的示例画面共用分类。
 * @return 本地化分类标题及对应场景
 */
@Composable
internal fun windowGroups() = listOf(
    stringResource(R.string.fx_base) to listOf(WindowScene.Motion),
    stringResource(R.string.fx_rules) to listOf(WindowScene.Snapshot, WindowScene.Activity, WindowScene.Events),
    stringResource(R.string.fx_record) to listOf(WindowScene.Macros, WindowScene.Detail, WindowScene.Recording, WindowScene.Shortcut),
    stringResource(R.string.fx_ai) to listOf(WindowScene.Ball, WindowScene.Voice, WindowScene.Chat, WindowScene.Task, WindowScene.Confirm, WindowScene.Pip),
)

/** 悬浮窗目录按使用场景分组，入口复用列表容器转场。 */
@Composable
private fun WindowMenu() {
    AppScaffold(
        titleText = stringResource(R.string.floating_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        val groups = windowGroups()
        MiuixPageLazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            groups.forEach { (name, scenes) ->
                item(key = name) {
                    AppPreferenceCategory(name)
                    AppCard {
                        AppListGroup {
                            scenes.forEach { scene ->
                                item(key = scene) {
                                    AppArrowPreference(
                                        title = scene.title(),
                                        startAction = { AppPreferenceIcon(scene.icon()) },
                                        containerTransform = true,
                                        onClick = { DemoNavigator.toWindowSample(scene) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 场景名称同时用于入口和标题栏。
 * @return 本地化标题
 */
@Composable
internal fun WindowScene.title(): String = when (this) {
    WindowScene.Motion -> stringResource(R.string.fx_motion)
    WindowScene.Snapshot -> stringResource(R.string.fx_snapshot)
    WindowScene.Activity -> stringResource(R.string.fx_activity)
    WindowScene.Events -> stringResource(R.string.fx_events)
    WindowScene.Macros -> stringResource(R.string.fx_macros)
    WindowScene.Detail -> stringResource(R.string.fx_detail)
    WindowScene.Recording -> stringResource(R.string.fx_recording)
    WindowScene.Shortcut -> stringResource(R.string.fx_shortcut)
    WindowScene.Ball -> stringResource(R.string.fx_ball)
    WindowScene.Voice -> stringResource(R.string.fx_voice)
    WindowScene.Chat -> stringResource(R.string.fx_chat)
    WindowScene.Task -> stringResource(R.string.fx_task)
    WindowScene.Confirm -> stringResource(R.string.fx_confirm)
    WindowScene.Pip -> stringResource(R.string.fx_pip)
}

/**
 * 提供入口图标。
 * @return 项目图标资源
 */
internal fun WindowScene.icon(): Int = when (this) {
    WindowScene.Motion -> CoreRes.drawable.ic_tabler_arrows_maximize
    WindowScene.Snapshot -> CoreRes.drawable.ic_tabler_focus_centered
    WindowScene.Activity, WindowScene.Pip -> CoreRes.drawable.ic_tabler_device_desktop
    WindowScene.Events -> CoreRes.drawable.ic_tabler_clock
    WindowScene.Macros -> WorkspaceMode.RECORD.iconResId
    WindowScene.Detail -> CoreRes.drawable.ic_tabler_adjustments_horizontal
    WindowScene.Recording -> WorkspaceMode.RECORD.iconResId
    WindowScene.Shortcut -> CoreRes.drawable.ic_tabler_player_play
    WindowScene.Ball, WindowScene.Voice -> WorkspaceMode.AI.iconResId
    WindowScene.Chat -> CoreRes.drawable.ic_tabler_pencil
    WindowScene.Task -> CoreRes.drawable.ic_tabler_player_pause
    WindowScene.Confirm -> CoreRes.drawable.ic_tabler_check
}

/**
 * 交互示例路由。
 * @param scene 初始场景
 * @param content 应用层装配的跨域悬浮窗示例
 */
@Composable
internal fun WindowSampleRoute(scene: WindowScene, content: @Composable BoxScope.(WindowScene) -> Unit) {
    if (scene == WindowScene.Motion) FloatingMotionRoute() else WindowSampleScreen(scene, content = content)
}

/**
 * 交互示例骨架，重置仅销毁当前场景的局部状态。
 * @param scene 初始场景
 * @param content 应用层装配的跨域悬浮窗示例
 * @param initialPage 画中画初始页签
 */
@Composable
fun WindowSampleScreen(
    scene: WindowScene,
    initialPage: Int = 0,
    content: @Composable BoxScope.(WindowScene) -> Unit,
) {
    var page by rememberSaveable { mutableIntStateOf(initialPage) }
    val scope = rememberCoroutineScope()
    var revision by rememberSaveable { mutableIntStateOf(0) }
    AppScaffold(
        titleText = scene.title(),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        val tabs: @Composable () -> Unit = {
            AppSegmentButton(
                listOf(stringResource(R.string.fx_simulate), stringResource(R.string.fx_probe)),
                page, { page = it }, Modifier.fillMaxWidth(),
            )
        }
        if (scene == WindowScene.Pip && page == 1) {
            SmallWindowDebugContent(padding, scope = scope, header = tabs)
            return@AppScaffold
        }
        MiuixPageLazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            if (scene == WindowScene.Pip) item(key = "pipTabs") { tabs() }
            item(key = "stage") {
                key(revision) {
                    Box(
                        Modifier.fillMaxWidth().height(440.dp).clip(ShapeExtraLarge)
                            .background(AppColors.primary.copy(alpha = 0.06f)),
                    ) {
                        content(scene)
                    }
                }
            }
            item(key = "hint") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = SpacePaddingSmall),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppText(
                        text = stringResource(if (scene == WindowScene.Pip) R.string.fx_pip_hint else R.string.floating_note),
                        modifier = Modifier.weight(1f),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceSecondary,
                    )
                    AppTextButton(stringResource(R.string.fx_reset), { revision++ })
                }
            }
        }
    }
}

/** 目录浅色预览。 */
@ScreenPreview
@Composable
private fun MenuPreview() {
    AppTheme { WindowMenu() }
}

/** 目录深色预览。 */
@ScreenPreviewDark
@Composable
private fun MenuDarkPreview() {
    AppTheme(darkTheme = true) { WindowMenu() }
}
