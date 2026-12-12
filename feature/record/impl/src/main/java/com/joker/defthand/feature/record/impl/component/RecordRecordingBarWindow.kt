package com.joker.defthand.feature.record.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.record.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.service.window.WindowPalette
import com.joker.defthand.core.service.window.windowAccent
import com.joker.defthand.feature.record.api.state.RecordMacroState
import kotlinx.coroutines.delay
import com.joker.defthand.feature.record.api.R as RecordRes
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface

/** 计时刷新间隔。 */
private const val TIMER_TICK_MILLIS = 500L

/** 录制状态指示点颜色。 */
private val RecordingDotColor = Color(0xFFEF4444)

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
private fun RecordBarLayout(
    elapsedSeconds: Long,
    onCancel: () -> Unit,
    onRestart: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = windowAccent()
    Row(
        modifier = modifier
            .squircleSurface(
                color = WindowPalette.surface,
                cornerRadius = 12.dp,
            )
            .squircleBorder(
                width = 1.dp,
                color = WindowPalette.border,
                cornerRadius = 12.dp,
            )
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 录制状态指示点
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(RecordingDotColor),
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        AppText(
            text = stringResource(RecordRes.string.record_bar_recording),
            color = WindowPalette.onSurface,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        AppText(
            text = formatDuration(elapsedSeconds),
            color = accent,
            style = AppTextStyles.body1.copy(fontSize = 13.sp),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalMedium))
        RecordActionButton(
            label = stringResource(RecordRes.string.record_bar_cancel),
            containerColor = WindowPalette.card,
            contentColor = Color.White,
            onClick = onCancel,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        RecordActionButton(
            label = stringResource(RecordRes.string.record_bar_restart),
            containerColor = WindowPalette.card,
            contentColor = Color.White,
            onClick = onRestart,
        )
        Spacer(modifier = Modifier.width(SpaceHorizontalSmall))
        RecordActionButton(
            label = stringResource(RecordRes.string.record_bar_save),
            containerColor = accent,
            contentColor = Color.White,
            onClick = onSave,
        )
    }
}

/**
 * 把秒数格式化为分秒文本。
 *
 * @param seconds 总秒数
 * @return `mm:ss` 文本
 * @author Joker.X
 */
private fun formatDuration(seconds: Long): String {
    val minutes = seconds / 60
    val remainSeconds = seconds % 60
    return "%02d:%02d".format(minutes, remainSeconds)
}

/**
 * 录制条窗口深色预览。
 *
 * 悬浮窗外观固定为深色，只提供深色预览；渲染静态布局，不读取进程级录制状态。
 *
 * @author Joker.X
 */
@ComponentPreviewDark
@Composable
private fun RecordRecordingBarWindowPreviewDark() {
    AppTheme(darkTheme = true) {
        RecordBarLayout(elapsedSeconds = 12L, onCancel = {}, onRestart = {}, onSave = {})
    }
}
