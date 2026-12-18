package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskDetailUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTaskDetailViewModel
import java.time.Instant
import java.time.ZoneId

/**
 * 定时任务详情页路由入口。
 *
 * 收集任务与运行时间线，承载导航、立即试跑、停止与删除动作；点击已归档运行打开对应会话。
 */
@Composable
internal fun ScheduledTaskDetailRoute(
    navKey: AiRoutes.ScheduledTaskDetail,
    viewModel: ScheduledTaskDetailViewModel = hiltViewModel<ScheduledTaskDetailViewModel, ScheduledTaskDetailViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 收集页面加载阶段
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 收集当前任务
    val task by viewModel.task.collectAsStateWithLifecycle()
    // 收集运行时间线
    val runs by viewModel.runs.collectAsStateWithLifecycle()
    // 收集正在运行的任务标识
    val activeIds by viewModel.activeTaskIds.collectAsStateWithLifecycle()
    ScheduledTaskDetailScreen(
        uiState = uiState,
        task = task,
        runs = runs,
        // 当前任务处于运行中：任务快照存在且标识属于活动运行集合
        isRunning = task != null && task?.id in activeIds,
        onEdit = { AiNavigator.toScheduledTaskEditor(taskId = navKey.taskId) },
        onToggle = viewModel::setEnabled,
        onRunNow = viewModel::runNow,
        onStop = viewModel::stop,
        onClearMemo = viewModel::clearMemo,
        onDelete = viewModel::delete,
        onOpenRun = { run ->
            val key = run.archiveConversationKey
            if (!key.isNullOrBlank()) AiNavigator.openArchivedConversation(key)
        },
    )
}

/**
 * 详情页骨架。
 *
 * 按阶段展示加载、任务缺失空态或正文；删除与清空记事本确认弹层由正文承载。
 *
 * @param uiState 页面阶段
 * @param task 当前任务，缺失阶段为空
 * @param runs 运行时间线，最新在前
 * @param isRunning 当前任务是否有运行进行中
 * @param onEdit 进入编辑页回调
 * @param onToggle 切换任务启用状态回调
 * @param onRunNow 立即试跑回调
 * @param onStop 停止正在运行的任务回调
 * @param onClearMemo 清空任务记事本回调
 * @param onDelete 删除任务回调
 * @param onOpenRun 打开运行归档回调
 * @param nowMs 计算相对触发时间的基准时刻
 */
@Composable
internal fun ScheduledTaskDetailScreen(
    uiState: ScheduledTaskDetailUiState,
    task: ScheduledTask?,
    runs: List<ScheduledTaskRun>,
    isRunning: Boolean = false,
    onEdit: () -> Unit = {},
    onToggle: (Boolean) -> Unit = {},
    onRunNow: () -> Unit = {},
    onStop: () -> Unit = {},
    onClearMemo: () -> Unit = {},
    onDelete: () -> Unit = {},
    onOpenRun: (ScheduledTaskRun) -> Unit = {},
    nowMs: Long = System.currentTimeMillis(),
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_scheduled_ui_detail_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        when {
            uiState == ScheduledTaskDetailUiState.Loading -> PageLoading()
            uiState == ScheduledTaskDetailUiState.NotFound || task == null -> EmptyError(
                message = AiImplRes.string.ai_scheduled_ui_detail_missing,
                subtitle = AiImplRes.string.ai_scheduled_ui_detail_missing_summary,
                retryButtonText = AiImplRes.string.ai_scheduled_ui_back,
                onRetryClick = { navigateBack() },
            )
            else -> ScheduledTaskDetailContent(
                contentPadding = padding,
                task = task,
                runs = runs,
                isRunning = isRunning,
                onEdit = onEdit,
                onToggle = onToggle,
                onRunNow = onRunNow,
                onStop = onStop,
                onClearMemo = onClearMemo,
                onDelete = onDelete,
                onOpenRun = onOpenRun,
                nowMs = nowMs,
            )
        }
    }
}

/**
 * 详情正文。
 *
 * 依次展示任务配置、允许能力、任务记事本与运行时间线；底部提供试跑或停止以及删除操作。
 *
 * @param contentPadding Scaffold 提供的页面内边距
 * @param task 已存在的定时任务
 * @param runs 运行时间线，最新在前
 * @param isRunning 当前任务是否有运行进行中
 * @param onEdit 进入编辑页回调
 * @param onToggle 切换任务启用状态回调
 * @param onRunNow 立即试跑回调
 * @param onStop 停止正在运行的任务回调
 * @param onClearMemo 清空任务记事本回调
 * @param onDelete 删除任务回调
 * @param onOpenRun 打开运行归档回调
 * @param nowMs 计算相对触发时间的基准时刻
 */
@Composable
private fun ScheduledTaskDetailContent(
    contentPadding: PaddingValues,
    task: ScheduledTask,
    runs: List<ScheduledTaskRun>,
    isRunning: Boolean,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onStop: () -> Unit,
    onClearMemo: () -> Unit,
    onDelete: () -> Unit,
    onOpenRun: (ScheduledTaskRun) -> Unit,
    nowMs: Long,
) {
    // 定时任务文案解析入口
    val texts = remember { ScheduledTaskTexts.default() }
    // 设备当前时区，用于排期摘要与运行时间展示
    val zone = remember { ZoneId.systemDefault() }
    // 删除任务确认弹层是否可见
    var confirmDelete by remember { mutableStateOf(false) }
    // 清空任务记事本确认弹层是否可见
    var confirmClearMemo by remember { mutableStateOf(false) }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "header") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SpacePaddingLarge),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AppText(
                            text = task.name,
                            level = AppTextLevel.SUBTITLE,
                            color = AppColors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (isRunning) {
                            AppTag(text = stringResource(AiImplRes.string.ai_scheduled_ui_running), tone = AppTagTone.PRIMARY)
                        } else if (task.autoDisabledReason != null) {
                            AppTag(text = stringResource(AiImplRes.string.ai_scheduled_ui_task_paused), tone = AppTagTone.WARNING)
                        }
                    }
                    if (task.autoDisabledReason != null) {
                        AppText(
                            text = task.autoDisabledReason.orEmpty(),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.error,
                        )
                    }
                    AppText(
                        text = stringResource(
                            AiImplRes.string.ai_scheduled_ui_detail_next_run,
                        ) + ": " + ScheduledTaskScheduleCalculator.formatNextRunLabel(task.nextRunAt, nowMs, zone, texts),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurface,
                    )
                    if (isRunning) {
                        AppText(
                            text = stringResource(AiImplRes.string.ai_scheduled_ui_detail_running_now),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.primary,
                        )
                    }
                    AppRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.End),
                    ) {
                        AppTextButton(text = stringResource(AiImplRes.string.ai_scheduled_ui_edit), onClick = onEdit)
                        if (isRunning) {
                            AppButton(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_stop),
                                onClick = onStop,
                                style = AppButtonStyle.OUTLINED,
                            )
                        } else {
                            AppButton(text = stringResource(AiImplRes.string.ai_scheduled_ui_run_now), onClick = onRunNow)
                        }
                    }
                }
            }
        }
        item(key = "enable") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_task_enabled),
                            checked = task.enabled,
                            onCheckedChange = onToggle,
                        )
                    }
                }
            }
        }
        item(key = "schedule_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_detail_schedule)
        }
        item(key = "schedule") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppBasicComponent(
                            title = ScheduledTaskScheduleCalculator.describeSchedule(task.schedule, zone, texts),
                            summary = stringResource(
                                AiImplRes.string.ai_scheduled_ui_detail_zone,
                                task.schedule.timezoneId.takeIf { it.isNotBlank() }
                                    ?: stringResource(AiImplRes.string.ai_scheduled_ui_zone_follow_device),
                            ),
                        )
                    }
                    item {
                        AppBasicComponent(
                            title = stringResource(
                                AiImplRes.string.ai_scheduled_ui_detail_misfire,
                                if (task.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) {
                                    stringResource(AiImplRes.string.ai_scheduled_ui_misfire_catchup, task.misfireWindowMinutes)
                                } else {
                                    stringResource(AiImplRes.string.ai_scheduled_ui_misfire_skip)
                                },
                            ),
                            summary = if (task.quietHours.enabled) {
                                stringResource(
                                    AiImplRes.string.ai_scheduled_ui_detail_quiet,
                                    ScheduledTaskScheduleCalculator.formatHourMinute(task.quietHours.startHour, task.quietHours.startMinute) +
                                        " – " + ScheduledTaskScheduleCalculator.formatHourMinute(task.quietHours.endHour, task.quietHours.endMinute),
                                )
                            } else {
                                stringResource(AiImplRes.string.ai_scheduled_ui_detail_quiet, stringResource(AiImplRes.string.ai_scheduled_ui_quiet_off))
                            },
                        )
                    }
                    item {
                        AppBasicComponent(
                            title = stringResource(
                                AiImplRes.string.ai_scheduled_ui_detail_model,
                                task.modelId?.takeIf { it.isNotBlank() }
                                    ?: stringResource(AiImplRes.string.ai_scheduled_ui_model_follow_default),
                            ),
                            summary = listOf(
                                stringResource(
                                    AiImplRes.string.ai_scheduled_ui_detail_thinking,
                                    task.reasoningEffort?.takeIf { it.isNotBlank() }
                                        ?: stringResource(AiImplRes.string.ai_scheduled_ui_thinking_follow_default),
                                ),
                                stringResource(AiImplRes.string.ai_scheduled_ui_detail_timeout, task.timeoutSeconds),
                            ).joinToString(" · "),
                        )
                    }
                    item {
                        AppBasicComponent(
                            title = stringResource(
                                AiImplRes.string.ai_scheduled_ui_detail_delivery,
                                stringResource(deliveryLabel(task)),
                            ),
                            summary = stringResource(
                                AiImplRes.string.ai_scheduled_ui_detail_session,
                                stringResource(
                                    when (task.sessionMode.wireValue) {
                                        "dedicated" -> AiApiRes.string.ai_scheduled_session_mode_dedicated_label
                                        else -> AiApiRes.string.ai_scheduled_session_mode_isolated_label
                                    },
                                ),
                            ) + " · " + stringResource(
                                if (task.showRunningNotification) {
                                    AiImplRes.string.ai_scheduled_ui_progress_on
                                } else {
                                    AiImplRes.string.ai_scheduled_ui_progress_off
                                },
                            ),
                        )
                    }
                }
            }
        }
        item(key = "caps_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_detail_capabilities)
        }
        item(key = "caps") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppColumn(
                    modifier = Modifier.padding(SpacePaddingMedium),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_browser, task.capabilities.browserTools)
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_device_read, task.capabilities.deviceReadTools)
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_device_action, task.capabilities.deviceActionTools)
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_terminal, task.capabilities.terminalTools)
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_mcp, task.capabilities.mcpTools)
                    CapabilityLine(AiImplRes.string.ai_scheduled_ui_cap_gui, task.capabilities.guiTools)
                }
            }
        }
        item(key = "memo_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_detail_memo)
        }
        item(key = "memo") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SpacePaddingMedium),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppText(
                        text = task.memo.ifBlank { stringResource(AiImplRes.string.ai_scheduled_ui_memo_empty) },
                        level = AppTextLevel.SECONDARY,
                        color = if (task.memo.isBlank()) AppColors.onSurfaceVariantSummary else AppColors.onSurface,
                        maxLines = 12,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (task.memo.isNotBlank()) {
                        AppRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_memo_clear),
                                onClick = { confirmClearMemo = true },
                            )
                        }
                    }
                }
            }
        }
        item(key = "runs_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_detail_runs)
        }
        if (runs.isEmpty()) {
            item(key = "runs_empty") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_scheduled_ui_runs_empty),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(SpacePaddingLarge),
                    )
                }
            }
        } else {
            items(count = runs.size, key = { index -> runs[index].id }) { index ->
                val run = runs[index]
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = run.summary.ifBlank {
                            stringResource(
                                when (run.status) {
                                    ScheduledTaskRunStatus.RUNNING -> AiApiRes.string.ai_scheduled_status_running
                                    ScheduledTaskRunStatus.NO_CHANGE -> AiApiRes.string.ai_scheduled_run_no_change_summary
                                    ScheduledTaskRunStatus.SKIPPED -> AiApiRes.string.ai_scheduled_status_skipped
                                    ScheduledTaskRunStatus.CANCELLED -> AiApiRes.string.ai_scheduled_run_cancelled_summary
                                    ScheduledTaskRunStatus.TIMEOUT -> AiApiRes.string.ai_scheduled_status_timeout
                                    ScheduledTaskRunStatus.FAILED -> AiApiRes.string.ai_scheduled_status_failed
                                    else -> AiApiRes.string.ai_scheduled_run_completed_summary
                                },
                            )
                        },
                        summary = runMeta(run, nowMs, zone),
                        endActions = {
                            RunStatusTag(run.status)
                        },
                        startAction = {
                            // 状态点使用标签文字色占位，运行结果由右侧状态标签表达
                        },
                        bottomAction = if (!run.archiveConversationKey.isNullOrBlank()) {
                            {
                                AppRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    AppTextButton(
                                        text = stringResource(
                                            if (run.status == ScheduledTaskRunStatus.RUNNING) {
                                                AiImplRes.string.ai_scheduled_ui_run_open_live
                                            } else {
                                                AiImplRes.string.ai_scheduled_ui_run_open
                                            },
                                        ),
                                        onClick = { onOpenRun(run) },
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        item(key = "delete") {
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                AppButton(
                    text = stringResource(AiImplRes.string.ai_scheduled_ui_delete),
                    onClick = { confirmDelete = true },
                    style = AppButtonStyle.OUTLINED,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    AppConfirmDialog(
        show = confirmDelete,
        onDismissRequest = { confirmDelete = false },
        title = task.name,
        summary = stringResource(AiImplRes.string.ai_scheduled_ui_delete_confirm),
        destructive = true,
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_cancel),
                onClick = { confirmDelete = false },
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_delete),
                onClick = {
                    confirmDelete = false
                    onDelete()
                },
            ),
        ),
    )
    AppConfirmDialog(
        show = confirmClearMemo,
        onDismissRequest = { confirmClearMemo = false },
        title = stringResource(AiImplRes.string.ai_scheduled_ui_memo_clear),
        summary = stringResource(AiImplRes.string.ai_scheduled_ui_memo_clear_confirm),
        actions = listOf(
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_cancel),
                onClick = { confirmClearMemo = false },
            ),
            AppDialogAction(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_confirm),
                onClick = {
                    confirmClearMemo = false
                    onClearMemo()
                },
            ),
        ),
    )
}

/** 能力是否允许的单行展示。 */
@Composable
private fun CapabilityLine(labelRes: Int, allowed: Boolean) {
    AppRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppText(
            text = stringResource(labelRes),
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurface,
            modifier = Modifier.weight(1f),
        )
        AppTag(
            text = stringResource(if (allowed) AiImplRes.string.ai_scheduled_ui_allowed else AiImplRes.string.ai_scheduled_ui_cap_off),
            tone = if (allowed) AppTagTone.SUCCESS else AppTagTone.NEUTRAL,
        )
    }
}

/** 交付模式对应文案。 */
private fun deliveryLabel(task: ScheduledTask): Int = when (task.deliveryMode.wireValue) {
    "on_change" -> AiImplRes.string.ai_scheduled_ui_delivery_on_change
    "silent" -> AiImplRes.string.ai_scheduled_ui_delivery_silent
    else -> AiImplRes.string.ai_scheduled_ui_delivery_always
}

/** 运行记录的时间、来源、耗时与模型摘要。 */
@Composable
private fun runMeta(run: ScheduledTaskRun, nowMs: Long, zone: ZoneId): String {
    // 运行开始时刻的设备本地时间
    val start = Instant.ofEpochMilli(run.startedAt).atZone(zone)
    // 当前基准日期，用于判断今天、昨天与更早日期
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    // 运行日期与当前日期的天数差
    val dayDiff = java.time.temporal.ChronoUnit.DAYS.between(today, start.toLocalDate())
    // 本地时钟展示文本
    val clock = ScheduledTaskScheduleCalculator.formatHourMinute(start.hour, start.minute)
    val stamp = when (dayDiff) {
        0L -> stringResource(AiApiRes.string.ai_scheduled_timestamp_today, clock)
        -1L -> stringResource(AiApiRes.string.ai_scheduled_timestamp_yesterday, clock)
        else -> stringResource(AiApiRes.string.ai_scheduled_date_time_short, start.monthValue, start.dayOfMonth, clock)
    }
    val source = stringResource(
        when (run.triggerSource.wireValue) {
            "manual" -> AiApiRes.string.ai_scheduled_trigger_source_manual
            "misfire_catchup" -> AiApiRes.string.ai_scheduled_trigger_source_misfire_catchup
            else -> AiApiRes.string.ai_scheduled_trigger_source_schedule
        },
    )
    val duration = run.durationMs?.let { ms ->
        val seconds = (ms / 1000).coerceAtLeast(0)
        when {
            seconds < 1 -> stringResource(AiApiRes.string.ai_scheduled_duration_under_1s)
            seconds < 60 -> stringResource(AiApiRes.string.ai_scheduled_duration_seconds, seconds)
            else -> stringResource(AiApiRes.string.ai_scheduled_duration_minutes_seconds, seconds / 60, seconds % 60)
        }
    }.orEmpty()
    return listOf(
        stringResource(AiImplRes.string.ai_scheduled_ui_run_source, stamp, source),
        duration.takeIf { it.isNotBlank() }?.let { stringResource(AiImplRes.string.ai_scheduled_ui_run_duration, it) }.orEmpty(),
        run.modelLabel.takeIf { it.isNotBlank() }?.let { stringResource(AiImplRes.string.ai_scheduled_ui_run_model, it) }.orEmpty(),
    ).filter { it.isNotBlank() }.joinToString(" · ")
}
