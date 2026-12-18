package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskRun
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskManualTriggerResult
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskDetailUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 定时任务详情页 ViewModel。
 *
 * 观察单个任务及其运行时间线，提供启用切换、立即试跑、停止、清空记事本与删除动作。
 * 任务被删除或不存在时进入缺失阶段，页面据此展示空态。
 *
 * @param navKey 导航参数，携带任务标识
 * @param repository 定时任务仓库，负责任务观察、启停、记事本与删除
 * @param runner 定时任务运行编排，负责立即试跑与停止
 */
@HiltViewModel(assistedFactory = ScheduledTaskDetailViewModel.Factory::class)
internal class ScheduledTaskDetailViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ScheduledTaskDetail,
    private val repository: ScheduledTaskRepository,
    private val runner: ScheduledTaskRunner,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ScheduledTaskDetailUiState>(ScheduledTaskDetailUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ScheduledTaskDetailUiState> = _uiState.asStateFlow()

    /** 当前任务可变状态源。 */
    private val _task = MutableStateFlow<ScheduledTask?>(null)

    /** 对外暴露的当前任务。 */
    val task: StateFlow<ScheduledTask?> = _task.asStateFlow()

    /** 当前任务的运行时间线，最新在前。 */
    val runs: StateFlow<List<ScheduledTaskRun>> =
        repository.observeRuns(navKey.taskId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 进行中的任务标识。 */
    val activeTaskIds: StateFlow<Set<String>> = runner.activeTaskIds

    init {
        viewModelScope.launch {
            repository.observeTask(navKey.taskId).collect { value ->
                _task.value = value
                _uiState.value = if (value == null) {
                    ScheduledTaskDetailUiState.NotFound
                } else {
                    ScheduledTaskDetailUiState.Success
                }
            }
        }
    }

    /** 切换任务启用状态。 */
    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val updated = runCatching { repository.setEnabled(navKey.taskId, enabled) }.getOrNull()
            if (updated == null) {
                AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_operation_failed)
            } else if (enabled && updated.schedule.kind == com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind.ONCE && !updated.enabled) {
                AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_once_expired)
            }
        }
    }

    /** 立即试跑任务。 */
    fun runNow() {
        viewModelScope.launch {
            when (runner.requestRunNow(navKey.taskId)) {
                ScheduledTaskManualTriggerResult.Started -> Unit
                ScheduledTaskManualTriggerResult.AlreadyRunning ->
                    AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_already_running)
                ScheduledTaskManualTriggerResult.NotFound ->
                    AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_task_missing)
            }
        }
    }

    /** 停止正在进行的运行。 */
    fun stop() {
        if (!runner.cancelRunningTask(navKey.taskId)) {
            AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_not_running)
        }
    }

    /** 清空任务记事本。 */
    fun clearMemo() {
        viewModelScope.launch {
            val updated = runCatching {
                repository.updateMemo(navKey.taskId, "", System.currentTimeMillis())
            }.getOrDefault(false)
            if (!updated) AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_operation_failed)
        }
    }

    /** 删除任务及其运行记录并返回上一页。 */
    fun delete() {
        viewModelScope.launch {
            val removed = runCatching { repository.deleteTask(navKey.taskId) }.isSuccess
            if (!removed) {
                AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_operation_failed)
            } else {
                navigateBack()
            }
        }
    }

    /** 详情页 ViewModel 工厂。 */
    @AssistedFactory
    interface Factory {
        /** 构造详情页 ViewModel。 */
        fun create(navKey: AiRoutes.ScheduledTaskDetail): ScheduledTaskDetailViewModel
    }
}