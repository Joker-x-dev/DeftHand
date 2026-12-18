package com.joker.defthand.feature.ai.impl.view

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewPhoneAndTablet
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyData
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
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskPreset
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskPresets
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealthSnapshot
import com.joker.defthand.feature.ai.impl.state.ScheduledTasksUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTasksViewModel
import java.time.ZoneId

/** 页面内小间距。 */
private val SIDE_INSET = 4.dp

/** 状态区水平内边距。 */
private val STATUS_INSET = 16.dp

/**
 * 定时任务列表页路由入口。
 *
 * 收集页面 ViewModel 的阶段与业务状态，并回调导航、启用与运行动作。
 */
@Composable
internal fun ScheduledTasksRoute(
    viewModel: ScheduledTasksViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val activeIds by viewModel.activeTaskIds.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 页面回到前台时重新读取授权状态，系统设置页返回后健康提示及时刷新
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshHealth()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    ScheduledTasksScreen(
        uiState = uiState,
        tasks = tasks,
        activeTaskIds = activeIds,
        health = health,
        onBack = { navigateBack() },
        onAdd = { AiNavigator.toScheduledTaskEditor() },
        onPreset = { preset -> AiNavigator.toScheduledTaskEditor(presetId = preset.id) },
        onOpenTask = { task -> AiNavigator.toScheduledTaskDetail(task.id) },
        onToggle = viewModel::setEnabled,
        onRunNow = viewModel::runNow,
        onStop = viewModel::stop,
        onOpenBattery = { ScheduledTaskHealthActions.openBattery(context) },
        onOpenExactAlarm = { ScheduledTaskHealthActions.openExactAlarm(context) },
        onOpenNotifications = { ScheduledTaskHealthActions.openNotifications(context) },
        onRetry = viewModel::retryLoad,
    )
}

/**
 * 定时任务列表页骨架。
 *
 * 按阶段展示加载、失败或正文内容；正文包含后台执行环境、快速开始模板与任务列表。
 */
@Composable
internal fun ScheduledTasksScreen(
    uiState: ScheduledTasksUiState,
    tasks: List<ScheduledTask>,
    activeTaskIds: Set<String>,
    health: ScheduledTaskHealthSnapshot,
    onBack: () -> Unit = {},
    onAdd: () -> Unit = {},
    onPreset: (ScheduledTaskPreset) -> Unit = {},
    onOpenTask: (ScheduledTask) -> Unit = {},
    onToggle: (String, Boolean) -> Unit = { _, _ -> },
    onRunNow: (String) -> Unit = {},
    onStop: (String) -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenExactAlarm: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onRetry: () -> Unit = {},
    nowMs: Long = System.currentTimeMillis(),
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_scheduled_ui_title),
        onBackClick = onBack,
        contentShouldConsumePadding = true,
        topBarActions = {
            AppIconButton(onClick = onAdd) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                    contentDescription = stringResource(AiImplRes.string.ai_scheduled_ui_add),
                    tint = AppColors.onSurface,
                )
            }
        },
    ) { padding ->
        when (uiState) {
            ScheduledTasksUiState.Loading -> PageLoading()
            ScheduledTasksUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_scheduled_ui_load_failed,
                subtitle = AiImplRes.string.ai_scheduled_ui_load_failed_subtitle,
                retryButtonText = AiImplRes.string.ai_scheduled_ui_retry,
                onRetryClick = onRetry,
            )
            ScheduledTasksUiState.Success -> ScheduledTasksContent(
                contentPadding = padding,
                tasks = tasks,
                activeTaskIds = activeTaskIds,
                health = health,
                onPreset = onPreset,
                onOpenTask = onOpenTask,
                onToggle = onToggle,
                onRunNow = onRunNow,
                onStop = onStop,
                onOpenBattery = onOpenBattery,
                onOpenExactAlarm = onOpenExactAlarm,
                onOpenNotifications = onOpenNotifications,
                nowMs = nowMs,
            )
        }
    }
}

/**
 * 定时任务列表正文。
 *
 * 健康提示只在存在未授权项时出现；模板仅在空任务或少量任务时完整展示，任务列表逐条给出排期、
 * 下一次触发时间与运行状态。
 */
@Composable
private fun ScheduledTasksContent(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    tasks: List<ScheduledTask>,
    activeTaskIds: Set<String>,
    health: ScheduledTaskHealthSnapshot,
    onPreset: (ScheduledTaskPreset) -> Unit,
    onOpenTask: (ScheduledTask) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit,
    onStop: (String) -> Unit,
    onOpenBattery: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenNotifications: () -> Unit,
    nowMs: Long,
) {
    val texts = remember { ScheduledTaskTexts.default() }
    val zone = remember { ZoneId.systemDefault() }
    val enabledCount = tasks.count { it.enabled }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        if (health.hasIssues) {
            item(key = "health") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppListGroup {
                        if (!health.batteryUnrestricted) {
                            item(key = "battery") {
                                HealthRow(
                                    title = stringResource(AiImplRes.string.ai_scheduled_ui_health_battery_title),
                                    summary = stringResource(AiImplRes.string.ai_scheduled_ui_health_battery_summary),
                                    onFix = onOpenBattery,
                                )
                            }
                        }
                        if (!health.exactAlarmAllowed) {
                            item(key = "exact") {
                                HealthRow(
                                    title = stringResource(AiImplRes.string.ai_scheduled_ui_health_exact_title),
                                    summary = stringResource(AiImplRes.string.ai_scheduled_ui_health_exact_summary),
                                    onFix = onOpenExactAlarm,
                                )
                            }
                        }
                        if (!health.notificationsEnabled) {
                            item(key = "notifications") {
                                HealthRow(
                                    title = stringResource(AiImplRes.string.ai_scheduled_ui_health_notifications_title),
                                    summary = stringResource(AiImplRes.string.ai_scheduled_ui_health_notifications_summary),
                                    onFix = onOpenNotifications,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "health_ok") {
                AppRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SIDE_INSET, vertical = SpaceVerticalSmall),
                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_circle_dot),
                        contentDescription = null,
                        tint = AppColors.success,
                        size = SizeIconCompact,
                    )
                    AppText(
                        text = stringResource(AiImplRes.string.ai_scheduled_ui_health_all_good),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item(key = "tasks_heading") {
            SectionHeading(
                titleText = stringResource(
                    AiImplRes.string.ai_scheduled_ui_section_tasks,
                    enabledCount,
                    tasks.size,
                ),
            )
        }
        if (tasks.isEmpty()) {
            item(key = "tasks_empty") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyData(
                        message = AiImplRes.string.ai_scheduled_ui_empty_title,
                        subtitle = AiImplRes.string.ai_scheduled_ui_empty_summary,
                    )
                }
            }
        } else {
            items(count = tasks.size, key = { index -> tasks[index].id }) { index ->
                val task = tasks[index]
                ScheduledTaskCard(
                    task = task,
                    scheduleText = ScheduledTaskScheduleCalculator.describeSchedule(task.schedule, zone, texts),
                    nextRunText = ScheduledTaskScheduleCalculator.formatNextRunLabel(task.nextRunAt, nowMs, zone, texts),
                    isActive = task.id in activeTaskIds,
                    onOpen = { onOpenTask(task) },
                    onToggle = { enabled -> onToggle(task.id, enabled) },
                    onRunNow = { onRunNow(task.id) },
                    onStop = { onStop(task.id) },
                )
            }
        }
        item(key = "preset_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_presets)
        }
        item(key = "preset_hint") {
            AppText(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_presets_hint),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SIDE_INSET),
            )
        }
        items(
            count = ScheduledTaskPresets.all.size,
            key = { index -> "preset_" + ScheduledTaskPresets.all[index].id },
        ) { index ->
            val preset = ScheduledTaskPresets.all[index]
            AppCard(modifier = Modifier.fillMaxWidth(), onClick = { onPreset(preset) }) {
                AppBasicComponent(
                    title = stringResource(preset.titleRes),
                    summary = stringResource(preset.subtitleRes),
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_clock),
                            contentDescription = null,
                            size = SizeIconPage,
                            tint = AppColors.primary,
                        )
                    },
                    endActions = {
                        AppTag(
                            text = stringResource(
                                when (preset.deliveryMode.wireValue) {
                                    "on_change" -> AiImplRes.string.ai_scheduled_ui_badge_on_change
                                    "silent" -> AiImplRes.string.ai_scheduled_ui_badge_silent
                                    else -> AiImplRes.string.ai_scheduled_ui_badge_always
                                },
                            ),
                            tone = AppTagTone.PRIMARY,
                        )
                    },
                    onClick = { onPreset(preset) },
                )
            }
        }
    }
}

/** 后台环境提示行：标题、说明与前往系统设置的操作。 */
@Composable
private fun HealthRow(title: String, summary: String, onFix: () -> Unit) {
    AppBasicComponent(
        title = title,
        summary = summary,
        titleColor = AppColors.onSurface,
        summaryColor = AppColors.onSurfaceVariantSummary,
        startAction = {
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_alert_triangle),
                contentDescription = null,
                size = SizeIconPage,
                tint = AppColors.error,
            )
        },
        endActions = {
            AppTextButton(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_health_fix),
                onClick = onFix,
            )
        },
    )
}

/**
 * 单个定时任务卡片。
 *
 * 展示名称、启用开关、排期摘要、下一次触发时间、运行状态与最近结果；有运行进行中时提供停止操作，
 * 其余情况提供立即试跑。自动停用原因作为警示摘要展示。
 */
@Composable
private fun ScheduledTaskCard(
    task: ScheduledTask,
    scheduleText: String,
    nextRunText: String,
    isActive: Boolean,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onStop: () -> Unit,
) {
    val texts = remember { ScheduledTaskTexts.default() }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = "main") {
                AppBasicComponent(
                    title = task.name,
                    summary = scheduleText,
                    titleColor = if (task.enabled) AppColors.onSurface else AppColors.onSurfaceVariantSummary,
                    summaryColor = AppColors.onSurfaceVariantSummary,
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_clock),
                            contentDescription = null,
                            size = SizeIconPage,
                            tint = if (isActive) AppColors.primary else AppColors.onSurfaceVariantSummary,
                        )
                    },
                    onClick = onOpen,
                )
            }
            item(key = "switch") {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_task_enabled),
                    checked = task.enabled,
                    onCheckedChange = onToggle,
                )
            }
            item(key = "status") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = STATUS_INSET, vertical = SpaceVerticalMedium),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            isActive -> AppTag(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_running),
                                tone = AppTagTone.PRIMARY,
                            )
                            task.lastStatus != null -> RunStatusTag(task.lastStatus)
                            else -> Unit
                        }
                        if (isActive) {
                            AppTag(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_task_next, nextRunText),
                                tone = AppTagTone.NEUTRAL,
                            )
                        } else if (!task.enabled && task.autoDisabledReason != null) {
                            AppTag(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_task_auto_disabled, task.autoDisabledReason.orEmpty()),
                                tone = AppTagTone.WARNING,
                            )
                        } else if (!task.enabled) {
                            AppTag(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_task_paused),
                                tone = AppTagTone.NEUTRAL,
                            )
                        } else {
                            AppTag(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_task_next, nextRunText),
                                tone = AppTagTone.PRIMARY,
                            )
                        }
                    }
                    if (task.lastSummary.isNotBlank()) {
                        AppText(
                            text = stringResource(AiImplRes.string.ai_scheduled_ui_task_last, task.lastSummary),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AppRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall, Alignment.End),
                    ) {
                        if (isActive) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_stop),
                                onClick = onStop,
                            )
                        } else {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_scheduled_ui_run_now),
                                onClick = onRunNow,
                                enabled = task.enabled,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 将最近一次运行状态映射为标签。 */
@Composable
internal fun RunStatusTag(status: com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus?) {
    val label = when (status) {
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.RUNNING ->
            AiApiRes.string.ai_scheduled_status_running
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.DELIVERED ->
            AiApiRes.string.ai_scheduled_status_delivered
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.NO_CHANGE ->
            AiApiRes.string.ai_scheduled_status_no_change
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.SKIPPED ->
            AiApiRes.string.ai_scheduled_status_skipped
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.FAILED ->
            AiApiRes.string.ai_scheduled_status_failed
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.TIMEOUT ->
            AiApiRes.string.ai_scheduled_status_timeout
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.CANCELLED ->
            AiApiRes.string.ai_scheduled_status_cancelled
        null -> AiApiRes.string.ai_scheduled_status_never_run
    }
    val tone = when (status) {
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.DELIVERED -> AppTagTone.SUCCESS
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.FAILED,
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.TIMEOUT -> AppTagTone.WARNING
        com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRunStatus.RUNNING -> AppTagTone.PRIMARY
        else -> AppTagTone.NEUTRAL
    }
    AppTag(text = stringResource(label), tone = tone)
}

/**
 * 后台执行环境设置的跳转动作。
 *
 * 仅负责拉起系统设置页，实际授权由用户在系统界面确认；上下文缺失或系统页不可用时静默忽略。
 */
internal object ScheduledTaskHealthActions {
    fun openBattery(context: Context) =
        com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealth.openBatterySettings(context)

    fun openExactAlarm(context: Context) =
        com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealth.openExactAlarmSettings(context)

    fun openNotifications(context: Context) =
        com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealth.openNotificationSettings(context)
}
