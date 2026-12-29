package com.joker.defthand.ui.floating

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene
import com.joker.defthand.feature.record.impl.component.MacroFields
import com.joker.defthand.feature.record.impl.component.MacroManagementPanel
import com.joker.defthand.feature.record.impl.component.MacroSavePanel
import com.joker.defthand.feature.record.impl.component.MacroShortcut
import com.joker.defthand.feature.record.impl.component.MacroStage
import com.joker.defthand.feature.record.impl.component.RecordBarLayout
import kotlinx.coroutines.delay

/** 管理、编辑、录制和保存之间的互斥状态。 */
private enum class Mode {
    /** 分类列表。 */
    List,
    /** 宏详情。 */
    Detail,
    /** 操作采集。 */
    Recording,
    /** 保存前命名。 */
    Naming,
}

/**
 * 从不同入口进入同一套宏管理流程。
 * @param scene 初始场景
 * @param initialTab 编辑器初始标签页
 */
@Composable
internal fun BoxScope.MacroSample(scene: WindowScene, initialTab: Int = 0) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    val first = stringResource(R.string.fx_checkin)
    val second = stringResource(R.string.fx_reward)
    var macros by remember { mutableStateOf(listOf(MacroFields(first, 1), MacroFields(second, 2))) }
    var tab by remember { mutableIntStateOf(initialTab) }
    var selected by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(true) }
    var mode by remember {
        mutableStateOf(
            when (scene) {
                WindowScene.Detail -> Mode.Detail
                WindowScene.Recording -> Mode.Recording
                else -> Mode.List
            },
        )
    }
    val game = stringResource(R.string.fx_game)
    val work = stringResource(R.string.fx_work)
    var groups by remember { mutableStateOf(listOf(game, work)) }
    val categories = listOf(stringResource(R.string.fx_ungrouped)) + groups
    val recording = mode == Mode.Recording
    // 返回面板时保留录制条作为过渡起点，普通最小化使用独立的圆形入口。
    var showBar by remember { mutableStateOf(recording) }
    var points by remember { mutableStateOf(emptyList<Offset>()) }
    var seconds by remember { mutableIntStateOf(0) }
    if (recording) {
        RecordingCanvas(points, onPoint = { points = points + it })
        LaunchedEffect(points.isNotEmpty()) {
            while (points.isNotEmpty()) {
                delay(1000)
                seconds++
            }
        }
    }
    if (!expanded) Hint(stringResource(R.string.fx_restore))
    // 管理面板和录制条共用窗口位置，收起时保留列表供裁剪动画绘制。
    MacroStage(
        expanded = expanded && !recording, onExpand = { expanded = true },
        onMinimize = { showBar = false; expanded = false }, saving = mode == Mode.Naming,
        detail = mode == Mode.Detail, tab = tab,
        recordingBar = if (!showBar) null else {
            {
                RecordBarLayout(
                    elapsedSeconds = seconds.toLong(),
                    onCancel = { mode = Mode.List },
                    onRestart = { points = emptyList(); seconds = 0 },
                    onSave = { mode = Mode.Naming },
                )
            }
        },
    ) {
        if (mode == Mode.Naming) {
            MacroSavePanel(
                suggestedName = "",
                categories = categories.mapIndexed { index, label -> index.toString() to label },
                onAdd = { groups = groups + it; groups.size.toString() },
                onCancel = { mode = Mode.List },
                onSave = { value, id ->
                    macros = macros + MacroFields(value, id.toInt(), enabled = false)
                    filter = id.toInt()
                    mode = Mode.List
                },
            )
            return@MacroStage
        }
        val current = macros.getOrNull(selected)?.takeIf { mode == Mode.Detail }
        MacroManagementPanel(
            macros, categories, filter, current, current?.let { selected.toString() }, tab,
            onTab = { tab = it }, onSelect = { filter = it },
            onAddGroup = { value ->
                groups = groups + value
                if (current == null) filter = groups.size else {
                    macros = macros.toMutableList().apply { set(selected, current.copy(category = groups.size)) }
                }
            },
            onChange = { value -> macros = macros.toMutableList().apply { set(selected, value) } },
            onBack = { mode = Mode.List },
            onDelete = {
                mode = Mode.List
                macros = macros.filterIndexed { i, _ -> i != selected }
            },
            onOpen = { selected = it; mode = Mode.Detail },
            onRecord = {
                points = emptyList()
                seconds = 0
                showBar = true
                mode = Mode.Recording
            },
            onMinimize = { showBar = false; expanded = false },
            onExit = { hidden = true },
        )
    }
}

/**
 * 录制触点预览。
 * @param points 触摸轨迹
 * @param onPoint 空白区点击
 */
@Composable
private fun BoxScope.RecordingCanvas(points: List<Offset>, onPoint: (Offset) -> Unit) {
    val color = AppColors.primary
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures { point -> onPoint(point) }
    }) {
        points.zipWithNext().forEach { (from, to) -> drawLine(color, from, to, 2.dp.toPx()) }
        points.forEach { drawCircle(color, 5.dp.toPx(), it) }
    }
    Hint(if (points.isNotEmpty()) stringResource(R.string.fx_actions) + " · " + points.size else stringResource(R.string.fx_tap_area))
}

/** 多个快捷键共用回放状态，点按当前按键可中断。 */
@Composable
internal fun BoxScope.ShortcutSample() {
    var playing by remember { mutableIntStateOf(-1) }
    val names = listOf(stringResource(R.string.fx_checkin), stringResource(R.string.fx_reward))
    LaunchedEffect(playing) {
        if (playing >= 0) {
            delay(3200)
            playing = -1
        }
    }
    Hint(if (playing < 0) stringResource(R.string.fx_play_hint) else stringResource(R.string.fx_playing) + " · " + names[playing])
    names.forEachIndexed { index, label ->
        val active = playing == index
        MacroShortcut(
            label, active, onClick = { playing = if (active) -1 else index },
            modifier = Modifier.fillMaxSize(),
            initialPosition = if (index == 0) Offset(0.15f, 0.32f) else Offset(0.85f, 0.68f),
        )
    }
}
