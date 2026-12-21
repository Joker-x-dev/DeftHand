package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTablet
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTabletDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerSource
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraft
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskEditorField
import com.joker.defthand.feature.ai.impl.preview.ScheduledTaskPreviewData
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskDetailUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTasksUiState

/**
 * 定时任务列表页浅色预览：有任务与待处理的授权提示。
 */
@ScreenPreview
@Composable
private fun ScheduledTasksScreenPreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = listOf(ScheduledTaskPreviewData.evening, ScheduledTaskPreviewData.watcher, ScheduledTaskPreviewData.paused),
            activeTaskIds = setOf("watcher"),
            health = ScheduledTaskPreviewData.healthIssues,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页深色预览：空任务列表。
 */
@ScreenPreviewDark
@Composable
private fun ScheduledTasksScreenEmptyDarkPreview() {
    AppTheme(darkTheme = true) {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = emptyList(),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthOk,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页浅色预览：空任务列表，核对空态卡片与相邻区块标题间距。
 */
@ScreenPreview
@Composable
private fun ScheduledTasksScreenEmptyPreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = emptyList(),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthOk,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页窄屏预览：空态长说明在 320dp 宽度下的换行与卡片留白。
 */
@Preview(name = "Empty Narrow", showBackground = true, widthDp = 320, heightDp = 720)
@Composable
private fun ScheduledTasksScreenEmptyNarrowPreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = emptyList(),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthOk,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页多设备预览：手机、折叠屏与平板下的任务列表。
 */
@ScreenPreviewMultiDevice
@Composable
private fun ScheduledTasksScreenMultiDevicePreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = listOf(ScheduledTaskPreviewData.evening, ScheduledTaskPreviewData.watcher, ScheduledTaskPreviewData.paused),
            activeTaskIds = setOf("watcher"),
            health = ScheduledTaskPreviewData.healthOk,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页浅色预览：加载阶段。
 */
@ScreenPreview
@Composable
private fun ScheduledTasksScreenLoadingPreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Loading,
            tasks = emptyList(),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthOk,
        )
    }
}

/**
 * 定时任务列表页浅色预览：读取失败。
 */
@ScreenPreview
@Composable
private fun ScheduledTasksScreenErrorPreview() {
    AppTheme {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Error,
            tasks = emptyList(),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthOk,
        )
    }
}

/**
 * 定时任务详情页浅色预览：启用任务与运行时间线。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskDetailScreenPreview() {
    AppTheme {
        ScheduledTaskDetailScreen(
            uiState = ScheduledTaskDetailUiState.Success,
            task = ScheduledTaskPreviewData.evening,
            runs = ScheduledTaskPreviewData.runs,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务详情页深色预览：任务运行中。
 */
@ScreenPreviewDark
@Composable
private fun ScheduledTaskDetailScreenRunningDarkPreview() {
    AppTheme(darkTheme = true) {
        ScheduledTaskDetailScreen(
            uiState = ScheduledTaskDetailUiState.Success,
            task = ScheduledTaskPreviewData.watcher,
            runs = listOf(
                ScheduledTaskRun(
                    id = "live",
                    taskId = "watcher",
                    triggerSource = ScheduledTaskTriggerSource.SCHEDULE,
                    scheduledForAt = ScheduledTaskPreviewData.NOW,
                    startedAt = ScheduledTaskPreviewData.NOW,
                    status = ScheduledTaskRunStatus.RUNNING,
                    summary = "",
                    modelLabel = "DeepSeek / deepseek-chat",
                ),
            ),
            isRunning = true,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务详情页多设备预览：手机、折叠屏与平板下的任务详情。
 */
@ScreenPreviewMultiDevice
@Composable
private fun ScheduledTaskDetailScreenMultiDevicePreview() {
    AppTheme {
        ScheduledTaskDetailScreen(
            uiState = ScheduledTaskDetailUiState.Success,
            task = ScheduledTaskPreviewData.paused,
            runs = ScheduledTaskPreviewData.runs,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务详情页浅色预览：任务不存在。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskDetailScreenMissingPreview() {
    AppTheme {
        ScheduledTaskDetailScreen(
            uiState = ScheduledTaskDetailUiState.NotFound,
            task = null,
            runs = emptyList(),
        )
    }
}

/**
 * 定时任务编辑页浅色预览：新建工作日早间摘要。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskEditorScreenPreview() {
    AppTheme {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.Ready,
            draft = ScheduledTaskPreviewData.dailyDraft,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务编辑页深色预览：Cron 监控任务与安静时段。
 */
@ScreenPreviewDark
@Composable
private fun ScheduledTaskEditorScreenDarkPreview() {
    AppTheme(darkTheme = true) {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.Ready,
            draft = ScheduledTaskPreviewData.watcherDraft,
            isEditing = true,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务编辑页浅色预览：字段错误提示。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskEditorScreenNoticePreview() {
    AppTheme {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.Ready,
            draft = ScheduledTaskPreviewData.dailyDraft.copy(prompt = ""),
            errors = mapOf(ScheduledTaskEditorField.Prompt to "请输入任务要执行的指令"),
            saving = false,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务编辑页浅色预览：任务不存在。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskEditorScreenMissingPreview() {
    AppTheme {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.NotFound,
            draft = ScheduledTaskDraft(),
            isEditing = true,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务编辑页多设备预览：手机与平板下的表单。
 */
@ScreenPreviewPhoneAndTablet
@Composable
private fun ScheduledTaskEditorScreenPhoneAndTabletPreview() {
    AppTheme {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.Ready,
            draft = ScheduledTaskPreviewData.watcherDraft,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务编辑页浅色预览：编辑已有任务时的标题与回填草稿。
 */
@ScreenPreview
@Composable
private fun ScheduledTaskEditorScreenEditPreview() {
    AppTheme {
        ScheduledTaskEditorScreen(
            uiState = ScheduledTaskEditorUiState.Ready,
            draft = ScheduledTaskPreviewData.watcherDraft,
            isEditing = true,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}

/**
 * 定时任务列表页深色预览：手机与平板。
 */
@ScreenPreviewPhoneAndTabletDark
@Composable
private fun ScheduledTasksScreenPhoneAndTabletDarkPreview() {
    AppTheme(darkTheme = true) {
        ScheduledTasksScreen(
            uiState = ScheduledTasksUiState.Success,
            tasks = listOf(ScheduledTaskPreviewData.evening, ScheduledTaskPreviewData.watcher),
            activeTaskIds = emptySet(),
            health = ScheduledTaskPreviewData.healthIssues,
            nowMs = ScheduledTaskPreviewData.NOW,
        )
    }
}
