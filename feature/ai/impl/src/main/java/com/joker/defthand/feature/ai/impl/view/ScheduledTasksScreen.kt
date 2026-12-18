package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyCardHeight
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
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealth
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealthSnapshot
import com.joker.defthand.feature.ai.impl.state.ScheduledTasksUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTasksViewModel
import java.time.ZoneId

/**
 * 定时任务列表页路由入口。
 *
 * 收集页面 ViewModel 的阶段与业务状态，并回调导航、启用与运行动作。
 */
@Composable
internal fun ScheduledTasksRoute(
    viewModel: ScheduledTasksViewModel = hiltViewModel(),
) {
    // 收集页面加载阶段
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 收集任务集合
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    // 收集正在运行的任务标识
    val activeIds by viewModel.activeTaskIds.collectAsStateWithLifecycle()
    // 收集后台执行环境快照
    val health by viewModel.health.collectAsStateWithLifecycle()
    // 系统设置页跳转使用的上下文
    val context = LocalContext.current
    // 页面生命周期，用于回到前台时刷新授权状态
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
        onAdd = { AiNavigator.toScheduledTaskEditor() },
        onPreset = { preset -> AiNavigator.toScheduledTaskEditor(presetId = preset.id) },
        onOpenTask = { task -> AiNavigator.toScheduledTaskDetail(task.id) },
        onToggle = viewModel::setEnabled,
        onRunNow = viewModel::runNow,
        onStop = viewModel::stop,
        onOpenBattery = { ScheduledTaskHealth.openBatterySettings(context) },
        onOpenExactAlarm = { ScheduledTaskHealth.openExactAlarmSettings(context) },
        onOpenNotifications = { ScheduledTaskHealth.openNotificationSettings(context) },
        onRetry = viewModel::retryLoad,
    )
}

/**
 * 定时任务列表页骨架。
 *
 * 按阶段展示加载、失败或正文内容；正文包含后台执行环境、任务列表与快速开始模板。
 *
 * @param uiState 页面阶段
 * @param tasks 任务集合
 * @param activeTaskIds 正在运行的任务标识集合
 * @param health 后台执行环境快照
 * @param onAdd 新建任务回调
 * @param onPreset 套用模板新建任务回调
 * @param onOpenTask 打开任务详情回调
 * @param onToggle 切换任务启用状态回调，参数为任务标识与目标启用状态
 * @param onRunNow 立即试跑任务回调
 * @param onStop 停止正在运行的任务回调
 * @param onOpenBattery 打开电池优化设置页回调
 * @param onOpenExactAlarm 打开精确闹钟授权设置页回调
 * @param onOpenNotifications 打开应用通知设置页回调
 * @param onRetry 读取失败后重试回调
 * @param nowMs 计算相对触发时间的基准时刻
 */
@Composable
internal fun ScheduledTasksScreen(
    uiState: ScheduledTasksUiState,
    tasks: List<ScheduledTask>,
    activeTaskIds: Set<String>,
    health: ScheduledTaskHealthSnapshot,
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
        onBackClick = { navigateBack() },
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
 * 健康提示只在存在未授权项时出现；任务列表逐条给出排期、下一次触发时间与运行状态，
 * 任务列表之后展示快速开始模板。
 *
 * @param contentPadding Scaffold 提供的页面内边距
 * @param tasks 任务集合
 * @param activeTaskIds 正在运行的任务标识集合
 * @param health 后台执行环境快照
 * @param onPreset 套用模板新建任务回调
 * @param onOpenTask 打开任务详情回调
 * @param onToggle 切换任务启用状态回调
 * @param onRunNow 立即试跑任务回调
 * @param onStop 停止正在运行的任务回调
 * @param onOpenBattery 打开电池优化设置页回调
 * @param onOpenExactAlarm 打开精确闹钟授权设置页回调
 * @param onOpenNotifications 打开应用通知设置页回调
 * @param nowMs 计算相对触发时间的基准时刻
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
    // 定时任务文案解析入口
    val texts = remember { ScheduledTaskTexts.default() }
    // 设备当前时区，用于排期摘要与下次触发时间展示
    val zone = remember { ZoneId.systemDefault() }
    // 已启用的任务数量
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
                        .padding(horizontal = SpaceHorizontalXSmall, vertical = SpaceVerticalSmall),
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
                        // 与 MCP 服务列表空态一致：有界高度让插画、标题与副标题整体居中并保留上下留白
                        modifier = Modifier.height(EmptyCardHeight),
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
                modifier = Modifier.padding(horizontal = SpaceHorizontalXSmall),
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
                        .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalMedium),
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
