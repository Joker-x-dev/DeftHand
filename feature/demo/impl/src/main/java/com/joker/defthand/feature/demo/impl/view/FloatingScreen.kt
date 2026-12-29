package com.joker.defthand.feature.demo.impl.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeExtraLarge
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.floating.AppFloatingPanel
import com.joker.defthand.core.ui.component.floating.AppFloatingStage
import com.joker.defthand.core.ui.component.floating.FloatingBallSize
import com.joker.defthand.core.ui.component.floating.FloatingDock
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.segment.AppSegmentButton
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.main.api.model.WorkspaceMode
import kotlinx.coroutines.delay
import com.joker.defthand.core.resource.R as CoreRes

/** 仅在应用内模拟窗口，避免触发真实服务和权限申请。 */
@Composable
internal fun FloatingMotionRoute() {
    FloatingScreen()
}

/**
 * 悬浮窗示例骨架。
 * @param initialScene 预览初始场景
 * @param initiallyExpanded 预览初始展开状态
 */
@Composable
private fun FloatingScreen(initialScene: FloatingScene = FloatingScene.Ai, initiallyExpanded: Boolean = false) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    AppScaffold(
        titleText = stringResource(R.string.floating_title),
        onBackClick = { if (expanded) expanded = false else navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        FloatingContent(padding, initialScene, expanded) { expanded = it }
    }
}

/**
 * 业务场景静态资源。
 * @param nameId 分段标题
 * @param title 面板标题
 * @param icon 模式图标
 * @param task 示例任务
 * @param status 运行中说明
 */
private enum class FloatingScene(val nameId: Int, val title: Int, val icon: Int, val task: Int, val status: Int) {
    /** AI 任务卡片。 */
    Ai(R.string.floating_ai, R.string.floating_ai_title, WorkspaceMode.AI.iconResId,
        R.string.floating_ai_task, R.string.floating_ai_status),

    /** 规则事件监控。 */
    Rule(R.string.floating_rule, R.string.floating_rule_title, WorkspaceMode.RULE.iconResId,
        R.string.floating_rule_task, R.string.floating_rule_status),

    /** 录制计时胶囊。 */
    Record(R.string.floating_record, R.string.floating_record_title, WorkspaceMode.RECORD.iconResId,
        R.string.floating_record_task, R.string.floating_record_status),
}

/**
 * 在同一舞台对比不同停靠策略和窗口形态。
 * @param padding 页面安全边距
 * @param initialScene 初始场景
 * @param expanded 当前展开状态
 * @param onExpandChange 展开状态变更
 */
@Composable
private fun FloatingContent(
    padding: PaddingValues,
    initialScene: FloatingScene,
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
) {
    var scene by rememberSaveable { mutableStateOf(initialScene) }
    var dock by rememberSaveable { mutableStateOf(FloatingDock.Inertia) }
    var slow by rememberSaveable { mutableStateOf(false) }
    var dim by rememberSaveable { mutableStateOf(true) }
    var tuck by rememberSaveable { mutableStateOf(true) }
    var bounds by rememberSaveable { mutableStateOf(false) }
    MiuixPageLazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "scene") {
            AppSegmentButton(
                items = FloatingScene.entries.map { stringResource(it.nameId) },
                selectedIndex = scene.ordinal,
                onSelectedIndexChange = {
                    onExpandChange(false)
                    scene = FloatingScene.entries[it]
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "stage") {
            Box(
                Modifier.fillMaxWidth().height(340.dp)
                    .clip(ShapeExtraLarge)
                    .background(AppColors.primary.copy(alpha = 0.055f))
                    .then(if (bounds) Modifier.border(SpaceDivider, AppColors.primary, ShapeExtraLarge) else Modifier),
            ) {
                if (!expanded) {
                    AppText(
                        text = stringResource(R.string.floating_hint),
                        modifier = Modifier.align(Alignment.TopCenter).padding(SpacePaddingLarge),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                var paused by rememberSaveable(scene) { mutableStateOf(false) }
                val recording = scene == FloatingScene.Record
                val elapsed = if (recording) recordingTime(paused) else ""
                val accent = if (recording) AppColors.error else AppColors.primary
                AppFloatingStage(
                    expanded = expanded,
                    onExpand = { onExpandChange(true) },
                    modifier = Modifier.fillMaxSize(),
                    dock = dock,
                    compactWidth = if (recording) FloatingBallSize * 2.5f else FloatingBallSize,
                    slow = slow,
                    dimWhenIdle = dim,
                    tuckWhenIdle = tuck,
                    compact = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CommonIcon(
                                resId = if (paused) CoreRes.drawable.ic_tabler_player_pause else scene.icon,
                                contentDescription = stringResource(scene.title),
                                tint = accent,
                            )
                            if (recording) AppText(elapsed, color = AppColors.onSurface, fontWeight = FontWeight.Medium)
                        }
                    },
                ) {
                    AppFloatingPanel(
                        title = stringResource(scene.title),
                        icon = scene.icon,
                        collapseLabel = stringResource(R.string.floating_collapse),
                        onCollapse = { onExpandChange(false) },
                        contentKey = scene to paused,
                        accent = accent,
                    ) {
                        val task = stringResource(scene.task)
                        AppText(if (recording) "$task · $elapsed" else task, color = AppColors.onSurface)
                        AppText(
                            text = stringResource(if (paused) R.string.floating_paused else scene.status),
                            level = AppTextLevel.SECONDARY,
                            color = AppColors.onSurfaceSecondary,
                        )
                        AppFloatingButton(
                            text = stringResource(if (paused) R.string.floating_resume else R.string.floating_pause),
                            onClick = { paused = !paused },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item(key = "dock") {
            AppPreferenceCategory(stringResource(R.string.floating_dock))
            AppSegmentButton(
                items = listOf(
                    stringResource(R.string.floating_free),
                    stringResource(R.string.floating_nearest),
                    stringResource(R.string.floating_inertia),
                ),
                selectedIndex = dock.ordinal,
                onSelectedIndexChange = { dock = FloatingDock.entries[it] },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "options") {
            AppCard {
                AppListGroup {
                    item(key = "slow") {
                        AppSwitchPreference(stringResource(R.string.motion_slow), slow, { slow = it })
                    }
                    item(key = "dim") {
                        AppSwitchPreference(stringResource(R.string.floating_idle), dim, { dim = it })
                    }
                    item(key = "tuck") {
                        AppSwitchPreference(
                            title = stringResource(R.string.floating_hide),
                            checked = tuck && dock != FloatingDock.Free,
                            onCheckedChange = { tuck = it },
                            enabled = dock != FloatingDock.Free,
                        )
                    }
                    item(key = "bounds") {
                        AppSwitchPreference(stringResource(R.string.floating_bounds), bounds, { bounds = it })
                    }
                }
            }
            AppText(
                text = stringResource(R.string.floating_note),
                modifier = Modifier.padding(vertical = SpaceVerticalMedium, horizontal = SpacePaddingLarge),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceSecondary,
            )
        }
    }
}

/**
 * 演示录制胶囊计时。
 * @param paused 是否暂停
 * @return 分秒格式的演示时长
 */
@Composable
private fun recordingTime(paused: Boolean): String {
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(paused) {
        while (!paused) {
            delay(1000)
            seconds++
        }
    }
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}

/** AI 面板预览。 */
@ScreenPreview
@Composable
private fun FloatingPreview() {
    AppTheme { FloatingScreen(initiallyExpanded = true) }
}

/** 规则监控深色预览。 */
@ScreenPreviewDark
@Composable
private fun FloatingPreviewDark() {
    AppTheme(darkTheme = true) { FloatingScreen(FloatingScene.Rule, true) }
}

/** 录制胶囊预览。 */
@ScreenPreview
@Composable
private fun FloatingRecordPreview() {
    AppTheme { FloatingScreen(FloatingScene.Record) }
}
