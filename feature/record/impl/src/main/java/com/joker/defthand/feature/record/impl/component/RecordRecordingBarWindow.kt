package com.joker.defthand.feature.record.impl.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.feature.record.api.state.RecordMacroState
import kotlinx.coroutines.delay

/** 计时刷新间隔。 */
private const val TIMER_TICK_MILLIS = 500L


/**
 * 录制条。
 *
 * 录制过程中浮在其他应用上层，实时展示自第一次操作起的录制时长，提供取消、重录与保存操作；
 * 自身不做拖动，由承载它的全屏采集窗口负责拖动。
 *
 * @param onCancel 取消录制
 * @param onRestart 重录
 * @param onSave 保存并进入命名
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordRecordingBarWindow(
    onCancel: () -> Unit,
    onRestart: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recording by RecordMacroState.recordingFlow.collectAsState()
    val startedAt = recording?.startedAtMillis ?: 0L

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(startedAt) {
        while (true) {
            // 计时从第一次操作开始，尚未操作时保持 00:00
            elapsedSeconds = RecordMacroState.recordingElapsedMillis(System.currentTimeMillis()) / 1000L
            delay(TIMER_TICK_MILLIS)
        }
    }

    RecordBarLayout(
        elapsedSeconds = elapsedSeconds,
        onCancel = onCancel,
        onRestart = onRestart,
        onSave = onSave,
        modifier = modifier,
    )
}

/**
 * 录制条布局。
 *
 * 抽出布局以便真实内容与预览共用，避免两处重复拼装。
 *
 * @param elapsedSeconds 自第一次操作起的录制秒数
 * @param onCancel 取消录制
 * @param onRestart 重录
 * @param onSave 保存并进入命名
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun RecordBarLayout(
    elapsedSeconds: Long,
    onCancel: () -> Unit,
    onRestart: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.height(SizeIconButton)
            .padding(horizontal = SpaceHorizontalSmall),
        contentAlignment = Alignment.Center,
    ) {
        RecordingBar(elapsedSeconds.toInt(), onCancel, onRestart, onSave)
    }
}

/** 录制条静态预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun RecordRecordingBarWindowPreview() {
    AppTheme {
        RecordBarLayout(elapsedSeconds = 12L, onCancel = {}, onRestart = {}, onSave = {})
    }
}
