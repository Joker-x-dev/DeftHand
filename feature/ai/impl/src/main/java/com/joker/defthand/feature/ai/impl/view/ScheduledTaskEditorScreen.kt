package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskDeliveryMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskMisfirePolicy
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskSessionMode
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraft
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftMapper
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskDraftResult
import com.joker.defthand.feature.ai.impl.model.scheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTaskEditorViewModel
import java.time.ZoneId

/**
 * 定时任务编辑页路由入口。
 *
 * 按页面阶段展示加载、缺失或表单正文；草稿编辑回调直接回写 ViewModel。
 */
@Composable
internal fun ScheduledTaskEditorRoute(
    navKey: AiRoutes.ScheduledTaskEditor,
    viewModel: ScheduledTaskEditorViewModel = hiltViewModel<ScheduledTaskEditorViewModel, ScheduledTaskEditorViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val modelOptions by viewModel.modelOptions.collectAsStateWithLifecycle()
    ScheduledTaskEditorScreen(
        uiState = uiState,
        draft = draft,
        saving = saving,
        notice = notice,
        isEditing = viewModel.isEditing,
        modelOptions = modelOptions,
        reasoningOptions = viewModel.reasoningOptions,
        onBack = { navigateBack() },
        onDraftChange = viewModel::updateDraft,
        onToggleDay = viewModel::toggleDay,
        onSave = viewModel::save,
    )
}

/**
 * 定时任务编辑页骨架。
 *
 * 顶部栏在编辑已有任务时显示编辑标题，新建时显示新建标题；正文为可滚动的分组表单，
 * 底部提供保存按钮与实时校验提示。
 */
@Composable
internal fun ScheduledTaskEditorScreen(
    uiState: ScheduledTaskEditorUiState,
    draft: ScheduledTaskDraft,
    saving: Boolean = false,
    notice: String? = null,
    isEditing: Boolean = false,
    modelOptions: List<ScheduledTaskModelOption> = emptyList(),
    reasoningOptions: List<String> = listOf(""),
    onBack: () -> Unit = {},
    onDraftChange: (ScheduledTaskDraft) -> Unit = {},
    onToggleDay: (Int) -> Unit = {},
    onSave: () -> Unit = {},
    baseTask: ScheduledTask = ScheduledTask(id = "", name = "", prompt = "", enabled = true),
    nowMs: Long = System.currentTimeMillis(),
) {
    AppScaffold(
        titleText = stringResource(
            if (isEditing) AiImplRes.string.ai_scheduled_ui_editor_edit else AiImplRes.string.ai_scheduled_ui_editor_new,
        ),
        onBackClick = onBack,
        contentShouldConsumePadding = true,
        // 校验与保存提示固定在顶栏下方，长表单滚动到底部保存后也能立即看到失败原因
        topBarBottomContent = {
            if (notice != null) {
                AppRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = SpaceVerticalSmall),
                    horizontalArrangement = Arrangement.Start,
                ) {
                    AppText(
                        text = notice,
                        level = AppTextLevel.CAPTION,
                        color = AppColors.error,
                    )
                }
            }
        },
    ) { padding ->
        when (uiState) {
            ScheduledTaskEditorUiState.Loading -> PageLoading()
            ScheduledTaskEditorUiState.NotFound -> EmptyError(
                message = AiImplRes.string.ai_scheduled_ui_editor_not_found,
                subtitle = AiImplRes.string.ai_scheduled_ui_editor_not_found_summary,
                retryButtonText = AiImplRes.string.ai_scheduled_ui_back,
                onRetryClick = onBack,
            )
            ScheduledTaskEditorUiState.Ready -> ScheduledTaskEditorContent(
                contentPadding = padding,
                draft = draft,
                saving = saving,
                modelOptions = modelOptions,
                reasoningOptions = reasoningOptions,
                onDraftChange = onDraftChange,
                onToggleDay = onToggleDay,
                onSave = onSave,
                baseTask = baseTask,
                nowMs = nowMs,
            )
        }
    }
}

/**
 * 编辑表单正文。
 *
 * 分组顺序为基础信息、触发排期、交付与归档、模型与限制、安静时段与任务能力；触发相关输入随所选类型展示。
 */
@Composable
private fun ScheduledTaskEditorContent(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    draft: ScheduledTaskDraft,
    saving: Boolean,
    modelOptions: List<ScheduledTaskModelOption>,
    reasoningOptions: List<String>,
    onDraftChange: (ScheduledTaskDraft) -> Unit,
    onToggleDay: (Int) -> Unit,
    onSave: () -> Unit,
    baseTask: ScheduledTask,
    nowMs: Long,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val texts = remember { ScheduledTaskTexts.default() }
    val messages = remember(context) { scheduledTaskDraftMessages(context) }
    val preview = remember(draft, baseTask, nowMs) {
        ScheduledTaskDraftMapper.previewNextRun(draft, baseTask, nowMs, zone, texts, messages)
    }
    val triggerLabels = listOf(
        AiImplRes.string.ai_scheduled_ui_trigger_once,
        AiImplRes.string.ai_scheduled_ui_trigger_daily,
        AiImplRes.string.ai_scheduled_ui_trigger_weekdays,
        AiImplRes.string.ai_scheduled_ui_trigger_weekly,
        AiImplRes.string.ai_scheduled_ui_trigger_interval,
        AiImplRes.string.ai_scheduled_ui_trigger_cron,
    ).map { stringResource(it) }
    val deliveryLabels = listOf(
        AiImplRes.string.ai_scheduled_ui_delivery_always,
        AiImplRes.string.ai_scheduled_ui_delivery_on_change,
        AiImplRes.string.ai_scheduled_ui_delivery_silent,
    ).map { stringResource(it) }
    val sessionLabels = listOf(
        AiImplRes.string.ai_scheduled_ui_session_isolated,
        AiImplRes.string.ai_scheduled_ui_session_dedicated,
    ).map { stringResource(it) }
    val modelLabels = (if (modelOptions.isEmpty()) listOf(ScheduledTaskModelOption("", stringResource(AiImplRes.string.ai_scheduled_ui_model_follow_default))) else modelOptions).map { it.label }
    val reasoningLabels = reasoningOptions.map { wire ->
        if (wire.isEmpty()) stringResource(AiImplRes.string.ai_scheduled_ui_thinking_follow_default) else wire
    }
    val misfireLabels = listOf(
        AiImplRes.string.ai_scheduled_ui_misfire_run,
        AiImplRes.string.ai_scheduled_ui_misfire_skip,
    ).map { stringResource(it) }
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "basic") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_basic)
        }
        item(key = "name") {
            AppInputView(
                value = draft.name,
                onValueChange = { onDraftChange(draft.copy(name = it.take(ScheduledTask.MAX_NAME_CHARS))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_name),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_name_hint),
                showCount = true,
                maxCount = ScheduledTask.MAX_NAME_CHARS,
                enabled = !saving,
            )
        }
        item(key = "prompt") {
            AppInputView(
                value = draft.prompt,
                onValueChange = { onDraftChange(draft.copy(prompt = it.take(ScheduledTask.MAX_PROMPT_CHARS))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_prompt),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_prompt_hint),
                singleLine = false,
                maxLines = 8,
                showCount = true,
                maxCount = ScheduledTask.MAX_PROMPT_CHARS,
                enabled = !saving,
            )
        }
        item(key = "trigger_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_trigger)
        }
        item(key = "trigger_kind") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            items = triggerLabels,
                            selectedIndex = draft.triggerKind.ordinal,
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_trigger),
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                onDraftChange(draft.copy(triggerKind = ScheduledTaskTriggerKind.entries[index]))
                            },
                        )
                    }
                }
            }
        }
        when (draft.triggerKind) {
            ScheduledTaskTriggerKind.ONCE -> item(key = "once") {
                AppInputView(
                    value = draft.onceAt,
                    onValueChange = { onDraftChange(draft.copy(onceAt = it)) },
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_once_at),
                    label = stringResource(AiImplRes.string.ai_scheduled_ui_once_hint),
                    enabled = !saving,
                )
            }
            ScheduledTaskTriggerKind.DAILY, ScheduledTaskTriggerKind.WEEKDAYS, ScheduledTaskTriggerKind.WEEKLY -> {
                item(key = "time") {
                    AppRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
                    ) {
                        AppInputView(
                            value = draft.hour,
                            onValueChange = { onDraftChange(draft.copy(hour = it.take(2))) },
                            modifier = Modifier.weight(1f),
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_hour),
                            label = "HH",
                            enabled = !saving,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        AppInputView(
                            value = draft.minute,
                            onValueChange = { onDraftChange(draft.copy(minute = it.take(2))) },
                            modifier = Modifier.weight(1f),
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_minute),
                            label = "MM",
                            enabled = !saving,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
                if (draft.triggerKind == ScheduledTaskTriggerKind.WEEKLY) {
                    item(key = "days") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                                AppText(
                                    text = stringResource(AiImplRes.string.ai_scheduled_ui_weekdays),
                                    level = AppTextLevel.CAPTION,
                                    color = AppColors.onSurfaceVariantSummary,
                                )
                                WeekdayChips(draft.daysOfWeek, enabled = !saving, onToggle = onToggleDay)
                            }
                        }
                    }
                }
            }
            ScheduledTaskTriggerKind.INTERVAL -> item(key = "interval") {
                AppInputView(
                    value = draft.intervalMinutes,
                    onValueChange = { onDraftChange(draft.copy(intervalMinutes = it.filter(Char::isDigit).take(5))) },
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_interval),
                    label = stringResource(AiImplRes.string.ai_scheduled_ui_interval_hint),
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            ScheduledTaskTriggerKind.CRON -> item(key = "cron") {
                AppInputView(
                    value = draft.cronExpression,
                    onValueChange = { onDraftChange(draft.copy(cronExpression = it.take(80))) },
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cron),
                    label = stringResource(AiImplRes.string.ai_scheduled_ui_cron_hint),
                    enabled = !saving,
                )
            }
        }
        item(key = "timezone") {
            AppInputView(
                value = draft.timezoneId,
                onValueChange = { onDraftChange(draft.copy(timezoneId = it.take(64))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_timezone),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_timezone_hint),
                enabled = !saving,
            )
        }
        item(key = "preview") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppColumn(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                ) {
                    AppText(
                        text = stringResource(
                            AiImplRes.string.ai_scheduled_ui_next_preview,
                            if (preview != null) {
                                ScheduledTaskScheduleCalculator.formatNextRunLabel(preview, nowMs, zone, texts)
                            } else {
                                stringResource(AiImplRes.string.ai_scheduled_ui_schedule_invalid_to_save)
                            },
                        ),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurface,
                    )
                    AppText(
                        text = stringResource(AiImplRes.string.ai_scheduled_ui_preview_note),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        item(key = "delivery_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_delivery)
        }
        item(key = "delivery") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            items = deliveryLabels,
                            selectedIndex = draft.deliveryMode.ordinal,
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_delivery),
                            summary = stringResource(
                                when (draft.deliveryMode) {
                                    ScheduledTaskDeliveryMode.ALWAYS -> AiImplRes.string.ai_scheduled_ui_delivery_always_hint
                                    ScheduledTaskDeliveryMode.ON_CHANGE -> AiImplRes.string.ai_scheduled_ui_delivery_on_change_hint
                                    ScheduledTaskDeliveryMode.SILENT -> AiImplRes.string.ai_scheduled_ui_delivery_silent_hint
                                },
                            ),
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                onDraftChange(draft.copy(deliveryMode = ScheduledTaskDeliveryMode.entries[index]))
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            items = sessionLabels,
                            selectedIndex = draft.sessionMode.ordinal,
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_session),
                            summary = stringResource(
                                when (draft.sessionMode) {
                                    ScheduledTaskSessionMode.ISOLATED -> AiImplRes.string.ai_scheduled_ui_session_isolated_hint
                                    ScheduledTaskSessionMode.DEDICATED -> AiImplRes.string.ai_scheduled_ui_session_dedicated_hint
                                },
                            ),
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                onDraftChange(draft.copy(sessionMode = ScheduledTaskSessionMode.entries[index]))
                            },
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_progress_title),
                            summary = stringResource(AiImplRes.string.ai_scheduled_ui_progress_summary),
                            checked = draft.showRunningNotification,
                            enabled = !saving,
                            onCheckedChange = { onDraftChange(draft.copy(showRunningNotification = it)) },
                        )
                    }
                }
            }
        }
        item(key = "model_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_model)
        }
        item(key = "model") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            items = modelLabels,
                            selectedIndex = modelOptions.indexOfFirst { it.id == draft.modelId }.coerceAtLeast(0),
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_model),
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                val chosen = modelOptions.getOrNull(index)?.id.orEmpty()
                                onDraftChange(draft.copy(modelId = chosen))
                            },
                        )
                    }
                    item {
                        AppDropdownPreference(
                            items = reasoningLabels,
                            selectedIndex = reasoningOptions.indexOf(draft.reasoningEffort).coerceAtLeast(0),
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_thinking),
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                onDraftChange(draft.copy(reasoningEffort = reasoningOptions.getOrElse(index) { "" }))
                            },
                        )
                    }
                }
            }
        }
        item(key = "timeout") {
            AppInputView(
                value = draft.timeoutSeconds,
                onValueChange = { onDraftChange(draft.copy(timeoutSeconds = it.filter(Char::isDigit).take(4))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_timeout),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_timeout_hint),
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        item(key = "misfire") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppDropdownPreference(
                            items = misfireLabels,
                            selectedIndex = if (draft.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) 0 else 1,
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_misfire),
                            summary = if (draft.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) {
                                stringResource(AiImplRes.string.ai_scheduled_ui_misfire_run_hint)
                            } else {
                                null
                            },
                            enabled = !saving,
                            onSelectedIndexChange = { index ->
                                onDraftChange(
                                    draft.copy(
                                        misfirePolicy = if (index == 0) {
                                            ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW
                                        } else {
                                            ScheduledTaskMisfirePolicy.SKIP
                                        },
                                    ),
                                )
                            },
                        )
                    }
                    if (draft.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW) {
                        item {
                            AppInputView(
                                value = draft.misfireWindowMinutes,
                                onValueChange = { onDraftChange(draft.copy(misfireWindowMinutes = it.filter(Char::isDigit).take(4))) },
                                title = stringResource(AiImplRes.string.ai_scheduled_ui_misfire_window),
                                label = stringResource(AiImplRes.string.ai_scheduled_ui_misfire_window_hint),
                                enabled = !saving,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }
                    }
                }
            }
        }
        item(key = "quiet_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_quiet)
        }
        item(key = "quiet_switch") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_enable),
                            summary = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_summary),
                            checked = draft.quietEnabled,
                            enabled = !saving,
                            onCheckedChange = { onDraftChange(draft.copy(quietEnabled = it)) },
                        )
                    }
                }
            }
        }
        if (draft.quietEnabled) {
            item(key = "quiet_times") {
                AppRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
                ) {
                    AppInputView(
                        value = draft.quietStart,
                        onValueChange = { onDraftChange(draft.copy(quietStart = it.take(5))) },
                        modifier = Modifier.weight(1f),
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_start),
                        enabled = !saving,
                    )
                    AppInputView(
                        value = draft.quietEnd,
                        onValueChange = { onDraftChange(draft.copy(quietEnd = it.take(5))) },
                        modifier = Modifier.weight(1f),
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_end),
                        enabled = !saving,
                    )
                }
            }
            item(key = "quiet_hint") {
                AppText(
                    text = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_hint),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        item(key = "caps_heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_capabilities)
        }
        item(key = "caps_note") {
            AppText(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_capabilities_summary),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item(key = "caps") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_browser),
                            checked = draft.capabilities.browserTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(browserTools = it))) },
                        )
                    }
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_device_read),
                            checked = draft.capabilities.deviceReadTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(deviceReadTools = it))) },
                        )
                    }
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_device_action),
                            checked = draft.capabilities.deviceActionTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(deviceActionTools = it))) },
                        )
                    }
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_terminal),
                            checked = draft.capabilities.terminalTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(terminalTools = it))) },
                        )
                    }
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_mcp),
                            checked = draft.capabilities.mcpTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(mcpTools = it))) },
                        )
                    }
                    item {
                        CapabilitySwitch(
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_gui),
                            summary = stringResource(AiImplRes.string.ai_scheduled_ui_capabilities_global_note),
                            checked = draft.capabilities.guiTools,
                            enabled = !saving,
                            onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(guiTools = it))) },
                        )
                    }
                }
            }
        }
        item(key = "save") {
            AppRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                AppButton(
                    text = stringResource(if (saving) AiImplRes.string.ai_scheduled_ui_saving else AiImplRes.string.ai_scheduled_ui_save),
                    onClick = onSave,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 星期多选标签。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdayChips(selected: Set<Int>, enabled: Boolean, onToggle: (Int) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val labels = listOf(
            1 to AiImplRes.string.ai_scheduled_ui_weekday_1,
            2 to AiImplRes.string.ai_scheduled_ui_weekday_2,
            3 to AiImplRes.string.ai_scheduled_ui_weekday_3,
            4 to AiImplRes.string.ai_scheduled_ui_weekday_4,
            5 to AiImplRes.string.ai_scheduled_ui_weekday_5,
            6 to AiImplRes.string.ai_scheduled_ui_weekday_6,
            7 to AiImplRes.string.ai_scheduled_ui_weekday_7,
        )
        labels.forEach { (day, res) ->
            AppChip(
                selected = day in selected,
                onClick = { onToggle(day) },
                label = stringResource(res),
                enabled = enabled,
            )
        }
    }
}

/** 能力开关行。 */
@Composable
private fun CapabilitySwitch(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    summary: String? = null,
) {
    AppSwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        enabled = enabled,
        onCheckedChange = onChange,
    )
}
