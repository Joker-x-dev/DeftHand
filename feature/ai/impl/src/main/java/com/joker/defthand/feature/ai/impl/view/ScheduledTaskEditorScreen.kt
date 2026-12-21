package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.chip.AppChip
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormFieldError
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppInputPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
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
import com.joker.defthand.feature.ai.impl.model.ScheduledTaskEditorField
import com.joker.defthand.feature.ai.impl.model.scheduledTaskDraftMessages
import com.joker.defthand.feature.ai.impl.model.withCurrentModel
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorMode
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskEditorUiState
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskModelOption
import com.joker.defthand.feature.ai.impl.viewmodel.ScheduledTaskEditorViewModel
import java.time.ZoneId

/**
 * 定时任务编辑页路由入口。
 *
 * 按页面阶段展示加载、缺失或表单正文；表单状态由 ViewModel 的编辑会话统一持有，
 * 返回、重置、放弃确认和保存均转发给 ViewModel 处理。
 */
@Composable
internal fun ScheduledTaskEditorRoute(
    navKey: AiRoutes.ScheduledTaskEditor,
    viewModel: ScheduledTaskEditorViewModel = hiltViewModel<ScheduledTaskEditorViewModel, ScheduledTaskEditorViewModel.Factory>(
        key = ScheduledTaskEditorViewModel.viewModelKey(navKey),
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 编辑模式只依据当前路由参数解析，避免标题与本次导航目标脱节
    val editorMode = ScheduledTaskEditorMode.fromTaskId(navKey.taskId)
    // 收集页面加载阶段
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // 收集编辑草稿
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    // 收集按字段展示的校验错误
    val errors by viewModel.errors.collectAsStateWithLifecycle()
    // 收集保存期间的交互锁
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    // 收集是否存在未保存修改
    val dirty by viewModel.isDirty.collectAsStateWithLifecycle()
    // 收集当前等待确认的重置或放弃操作
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    // 收集模型下拉选项
    val modelOptions by viewModel.modelOptions.collectAsStateWithLifecycle()
    ScheduledTaskEditorScreen(
        uiState = uiState,
        draft = draft,
        errors = errors,
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        isEditing = editorMode.isEditing,
        modelOptions = modelOptions,
        reasoningOptions = viewModel.reasoningOptions,
        onDraftChange = viewModel::updateDraft,
        onToggleDay = viewModel::toggleDay,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = viewModel::save,
    )
}

/**
 * 定时任务编辑页骨架。
 *
 * 顶部栏在编辑已有任务时显示编辑标题，新建时显示新建标题；成功状态交给 [AppFormScaffold]
 * 提供保存、重置和返回确认，正文按字段错误就近提示。
 *
 * @param uiState 页面阶段
 * @param draft 当前编辑草稿
 * @param errors 按字段展示的校验错误
 * @param saving 是否正在保存
 * @param dirty 是否存在未保存修改
 * @param confirmation 当前等待确认的操作
 * @param isEditing 是否在编辑已有任务
 * @param modelOptions 模型下拉项
 * @param reasoningOptions 思考强度下拉项取值
 * @param onDraftChange 草稿变化回调
 * @param onToggleDay 切换重复星期选中状态回调
 * @param onBackRequest 返回请求回调
 * @param onResetRequest 重置请求回调
 * @param onConfirmDiscard 确认放弃修改回调
 * @param onConfirmReset 确认重置表单回调
 * @param onDismissConfirmation 关闭确认框回调
 * @param onSave 保存回调，返回首个错误字段
 * @param nowMs 计算预览触发时间的基准时刻
 */
@Composable
internal fun ScheduledTaskEditorScreen(
    uiState: ScheduledTaskEditorUiState,
    draft: ScheduledTaskDraft,
    errors: Map<ScheduledTaskEditorField, String> = emptyMap(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    isEditing: Boolean = false,
    modelOptions: List<ScheduledTaskModelOption> = emptyList(),
    reasoningOptions: List<String> = listOf(""),
    onDraftChange: (ScheduledTaskDraft) -> Unit = {},
    onToggleDay: (Int) -> Unit = {},
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> ScheduledTaskEditorField? = { null },
    nowMs: Long = System.currentTimeMillis(),
) {
    val title = stringResource(
        if (isEditing) AiImplRes.string.ai_scheduled_ui_editor_edit else AiImplRes.string.ai_scheduled_ui_editor_new,
    )
    when (uiState) {
        ScheduledTaskEditorUiState.Loading -> AppScaffold(
            titleText = title,
            onBackClick = { navigateBack() },
            contentShouldConsumePadding = true,
        ) { PageLoading() }
        ScheduledTaskEditorUiState.NotFound -> AppScaffold(
            titleText = title,
            onBackClick = { navigateBack() },
            contentShouldConsumePadding = true,
        ) {
            EmptyError(
                message = AiImplRes.string.ai_scheduled_ui_editor_not_found,
                subtitle = AiImplRes.string.ai_scheduled_ui_editor_not_found_summary,
                retryButtonText = AiImplRes.string.ai_scheduled_ui_back,
                onRetryClick = { navigateBack() },
            )
        }
        ScheduledTaskEditorUiState.Ready -> {
            val context = LocalContext.current
            // 设备当前时区，用于输入与触发时间的一次性时间往返转换
            val zone = remember { ZoneId.systemDefault() }
            // 定时任务文案解析入口
            val texts = remember { ScheduledTaskTexts.default() }
            // 当前上下文对应的草稿校验文案
            val messages = remember(context) { scheduledTaskDraftMessages(context) }
            // 草稿可计算出下一次触发时间时展示的预览时刻
            val preview = remember(draft, nowMs) {
                ScheduledTaskDraftMapper.previewNextRun(
                    draft = draft,
                    nowMs = nowMs,
                    zone = zone,
                    texts = texts,
                    messages = messages,
                )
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
            val availableModels = if (modelOptions.isEmpty()) {
                listOf(ScheduledTaskModelOption("", stringResource(AiImplRes.string.ai_scheduled_ui_model_follow_default)))
            } else {
                modelOptions
            }
            val unavailable = stringResource(AiImplRes.string.impl_ai_scheduled_ui_model_unavailable, draft.modelId)
            val choices = availableModels.withCurrentModel(draft.modelId, unavailable)
            val modelLabels = choices.map { it.label }
            val reasoningLabels = reasoningOptions.map { wire ->
                if (wire.isEmpty()) stringResource(AiImplRes.string.ai_scheduled_ui_thinking_follow_default) else wire
            }
            val misfireLabels = listOf(
                AiImplRes.string.ai_scheduled_ui_misfire_run,
                AiImplRes.string.ai_scheduled_ui_misfire_skip,
            ).map { stringResource(it) }
            val rows = AppFormItems<ScheduledTaskEditorField>().apply {
                scheduledTaskEditorContent(
                    draft = draft,
                    errors = errors,
                    saving = saving,
                    modelOptions = choices,
                    reasoningOptions = reasoningOptions,
                    onDraftChange = onDraftChange,
                    onToggleDay = onToggleDay,
                    nowMs = nowMs,
                    zone = zone,
                    texts = texts,
                    preview = preview,
                    triggerLabels = triggerLabels,
                    deliveryLabels = deliveryLabels,
                    sessionLabels = sessionLabels,
                    modelLabels = modelLabels,
                    reasoningLabels = reasoningLabels,
                    misfireLabels = misfireLabels,
                )
            }
            AppFormScaffold(
                title = title,
                saving = saving,
                dirty = dirty,
                confirmation = confirmation,
                onBackRequest = onBackRequest,
                onSave = { onSave()?.let(rows::indexOf) },
                onResetRequest = onResetRequest,
                onConfirmDiscard = onConfirmDiscard,
                onConfirmReset = onConfirmReset,
                onDismissConfirmation = onDismissConfirmation,
            ) {
                rows.render(this)
            }
        }
    }
}

/**
 * 编辑表单正文。
 *
 * 分组顺序为基础信息、触发排期、交付与归档、模型与限制、安静时段与任务能力；触发相关输入随所选类型展示。
 * 校验错误按字段就近展示，条件条目使用稳定键动画。
 *
 * @param draft 当前编辑草稿
 * @param errors 按字段展示的校验错误
 * @param saving 是否正在保存
 * @param modelOptions 模型下拉项
 * @param reasoningOptions 思考强度下拉项取值
 * @param onDraftChange 草稿变化回调
 * @param onToggleDay 切换重复星期选中状态回调
 * @param nowMs 计算预览触发时间的基准时刻
 * @param zone 设备时区
 * @param texts 定时任务文案解析入口
 * @param preview 下一次触发时刻预览
 * @param triggerLabels 触发类型选项
 * @param deliveryLabels 交付方式选项
 * @param sessionLabels 会话模式选项
 * @param modelLabels 模型选项
 * @param reasoningLabels 思考强度选项
 * @param misfireLabels 补跑策略选项
 */
private fun AppFormItems<ScheduledTaskEditorField>.scheduledTaskEditorContent(
    draft: ScheduledTaskDraft,
    errors: Map<ScheduledTaskEditorField, String>,
    saving: Boolean,
    modelOptions: List<ScheduledTaskModelOption>,
    reasoningOptions: List<String>,
    onDraftChange: (ScheduledTaskDraft) -> Unit,
    onToggleDay: (Int) -> Unit,
    nowMs: Long,
    zone: ZoneId,
    texts: ScheduledTaskTexts,
    preview: Long?,
    triggerLabels: List<String>,
    deliveryLabels: List<String>,
    sessionLabels: List<String>,
    modelLabels: List<String>,
    reasoningLabels: List<String>,
    misfireLabels: List<String>,
) {
    val editable = !saving

    row("basic") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_basic)
    }
    row("name", ScheduledTaskEditorField.Name) {
        AppInputView(
            value = draft.name,
            onValueChange = { onDraftChange(draft.copy(name = it.take(ScheduledTask.MAX_NAME_CHARS))) },
            title = stringResource(AiImplRes.string.ai_scheduled_ui_name),
            label = stringResource(AiImplRes.string.ai_scheduled_ui_name_hint),
            showCount = true,
            maxCount = ScheduledTask.MAX_NAME_CHARS,
            errorMessage = errors[ScheduledTaskEditorField.Name].orEmpty(),
            enabled = editable,
            required = true,
        )
    }
    row("prompt", ScheduledTaskEditorField.Prompt) {
        AppInputView(
            value = draft.prompt,
            onValueChange = { onDraftChange(draft.copy(prompt = it.take(ScheduledTask.MAX_PROMPT_CHARS))) },
            title = stringResource(AiImplRes.string.ai_scheduled_ui_prompt),
            label = stringResource(AiImplRes.string.ai_scheduled_ui_prompt_hint),
            singleLine = false,
            maxLines = 8,
            showCount = true,
            maxCount = ScheduledTask.MAX_PROMPT_CHARS,
            errorMessage = errors[ScheduledTaskEditorField.Prompt].orEmpty(),
            enabled = editable,
            required = true,
        )
    }
    row("trigger_heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_trigger)
    }
    row("trigger_kind", ScheduledTaskEditorField.Trigger) {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            AppFormGroup {
                item(key = "trigger") {
                    AppDropdownPreference(
                        items = triggerLabels,
                        selectedIndex = draft.triggerKind.ordinal,
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_trigger),
                        enabled = editable,
                        onSelectedIndexChange = { index ->
                            onDraftChange(draft.copy(triggerKind = ScheduledTaskTriggerKind.entries[index]))
                        },
                    )
                }
            }
            AppFormFieldError(errors[ScheduledTaskEditorField.Trigger])
        }
    }
    when (draft.triggerKind) {
        ScheduledTaskTriggerKind.ONCE -> row("once", ScheduledTaskEditorField.OnceAt) {
            AppInputView(
                value = draft.onceAt,
                onValueChange = { onDraftChange(draft.copy(onceAt = it)) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_once_at),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_once_hint),
                errorMessage = errors[ScheduledTaskEditorField.OnceAt].orEmpty(),
                enabled = editable,
                required = true,
            )
        }
        ScheduledTaskTriggerKind.DAILY,
        ScheduledTaskTriggerKind.WEEKDAYS,
        ScheduledTaskTriggerKind.WEEKLY -> {
            row("time", ScheduledTaskEditorField.Time) {
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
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
                            enabled = editable,
                            required = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        AppInputView(
                            value = draft.minute,
                            onValueChange = { onDraftChange(draft.copy(minute = it.take(2))) },
                            modifier = Modifier.weight(1f),
                            title = stringResource(AiImplRes.string.ai_scheduled_ui_minute),
                            label = "MM",
                            enabled = editable,
                            required = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                    AppFormFieldError(errors[ScheduledTaskEditorField.Time])
                }
            }
            if (draft.triggerKind == ScheduledTaskTriggerKind.WEEKLY) {
                row("days", ScheduledTaskEditorField.Days) {
                    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(SpacePaddingMedium),
                                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                            ) {
                                AppText(
                                    text = formFieldTitle(
                                        stringResource(AiImplRes.string.ai_scheduled_ui_weekdays),
                                        true,
                                    ),
                                    level = AppTextLevel.CAPTION,
                                    color = AppColors.onSurfaceVariantSummary,
                                )
                                WeekdayChips(draft.daysOfWeek, enabled = editable, onToggle = onToggleDay)
                            }
                        }
                        AppFormFieldError(errors[ScheduledTaskEditorField.Days])
                    }
                }
            }
        }
        ScheduledTaskTriggerKind.INTERVAL -> row("interval", ScheduledTaskEditorField.Interval) {
            AppInputView(
                value = draft.intervalMinutes,
                onValueChange = { onDraftChange(draft.copy(intervalMinutes = it.filter(Char::isDigit).take(5))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_interval),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_interval_hint),
                errorMessage = errors[ScheduledTaskEditorField.Interval].orEmpty(),
                enabled = editable,
                required = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        ScheduledTaskTriggerKind.CRON -> row("cron", ScheduledTaskEditorField.Cron) {
            AppInputView(
                value = draft.cronExpression,
                onValueChange = { onDraftChange(draft.copy(cronExpression = it.take(80))) },
                title = stringResource(AiImplRes.string.ai_scheduled_ui_cron),
                label = stringResource(AiImplRes.string.ai_scheduled_ui_cron_hint),
                errorMessage = errors[ScheduledTaskEditorField.Cron].orEmpty(),
                enabled = editable,
                required = true,
            )
        }
    }
    row("timezone", ScheduledTaskEditorField.Timezone) {
        AppInputView(
            value = draft.timezoneId,
            onValueChange = { onDraftChange(draft.copy(timezoneId = it.take(64))) },
            title = stringResource(AiImplRes.string.ai_scheduled_ui_timezone),
            label = stringResource(AiImplRes.string.ai_scheduled_ui_timezone_hint),
            errorMessage = errors[ScheduledTaskEditorField.Timezone].orEmpty(),
            enabled = editable,
        )
    }
    row("preview") {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppColumn(
                modifier = Modifier.padding(SpacePaddingMedium),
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
    row("delivery_heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_delivery)
    }
    row("delivery") {
        AppFormGroup {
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
                    enabled = editable,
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
                    enabled = editable,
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
                    enabled = editable,
                    onCheckedChange = { onDraftChange(draft.copy(showRunningNotification = it)) },
                )
            }
        }
    }
    row("model_heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_model)
    }
    row("model", ScheduledTaskEditorField.Reasoning) {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            AppFormGroup {
                item {
                    AppDropdownPreference(
                        items = modelLabels,
                        selectedIndex = modelOptions.indexOfFirst { it.id == draft.modelId }.coerceAtLeast(0),
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_model),
                        enabled = editable,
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
                        enabled = editable,
                        onSelectedIndexChange = { index ->
                            onDraftChange(draft.copy(reasoningEffort = reasoningOptions.getOrElse(index) { "" }))
                        },
                    )
                }
            }
            AppFormFieldError(errors[ScheduledTaskEditorField.Reasoning])
        }
    }
    row("timeout", ScheduledTaskEditorField.Timeout) {
        AppInputView(
            value = draft.timeoutSeconds,
            onValueChange = { onDraftChange(draft.copy(timeoutSeconds = it.filter(Char::isDigit).take(4))) },
            title = stringResource(AiImplRes.string.ai_scheduled_ui_timeout),
            label = stringResource(AiImplRes.string.ai_scheduled_ui_timeout_hint),
            errorMessage = errors[ScheduledTaskEditorField.Timeout].orEmpty(),
            enabled = editable,
            required = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    row("misfire", ScheduledTaskEditorField.MisfireWindow) {
        AppFormGroup {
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
                    enabled = editable,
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
            animatedFormItem(
                key = "misfire-window",
                expanded = draft.misfirePolicy == ScheduledTaskMisfirePolicy.RUN_ONCE_WITHIN_WINDOW,
            ) {
                AppInputPreference(
                    value = draft.misfireWindowMinutes,
                    onValueChange = { onDraftChange(draft.copy(misfireWindowMinutes = it.filter(Char::isDigit).take(4))) },
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_misfire_window),
                    hint = stringResource(AiImplRes.string.ai_scheduled_ui_misfire_window_hint),
                    errorMessage = errors[ScheduledTaskEditorField.MisfireWindow].orEmpty(),
                    enabled = editable,
                    required = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
    }
    row("quiet_heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_quiet)
    }
    row("quiet_switch") {
        AppFormGroup {
            item {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_enable),
                    summary = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_summary),
                    checked = draft.quietEnabled,
                    enabled = editable,
                    onCheckedChange = { onDraftChange(draft.copy(quietEnabled = it)) },
                )
            }
        }
    }
    if (draft.quietEnabled) {
        row("quiet_times", ScheduledTaskEditorField.QuietTimes) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
                ) {
                    AppInputView(
                        value = draft.quietStart,
                        onValueChange = { onDraftChange(draft.copy(quietStart = it.take(5))) },
                        modifier = Modifier.weight(1f),
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_start),
                        enabled = editable,
                        required = true,
                    )
                    AppInputView(
                        value = draft.quietEnd,
                        onValueChange = { onDraftChange(draft.copy(quietEnd = it.take(5))) },
                        modifier = Modifier.weight(1f),
                        title = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_end),
                        enabled = editable,
                        required = true,
                    )
                }
                AppFormFieldError(errors[ScheduledTaskEditorField.QuietTimes])
            }
        }
        row("quiet_hint") {
            AppText(
                text = stringResource(AiImplRes.string.ai_scheduled_ui_quiet_hint),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = SpaceHorizontalXSmall),
            )
        }
    }
    row("caps_heading") {
        SectionHeading(titleResId = AiImplRes.string.ai_scheduled_ui_section_capabilities)
    }
    row("caps_note") {
        AppText(
            text = stringResource(AiImplRes.string.ai_scheduled_ui_capabilities_summary),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = SpaceHorizontalXSmall),
        )
    }
    row("caps") {
        AppFormGroup {
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_browser),
                    checked = draft.capabilities.browserTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(browserTools = it))) },
                )
            }
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_device_read),
                    checked = draft.capabilities.deviceReadTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(deviceReadTools = it))) },
                )
            }
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_device_action),
                    checked = draft.capabilities.deviceActionTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(deviceActionTools = it))) },
                )
            }
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_terminal),
                    checked = draft.capabilities.terminalTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(terminalTools = it))) },
                )
            }
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_mcp),
                    checked = draft.capabilities.mcpTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(mcpTools = it))) },
                )
            }
            item {
                CapabilitySwitch(
                    title = stringResource(AiImplRes.string.ai_scheduled_ui_cap_gui),
                    summary = stringResource(AiImplRes.string.ai_scheduled_ui_capabilities_global_note),
                    checked = draft.capabilities.guiTools,
                    enabled = editable,
                    onChange = { onDraftChange(draft.copy(capabilities = draft.capabilities.copy(guiTools = it))) },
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
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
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
