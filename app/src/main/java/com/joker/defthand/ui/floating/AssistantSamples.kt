package com.joker.defthand.ui.floating

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallMode
import com.joker.defthand.feature.ai.api.runtime.AiFloatingBallVoiceState
import com.joker.defthand.feature.ai.impl.component.AiFloatingBallCardActions
import com.joker.defthand.feature.ai.impl.component.AssistantPanel
import com.joker.defthand.feature.ai.impl.component.AssistantStage
import com.joker.defthand.feature.demo.api.R
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes.WindowScene
import kotlinx.coroutines.delay

/** 示例助手的任务阶段，与窗口是否展开相互独立。 */
private enum class Task {
    /** 等待输入。 */
    Idle,
    /** 运行中。 */
    Running,
    /** 暂停。 */
    Paused,
    /** 等待决定。 */
    Confirm,
    /** 模拟完成。 */
    Done,
    /** 主动停止。 */
    Stopped,
    /** 拒绝执行。 */
    Rejected,
}

/**
 * 演示按住说话、截图提问、任务控制和操作确认，全部使用静态数据。
 * @param scene 初始交互
 */
@Composable
internal fun BoxScope.AssistantSample(scene: WindowScene) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden) {
        Hint(stringResource(R.string.fx_closed), Alignment.Center)
        return
    }
    val request = stringResource(R.string.floating_ai_task)
    var task by rememberSaveable {
        mutableStateOf(
            when (scene) {
                WindowScene.Task -> Task.Running
                WindowScene.Confirm -> Task.Confirm
                else -> Task.Idle
            },
        )
    }
    var expanded by rememberSaveable { mutableStateOf(scene != WindowScene.Ball && scene != WindowScene.Voice) }
    var prompt by rememberSaveable { mutableStateOf(if (task == Task.Idle) "" else request) }
    var attached by rememberSaveable { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf(false) }
    var notice by remember { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    LaunchedEffect(notice) {
        if (notice != 0) {
            delay(2000)
            notice = 0
        }
    }
    val preview = LocalInspectionMode.current
    LaunchedEffect(finishing) {
        if (finishing) {
            delay(520)
            prompt = request
            task = Task.Running
            finishing = false
            expanded = true
        }
    }
    LaunchedEffect(task) {
        if (task == Task.Running && !preview) {
            delay(6000)
            task = Task.Confirm
        }
    }
    val status = when (task) {
        Task.Idle -> stringResource(R.string.fx_ask)
        Task.Running -> stringResource(R.string.floating_ai_status)
        Task.Paused -> stringResource(R.string.fx_paused)
        Task.Confirm -> stringResource(R.string.fx_confirm_action)
        Task.Done -> stringResource(R.string.fx_done)
        Task.Stopped -> stringResource(R.string.fx_stopped)
        Task.Rejected -> stringResource(R.string.fx_rejected)
    }
    val busy = task == Task.Running || task == Task.Paused || task == Task.Confirm
    val voiceVisible = listening || finishing || (preview && scene == WindowScene.Voice)
    if (!expanded && !voiceVisible && notice == 0 && !busy) Hint(stringResource(R.string.fx_voice_hint))
    val voice = AiFloatingBallVoiceState(
        mode = when {
            finishing -> AiFloatingBallMode.FINISHING
            voiceVisible -> AiFloatingBallMode.LISTENING
            notice != 0 -> AiFloatingBallMode.NOTICE
            else -> AiFloatingBallMode.IDLE
        },
        partial = request, level = 0.55f,
        message = if (notice == 0) "" else stringResource(notice),
    )
    AssistantStage(
        expanded, busy, task == Task.Paused, task == Task.Confirm, attached, listening && cancel,
        onExpand = { if (!finishing) expanded = true },
        onCollapse = { expanded = false }, voice = voice,
        modifier = Modifier.fillMaxSize(),
        hold = Modifier.sampleHold(
            onHold = { listening = true; cancel = it },
            onRelease = {
                listening = false
                if (it) notice = R.string.fx_canceled else finishing = true
            },
        ),
    ) {
        val picture = stringResource(R.string.fx_question)
        AssistantPanel(
            prompt, status, busy, task == Task.Paused, task == Task.Confirm, attached,
            actions = AiFloatingBallCardActions(
                onCollapse = { expanded = false },
                onHide = { hidden = true },
                onApprove = { task = Task.Done },
                onReject = { task = Task.Rejected },
                onStop = { task = Task.Stopped },
                onPause = { task = Task.Paused },
                onResume = { task = Task.Running },
                onCaptureScreen = { attached = true },
                onClearImage = { attached = false },
                onOpenApp = { expanded = false; notice = R.string.fx_opened },
                onSubmit = { draft ->
                    val message = draft.ifBlank { picture }
                    prompt = if (busy) "$prompt\n$message" else message
                    task = Task.Running
                    attached = false
                },
            ),
        )
    }
}
