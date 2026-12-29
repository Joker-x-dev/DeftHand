package com.joker.defthand.ui.floating

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.ui.component.floating.AppFloatingButton
import com.joker.defthand.core.ui.component.floating.FloatingButtonTone
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.rule.impl.component.ActivityOverlayWindow
import com.joker.defthand.feature.rule.impl.component.EventOverlayWindow
import com.joker.defthand.feature.rule.impl.component.SnapshotStage
import com.joker.defthand.feature.rule.impl.component.previewEvents
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 快照采集期间撤去可见内容，采集成功后恢复原位置，长按关闭。
 * @param connected 初始服务连接状态
 */
@Composable
internal fun BoxScope.SnapshotSample(connected: Boolean = true) {
    var closed by rememberSaveable { mutableStateOf(false) }
    var ready by rememberSaveable { mutableStateOf(connected) }
    var capturing by remember { mutableStateOf(false) }
    var saved by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    if (closed) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    Hint(
        when {
            !ready -> stringResource(R.string.fx_unavailable)
            saved > 0 -> stringResource(R.string.fx_saved) + " · " + saved
            else -> stringResource(R.string.fx_snapshot_hint)
        },
    )
    SnapshotStage(
        running = ready,
        hidden = capturing,
        gesture = Modifier.sampleHold({}, { closed = true }),
        onCapture = {
            if (ready && !capturing) scope.launch {
                capturing = true
                delay(450)
                saved++
                capturing = false
            }
        },
    )
    AppFloatingButton(
        if (ready) stringResource(R.string.fx_disconnect) else stringResource(R.string.fx_connect),
        { ready = !ready },
        Modifier.align(Alignment.BottomCenter).padding(SpacePaddingSmall),
        tone = FloatingButtonTone.Secondary,
    )
}

/**
 * 实时界面信息与精简态共享相同的数据源，模拟切换顶层页面。
 * @param hasAccess 初始读取权限
 * @param minimized 是否从精简态开始
 */
@Composable
internal fun BoxScope.ActivitySample(hasAccess: Boolean = true, minimized: Boolean = false) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    var expanded by rememberSaveable { mutableStateOf(!minimized) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var authorized by rememberSaveable { mutableStateOf(hasAccess) }
    val activity = listOf(".MainActivity", ".SettingsActivity", ".DetailActivity")[page]
    val app = if (page == 1) "com.android.settings" else "com.example.reader"
    ActivityOverlayWindow(
        !expanded, authorized, app, activity,
        onMinimize = { expanded = false }, onClose = { hidden = true },
        onExpand = { expanded = true }, systemWindow = false,
    )
    Row(
        Modifier.align(Alignment.BottomCenter).padding(SpacePaddingSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        AppFloatingButton(stringResource(R.string.fx_next_page), { page = (page + 1) % 3 }, enabled = authorized)
        AppFloatingButton(
            if (authorized) stringResource(R.string.fx_revoke) else stringResource(R.string.fx_grant),
            { authorized = !authorized }, tone = FloatingButtonTone.Secondary,
        )
    }
}

/**
 * 事件计数独立于展开态，浏览历史时冻结列表并累计未读数量。
 * @param initialCount 初始事件总数
 * @param minimized 是否从精简态开始
 */
@Composable
internal fun BoxScope.EventsSample(initialCount: Int = 4, minimized: Boolean = false) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    var expanded by rememberSaveable { mutableStateOf(!minimized) }
    var count by rememberSaveable { mutableIntStateOf(initialCount) }
    val preview = LocalInspectionMode.current
    val examples = remember { previewEvents() }
    LaunchedEffect(preview) {
        while (!preview) {
            delay(1800)
            count++
        }
    }
    if (!expanded) Hint(stringResource(R.string.fx_events_hint))
    val events = remember(count) {
        (maxOf(0, count - 200) until count).map { examples[it % examples.size].copy(id = it.toLong()) }
    }
    EventOverlayWindow(
        events, !expanded, hasAuth = true,
        onMinimize = { expanded = false }, onClose = { hidden = true }, onClear = { count = 0 },
        onExpand = { expanded = true }, systemWindow = false,
    )
}
